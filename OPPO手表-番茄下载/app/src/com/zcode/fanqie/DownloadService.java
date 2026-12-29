package com.zcode.fanqie;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;
import android.util.Log;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * 前台下载服务：按任务队列执行，章节正文写入 SQLite，支持暂停/恢复/补全。
 * 下载完成后按任务格式（txt/md/epub）导出。
 */
public class DownloadService extends Service {
    private static final String TAG = "FanqieDownload";
    private static final String CHANNEL = "download";
    private static final int NOTIF_ID = 41;
    private static final int THREADS = 3; // 默认值，实际以设置页为准

    private final Object pauseLock = new Object();
    private final Object countLock = new Object();

    private volatile boolean paused;
    private volatile boolean cancelled;
    private volatile boolean running;
    private String firstTaskId;

    private ExecutorService pool;
    private PowerManager.WakeLock wakeLock;
    private Library lib;

    /** 每个下载线程独占一台匿名设备身份，避免共用 device_id 被服务端串行化。 */
    private static final long IDENTITY_INTERVAL_MS = 300L;
    private static final long ROTATE_COOLDOWN_MS = 12000L;
    private Slot[] slots = new Slot[0];

    private static final class Identity {
        final FqProto.Device device;
        final String key;

        Identity(FqProto.Device device, String key) {
            this.device = device;
            this.key = key;
        }
    }

    private static final class Slot {
        volatile Identity identity;
        long lastRequestAt;
        long rotateAt;
    }

    private Library.TaskRow task;
    private int done;
    private int ok;
    private int failed;
    private int skipped;
    private int total;

