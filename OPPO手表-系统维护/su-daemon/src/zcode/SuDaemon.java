package zcode;

import android.util.Log;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.InterruptedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * 以 root 运行的 su 守护进程。
 *
 * init 通过 /system/etc/init/zcodesu.rc 以 user root 拉起本类。
 * 客户端（/system/bin/su，纯 shell + toybox nc）把命令或交互式 sh 的字节流转发到这里。
 *
 * 鉴权：客户端是 toybox nc 起的 TCP 连接（127.0.0.1），守护进程用
 * /proc/net/tcp 里这条连接的完整四元组（127.0.0.1:客户端端口 -> 127.0.0.1:54321）
 * 反查 socket 属主 uid——这个值由内核记账，客户端自报的一律不用。
 *   uid 0 / 2000(shell) / < 10000 的系统进程 → 永远放行
 *   管理器的 uid → 隐式放行（否则它没法写策略文件）
 *   其它 app → 必须在 /data/adb/zcodesu/policy 里列出 uid，默认拒绝
 *
 * 协议（客户端 -> 守护进程，第一行）：
 *   SHELL            启动 /system/bin/sh 并把 socket 接到它的 stdio（旧协议，无退出码）
 *   CMD <命令>       执行一次 /system/bin/sh -c "<命令>"（单行，旧协议，无退出码）
 *   CMDRAW           接下来直到 EOF 的字节就是命令（支持多行 / 超长命令，旧协议）
 *   SHELL2 / CMD2 <命令> / CMDRAW2
 *                    同上，但子进程结束后守护进程在输出末尾追加一行
 *                    "__ZCODE_SU_EXIT__=<退出码>"，新客户端据此以该退出码退出。
 *                    旧动词保持原样，旧客户端不会看到这一行；新客户端必须与
 *                    新守护进程配套部署（install-su.sh 两端一起装）。
 *
 * 超时与上限：
 *   第一行读取超时 10s、CMDRAW 正文空闲读超时 30s，超时即断开且不执行；
 *   命令真正开始执行后不设读超时，长命令 / 空闲交互会话不会被误断。
 *   第一行超过 64KiB、CMDRAW 正文超过 1MiB 时明确报错拒绝，绝不截断后执行。
 *   连接处理使用有界线程池，池满时直接拒绝新连接，避免异常连接耗尽线程。
 */
public final class SuDaemon {

    private static final String TAG = "zcodesu";
    private static final int PORT = 54321;
    private static final String POLICY = "/data/adb/zcodesu/policy";
    private static final String MANAGER = "com.zcode.sumgr";
    private static final String PACKAGES_LIST = "/data/system/packages.list";
    private static final int MAX_LINE = 65536;
    private static final int MAX_CMD = 1024 * 1024;
    private static final String EXIT_MARKER = "__ZCODE_SU_EXIT__=";
    private static final int FIRST_LINE_TIMEOUT_MS = 10000;
    private static final int CMDRAW_TIMEOUT_MS = 30000;
    private static final int EXIT_DENIED = 126;
    private static final int EXIT_TOO_LARGE = 126;

    private static volatile int managerUid = -1;
    private static volatile long managerListStamp = Long.MIN_VALUE;

    /** 输入超过上限：拒绝执行，而不是截断。 */
    private static final class TooLargeException extends IOException {
        TooLargeException(String msg) {
            super(msg);
        }
    }

    public static void main(String[] args) {
        try {
            new File("/data/adb/zcodesu").mkdirs();
            ServerSocket server = new ServerSocket();
            server.setReuseAddress(true);
            server.bind(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), PORT), 50);
            Log.i(TAG, "listening on 127.0.0.1:" + PORT + " pid=" + android.os.Process.myPid());

            // 有界线程池：最多 8 条并发连接 + 16 条排队，超出直接拒绝，
            // 避免本地异常/恶意连接无限占用线程。
            ThreadPoolExecutor pool = new ThreadPoolExecutor(
                    4, 8, 60L, TimeUnit.SECONDS,
                    new ArrayBlockingQueue<Runnable>(16),
                    new ThreadFactory() {
                        @Override
                        public Thread newThread(Runnable r) {
                            Thread t = new Thread(r, "zcodesu-conn");
                            t.setDaemon(true);
                            return t;
                        }
                    },
                    new ThreadPoolExecutor.AbortPolicy());