    @Override
    public void onCreate() {
        super.onCreate();
        createChannel();
        // 全局 300ms 限速会把多身份并发重新串行化，下载期间改为按身份分别限速。
        Net.setMinIntervalMs(0);
        lib = Library.get(this);
        DownloadController.bindService(this);
        startForeground(NOTIF_ID, notification("准备中…", 0, 0, true));
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null) {
            String action = intent.getAction();
            if ("pause".equals(action)) {
                requestPause();
                return START_STICKY;
            }
            if ("resume".equals(action)) {
                requestResume();
                return START_STICKY;
            }
            if ("cancel".equals(action)) {
                requestCancel();
                return START_STICKY;
            }
            String id = intent.getStringExtra("task_id");
            if (id != null) firstTaskId = id;
        }
        if (!running) {
            running = true;
            cancelled = false;
            paused = false;
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "fanqie:download");
            wakeLock.setReferenceCounted(false);
            wakeLock.acquire(60 * 60 * 1000L);
            new Thread(new Runnable() {
                @Override
                public void run() {
                    runLoop();
                }
            }, "fanqie-download").start();
        }
        return START_STICKY;
    }

    // ---------------------------------------------------------------- 任务循环

    private void runLoop() {
        try {
            while (!cancelled) {
                Library.TaskRow t = pickTask();
                if (t == null) break;
                task = t;
                runTask();
                if (cancelled) break;
            }
        } catch (Exception e) {
            Log.w(TAG, "loop failed", e);
            DownloadController.fail(e.getMessage() == null ? e.toString() : e.getMessage());
        } finally {
            running = false;
            if (pool != null) pool.shutdownNow();
            if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
            DownloadController.unbindService(this);
            stopForeground(false);
            stopSelf();
        }
    }

    private Library.TaskRow pickTask() {
        if (firstTaskId != null) {
            Library.TaskRow t = lib.task(firstTaskId);
            firstTaskId = null;
            if (t != null && !Library.TASK_FINISHED.equals(t.state)
                    && !Library.TASK_ERROR.equals(t.state)) {
                return t;
            }
        }
        for (Library.TaskRow t : lib.tasks()) {
            if (Library.TASK_WAITING.equals(t.state)) return t;
        }
        return null;
    }

    private void runTask() {
        Library.BookRow book = lib.book(task.bookId);
        if (book == null) {
            task.state = Library.TASK_ERROR;
            lib.updateTask(task);
            DownloadController.fail("书籍不存在");
            return;
        }
        List<String> selected = new ArrayList<>();
        if (task.chapterIds != null && !task.chapterIds.isEmpty()) {
            for (String s : task.chapterIds.split(",")) {
                if (!s.isEmpty()) selected.add(s);
            }
        }
        Map<String, Library.ChapterRow> all = new HashMap<>();
        for (Library.ChapterRow r : lib.chapters(task.bookId)) all.put(r.id, r);
        if (selected.isEmpty()) selected.addAll(all.keySet());

        List<Library.ChapterRow> work = new ArrayList<>();
        done = 0;
        ok = 0;
        failed = 0;
        skipped = 0;
        total = selected.size();
        for (String id : selected) {
            Library.ChapterRow r = all.get(id);
            if (r == null) continue;
            if (r.state == Library.READY) {
                ok++;
                done++;
            } else if (r.state == Library.SKIPPED && r.error.contains("101002")) {
                skipped++;
                done++;
            } else {
                work.add(r);
            }
        }

        final int threads = Settings.threads(this);
        task.state = Library.TASK_RUNNING;
        task.total = total;
        task.done = done;
        task.ok = ok;
        task.failed = failed;
        task.skipped = skipped;
        lib.updateTask(task);
        DownloadController.taskStarted(task, ok, done, failed, skipped, threads);
        DownloadController.log("开始下载：" + threads + " 线程并发");
        updateNotification("0 / " + total + " 章", done, total, true);

        slots = new Slot[threads];
        for (int i = 0; i < threads; i++) slots[i] = new Slot();
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        this.pool = pool;
        List<Future<?>> futures = new ArrayList<>();
        int slotIndex = 0;
        for (final Library.ChapterRow ch : work) {
            final Slot slot = slots[slotIndex++ % threads];
            futures.add(pool.submit(new Runnable() {
                @Override
                public void run() {
                    fetchChapter(ch, slot);
                }
            }));
        }
        for (Future<?> f : futures) {
            try {
                f.get();
            } catch (Exception ignored) {
            }
        }
        pool.shutdownNow();
        this.pool = null;

        if (cancelled) {
            task.state = Library.TASK_PAUSED;
            lib.updateTask(task);
            DownloadController.finish("", ok, failed, skipped, true);
            return;
        }
        if (paused) {
            task.state = Library.TASK_PAUSED;
            lib.updateTask(task);
            DownloadController.paused();
            return;
        }

        // 导出
        try {
            File out = Exporter.export(this, task.bookId, task.fmt);
            task.path = out.getAbsolutePath();
            task.state = Library.TASK_FINISHED;
            task.done = total;
            task.ok = ok;
            task.failed = failed;
            task.skipped = skipped;
            lib.updateTask(task);
            // 同一本书的旧任务已被本次完整下载覆盖，标记完成避免“继续任务”残留
            for (Library.TaskRow other : lib.tasks()) {
                if (other.bookId.equals(task.bookId) && !other.id.equals(task.id)
                        && other.active()) {
                    other.state = Library.TASK_FINISHED;
                    other.path = task.path;
                    other.done = other.total;
                    lib.updateTask(other);
                }
            }
            lib.touchBook(task.bookId);
            DownloadController.finish(task.path, ok, failed, skipped, false);
            notifyDone("下载完成：" + ok + " 章" + (skipped > 0 ? "，跳过 " + skipped : "")
                    + "\n" + task.path);
        } catch (Exception e) {
            task.state = Library.TASK_ERROR;
            lib.updateTask(task);
            DownloadController.fail("导出失败：" + e.getMessage());
            notifyDone("导出失败：" + e.getMessage());
        }
    }

    private void fetchChapter(final Library.ChapterRow ch, final Slot slot) {
        if (cancelled) return;
        awaitUnpause();
        if (cancelled) return;

        String lastError = "";
        for (int attempt = 0; attempt < 6 && !cancelled; attempt++) {
            awaitUnpause();
            if (cancelled) return;
            try {
                Identity id = identity(slot);
                pace(slot);
                byte[] data = FqProto.batch(id.device, id.key, task.bookId, ch.id);
                String text = Content.toText(new String(data, "UTF-8"));
                if (text.length() < 10) throw new java.io.IOException("正文为空");
                lib.saveChapter(ch.id, text);
                synchronized (countLock) {
                    ok++;
                    done++;
                }
                progress(ch.title);
                return;
            } catch (Exception e) {
                lastError = e.getMessage() == null ? e.toString() : e.getMessage();
                if (unavailable(lastError)) break;
                if (rateLimited(lastError)) {
                    rotate(slot);
                } else if (attempt == 1) {
                    try {
                        refreshKey(slot);
                    } catch (Exception ignored) {
                    }
                }
                try {
                    Thread.sleep(700L * (attempt + 1));
                } catch (InterruptedException ie) {
                    return;
                }
            }
        }
        if (cancelled) return;
        if (unavailable(lastError)) {
            lib.markChapter(ch.id, Library.SKIPPED, lastError);
            synchronized (countLock) {
                skipped++;
                done++;
            }
            DownloadController.log("跳过：" + ch.title + (lastError.isEmpty() ? "" : "（" + lastError + "）"));
        } else {
            lib.markChapter(ch.id, Library.FAILED, lastError);
            synchronized (countLock) {
                failed++;
                done++;
            }
            DownloadController.log("失败：" + ch.title + " " + lastError);
        }
        progress(ch.title);
    }

    private static boolean rateLimited(String msg) {
        if (msg == null) return false;
        return msg.contains("code=-1") || msg.contains("code=110")
                || msg.contains("正文为空") || msg.contains("无正文");
    }

    /** 当前线程的设备身份被限流时，只替换这一份身份，其他线程继续下载。 */
    private void rotate(Slot slot) {
        synchronized (slot) {
            long now = System.currentTimeMillis();
            if (now - slot.rotateAt < ROTATE_COOLDOWN_MS) {
                try {
                    Thread.sleep(900);
                } catch (InterruptedException ignored) {
                }
                return;
            }
            slot.rotateAt = now;
            try {
                FqProto.Device d = FqProto.registerDevice();
                String key = FqProto.registerKey(d);
                slot.identity = new Identity(d, key);
                Log.i(TAG, "identity rotated " + d.deviceId);
                DownloadController.log("已切换设备身份，继续下载");
            } catch (Exception e) {
                Log.w(TAG, "identity rotate failed", e);
                DownloadController.log("设备切换失败：" + e.getMessage());
            }
        }
    }

    private void progress(String title) {
        int d;
        int o;
        int f;
        int s;
        synchronized (countLock) {
            d = done;
            o = ok;
            f = failed;
            s = skipped;
        }
        if (task != null) {
            task.done = d;
            task.ok = o;
            task.failed = f;
            task.skipped = s;
            lib.updateTask(task);
        }
        DownloadController.progress(d, o, f, s, title);
        updateNotification(d + " / " + total + " 章", d, total, true);
    }

    private static boolean unavailable(String msg) {
        if (msg == null) return false;
        return msg.contains("101002") || msg.contains("invalid_chapter")
                || msg.contains("无章节数据");
    }

    private void awaitUnpause() {
        synchronized (pauseLock) {
            while (paused && !cancelled) {
                try {
                    pauseLock.wait(800);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
        }
    }

    /** 每个线程第一次取章节时才注册自己的设备身份，避免启动时串行等待。 */
    private Identity identity(Slot slot) throws Exception {
        Identity cur = slot.identity;
        if (cur != null) return cur;
        synchronized (slot) {
            if (slot.identity == null) {
                FqProto.Device d = FqProto.registerDevice();
                String key = FqProto.registerKey(d);
                slot.identity = new Identity(d, key);
                Log.i(TAG, "identity " + d.deviceId);
            }
            return slot.identity;
        }
    }

    /** 按设备身份限速（同一身份 300ms 一次），不同身份之间互不影响。 */
    private void pace(Slot slot) {
        synchronized (slot) {
            long now = System.currentTimeMillis();
            long wait = slot.lastRequestAt + IDENTITY_INTERVAL_MS - now;
            if (wait > 0) {
                try {
                    Thread.sleep(wait);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
            slot.lastRequestAt = System.currentTimeMillis();
        }
    }

    /** 密钥过期/失效时，保留设备身份，只重新 registerkey。 */
    private void refreshKey(Slot slot) throws Exception {
        synchronized (slot) {
            Identity cur = slot.identity;
            if (cur == null) return;
            slot.identity = new Identity(cur.device, FqProto.registerKey(cur.device));
        }
    }

    // ---------------------------------------------------------------- 控制

    void requestPause() {
        if (!running) return;
        paused = true;
        if (task != null) {
            task.state = Library.TASK_PAUSED;
            lib.updateTask(task);
        }
        DownloadController.paused();
        updateNotification("已暂停", done, total, true);
    }

    void requestResume() {
        synchronized (pauseLock) {
            paused = false;
            pauseLock.notifyAll();
        }
        if (task != null) {
            task.state = Library.TASK_RUNNING;
            lib.updateTask(task);
        }
        DownloadController.resumed();
    }

    void requestCancel() {
        cancelled = true;
        paused = false;
        synchronized (pauseLock) {
            pauseLock.notifyAll();
        }
        if (task != null) {
            task.state = Library.TASK_PAUSED;
            lib.updateTask(task);
        }
        if (pool != null) pool.shutdownNow();
        DownloadController.finish("", ok, failed, skipped, true);
        updateNotification("已停止", done, total, false);
        stopSelf();
    }

    // ---------------------------------------------------------------- 通知

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            NotificationChannel ch = new NotificationChannel(CHANNEL, "小说下载",
                    NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }
    }

    private Notification notification(String text, int doneCount, int totalCount, boolean ongoing) {
        Intent intent = new Intent(this, DownloadActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pi = PendingIntent.getActivity(this, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) b = new Notification.Builder(this, CHANNEL);
        else b = new Notification.Builder(this);
        b.setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle(task == null ? "番茄下载" : task.title)
                .setContentText(text)
                .setContentIntent(pi)
                .setOngoing(ongoing)
                .setOnlyAlertOnce(true)
                .setShowWhen(false);
        if (totalCount > 0) b.setProgress(totalCount, doneCount, false);
        else b.setProgress(0, 0, true);
        return b.build();
    }

    private void updateNotification(String text, int doneCount, int totalCount, boolean ongoing) {
        try {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            nm.notify(NOTIF_ID, notification(text, doneCount, totalCount, ongoing));
        } catch (Exception ignored) {
        }
    }

    private void notifyDone(String text) {
        try {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            nm.notify(NOTIF_ID, notification(text, 0, 0, false));
        } catch (Exception ignored) {
        }
    }

    @Override
    public void onDestroy() {
        cancelled = true;
        if (pool != null) pool.shutdownNow();
        if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        DownloadController.unbindService(this);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