            while (true) {
                final Socket client = server.accept();
                try {
                    pool.execute(new Runnable() {
                        @Override
                        public void run() {
                            handle(client);
                        }
                    });
                } catch (RejectedExecutionException e) {
                    Log.w(TAG, "connection pool full, rejecting port=" + client.getPort());
                    closeQuietly(client);
                }
            }
        } catch (Throwable e) {
            Log.e(TAG, "fatal: " + e);
            System.err.println("zcodesu: " + e);
            System.exit(1);
        }
    }

    private static void handle(Socket client) {
        Process proc = null;
        boolean wantExit = false;
        OutputStream out = null;
        try {
            // 先按连接四元组拿到内核记账的 uid（此时连接状态最完整），
            // 鉴权决定等读完第一行、知道客户端协议版本后再做，
            // 这样被拒绝的新客户端也能收到退出码行。
            int uid = uidByPort(client.getPort());

            client.setTcpNoDelay(true);
            client.setKeepAlive(true);
            InputStream in = client.getInputStream();
            out = client.getOutputStream();

            client.setSoTimeout(FIRST_LINE_TIMEOUT_MS);
            byte[] line;
            try {
                line = readLine(in, MAX_LINE);
            } catch (TooLargeException e) {
                writeLine(out, "su: command line too large (limit " + MAX_LINE + " bytes), refused");
                writeExit(out, EXIT_TOO_LARGE);
                return;
            } catch (SocketTimeoutException e) {
                Log.w(TAG, "first line timeout uid=" + uid + " port=" + client.getPort());
                return;
            }
            if (line == null) {
                return;
            }
            String first = new String(line, "UTF-8");
            if (first.endsWith("\r")) {
                first = first.substring(0, first.length() - 1);
            }

            boolean interactive;
            boolean raw = false;
            String cmd = null;
            if (first.equals("SHELL") || first.equals("SHELL2")) {
                interactive = true;
                wantExit = first.equals("SHELL2");
            } else if (first.equals("CMDRAW") || first.equals("CMDRAW2")) {
                interactive = false;
                raw = true;
                wantExit = first.equals("CMDRAW2");
            } else if (first.startsWith("CMD2 ")) {
                interactive = false;
                wantExit = true;
                cmd = first.substring(5);
            } else if (first.startsWith("CMD ")) {
                interactive = false;
                cmd = first.substring(4);
            } else {
                // 兼容最老的裸命令客户端：整行就是命令，无退出码回传。
                interactive = false;
                cmd = first;
            }

            if (!canUseRoot(uid)) {
                Log.w(TAG, "denied uid=" + uid + " port=" + client.getPort());
                writeLine(out, "su: permission denied for uid " + uid);
                if (wantExit) writeExit(out, EXIT_DENIED);
                return;
            }

            if (raw) {
                client.setSoTimeout(CMDRAW_TIMEOUT_MS);
                try {
                    cmd = readAll(in, MAX_CMD);
                } catch (TooLargeException e) {
                    writeLine(out, "su: command too large (limit " + MAX_CMD + " bytes), refused");
                    if (wantExit) writeExit(out, EXIT_TOO_LARGE);
                    return;
                } catch (SocketTimeoutException e) {
                    Log.w(TAG, "CMDRAW read timeout uid=" + uid);
                    writeLine(out, "su: command read timeout, refused");
                    if (wantExit) writeExit(out, EXIT_TOO_LARGE);
                    return;
                }
                if (cmd == null) return;
            }

            // 命令开始执行后取消读超时：长命令 / 空闲交互会话不被误断。
            client.setSoTimeout(0);

            ProcessBuilder pb = interactive
                    ? new ProcessBuilder("/system/bin/sh")
                    : new ProcessBuilder("/system/bin/sh", "-c", cmd);
            pb.redirectErrorStream(true);
            pb.directory(new File("/"));
            Map<String, String> env = pb.environment();
            env.put("PATH", "/sbin:/system/sbin:/system/bin:/system/xbin:/vendor/bin:/vendor/xbin");
            env.put("HOME", "/");
            env.put("USER", "root");
            env.put("LOGNAME", "root");
            env.put("SHELL", "/system/bin/sh");
            env.put("TERM", "xterm");
            env.put("SU_UID", String.valueOf(uid));
            final Process p = pb.start();
            proc = p;
            final OutputStream sockOut = out;

            Thread pumpOut = new Thread(new Runnable() {
                @Override
                public void run() {
                    // 客户端断开（写失败）时立刻结束子进程，避免 root 进程泄漏
                    if (!copy(p.getInputStream(), sockOut, true)) {
                        try {
                            p.destroy();
                        } catch (Throwable ignored) {
                        }
                    }
                }
            }, "zcodesu-out");
            pumpOut.setDaemon(true);
            pumpOut.start();

            if (interactive) {
                if (!copy(in, p.getOutputStream(), true)) {
                    try {
                        p.destroy();
                    } catch (Throwable ignored) {
                    }
                }
                closeQuietly(p.getOutputStream());
            } else {
                closeQuietly(p.getOutputStream());
            }

            int exitCode;
            while (true) {
                try {
                    exitCode = p.waitFor();
                    break;
                } catch (InterruptedException ignored) {
                    // 继续等子进程真正结束，退出码以 waitFor 的结果为准。
                }
            }
            pumpOut.join(3000);
            if (pumpOut.isAlive()) {
                // 孙进程还占着 stdout 管道：关掉读端让 pump 退出，
                // 保证退出码行是输出的最后一行，不被迟到输出插队。
                closeQuietly(p.getInputStream());
                pumpOut.join(1000);
            }
            if (wantExit) {
                writeExit(out, exitCode);
            }
            try {
                out.flush();
            } catch (Throwable ignored) {
            }
        } catch (Throwable ignored) {
        } finally {
            if (proc != null) {
                try {
                    proc.destroy();
                } catch (Throwable ignored) {
                }
            }
            closeQuietly(client);
        }
    }

    private static void writeLine(OutputStream out, String s) throws IOException {
        synchronized (out) {
            out.write((s + "\n").getBytes("UTF-8"));
            out.flush();
        }
    }

    /** 退出码行：自带前导换行，即使命令输出没有结尾换行也能单独成行。 */
    private static void writeExit(OutputStream out, int exitCode) throws IOException {
        synchronized (out) {
            out.write(("\n" + EXIT_MARKER + exitCode + "\n").getBytes("UTF-8"));
            out.flush();
        }
    }

    /**
     * 通过 /proc/net/tcp 里这条连接的完整四元组反查 socket 属主 uid。
     *
     * 必须同时匹配本地地址（127.0.0.1:客户端端口）、对端地址（127.0.0.1:54321）
     * 和连接状态。su 客户端是 `printf ... | nc`，stdin 一 EOF 就 shutdown(SHUT_WR)，
     * 所以 accept 时客户端侧通常是 FIN_WAIT1/FIN_WAIT2 而不是 ESTABLISHED。
     * 绝不能接受 TIME_WAIT(06)：那条记录的 uid 恒为 0，会被当成 root。
     */
    private static int uidByPort(int port) {
        String local = String.format("0100007F:%04X", port);
        String remote = "0100007F:D431"; // 127.0.0.1:54321
        BufferedReader br = null;
        try {
            br = new BufferedReader(new FileReader("/proc/net/tcp"));
            br.readLine(); // header
            String line;
            while ((line = br.readLine()) != null) {
                String[] f = line.trim().split("\\s+");
                if (f.length < 8) continue;
                if (!local.equals(f[1]) || !remote.equals(f[2])) continue;
                if (!isLiveState(f[3])) continue;
                try {
                    int uid = Integer.parseInt(f[7]);
                    if (uid >= 0) return uid;
                } catch (NumberFormatException ignored) {
                }
            }
            Log.w(TAG, "uidByPort miss port=" + port + " local=" + local);
        } catch (Throwable e) {
            Log.e(TAG, "uidByPort error", e);
        } finally {
            closeQuietly(br);
        }
        return -1;
    }

    /** 01 ESTABLISHED / 04 FIN_WAIT1 / 05 FIN_WAIT2 都可信；06 TIME_WAIT 不可信。 */
    private static boolean isLiveState(String st) {
        return "01".equals(st) || "04".equals(st) || "05".equals(st);
    }

    /** 只有内核记账的 uid 参与判断。 */
    private static boolean canUseRoot(int uid) {
        if (uid < 0) return false;
        if (uid == 0 || uid == 2000) return true;
        if (uid > 0 && uid < 10000) return true;
        if (uid == managerUid()) return true;
        return policy().contains(uid);
    }

    /** 每次连接都重读：文件很小，而且同一秒内连写两次时 mtime 缓存会读到旧值。 */
    private static synchronized Set<Integer> policy() {
        File f = new File(POLICY);
        Set<Integer> set = new HashSet<Integer>();
        BufferedReader br = null;
        try {
            br = new BufferedReader(new FileReader(f));
            String line;
            while ((line = br.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                try {
                    set.add(Integer.parseInt(line));
                } catch (NumberFormatException ignored) {
                }
            }
        } catch (Throwable ignored) {
        } finally {
            closeQuietly(br);
        }
        return set;
    }

    /**
     * 从 /data/system/packages.list 查管理器 uid。
     * 管理器重装后 uid 会变，用文件 mtime + 大小做缓存键，变化时重新解析。
     */
    private static int managerUid() {
        File f = new File(PACKAGES_LIST);
        long stamp = f.lastModified() * 31 + f.length();
        if (managerUid > 0 && stamp == managerListStamp) {
            return managerUid;
        }
        int found = -1;
        BufferedReader br = null;
        try {
            br = new BufferedReader(new FileReader(f));
            String line;
            while ((line = br.readLine()) != null) {
                if (!line.startsWith(MANAGER + " ")) continue;
                String[] parts = line.trim().split("\\s+");
                if (parts.length > 1) {
                    try {
                        found = Integer.parseInt(parts[1]);
                    } catch (NumberFormatException ignored) {
                    }
                    break;
                }
            }
        } catch (Throwable ignored) {
        } finally {
            closeQuietly(br);
        }
        if (found != managerUid) {
            Log.i(TAG, "manager uid " + managerUid + " -> " + found);
            managerUid = found;
        }
        managerListStamp = stamp;
        return found;
    }

    /**
     * 读一行（不含结尾 \n / \r）。超过 max 字节仍未见换行时抛
     * TooLargeException 拒绝执行，绝不把截断后的半截命令当完整命令。
     * EOF 且一个字节都没读到时返回 null。
     */
    private static byte[] readLine(InputStream in, int max) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        int c;
        while ((c = in.read()) >= 0) {
            if (c == '\n') break;
            if (c != '\r') {
                bos.write(c);
                if (bos.size() > max) {
                    throw new TooLargeException("line exceeds " + max + " bytes");
                }
            }
        }
        if (c < 0 && bos.size() == 0) return null;
        return bos.toByteArray();
    }

    /**
     * 读 CMDRAW 正文直到 EOF。超过 max 字节时抛 TooLargeException
     * 拒绝执行，绝不静默截断后执行半截命令。读超时以
     * SocketTimeoutException 向上抛，同样不执行。
     */
    private static String readAll(InputStream in, int max) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) > 0) {
            if (bos.size() + n > max) {
                throw new TooLargeException("command exceeds " + max + " bytes");
            }
            bos.write(buf, 0, n);
        }
        return new String(bos.toByteArray(), "UTF-8");
    }

    /** 复制字节流；返回 false 表示读写异常（对端断开），true 表示正常 EOF。 */
    private static boolean copy(InputStream in, OutputStream out, boolean flush) {
        byte[] buf = new byte[8192];
        try {
            int n;
            while ((n = in.read(buf)) > 0) {
                // 与 writeExit 共用同一把锁，保证退出码行不被输出块插队。
                synchronized (out) {
                    out.write(buf, 0, n);
                    if (flush) out.flush();
                }
            }
            return true;
        } catch (InterruptedIOException e) {
            return false;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void closeQuietly(Closeable c) {
        if (c == null) return;
        try {
            c.close();
        } catch (Throwable ignored) {
        }
    }
}
