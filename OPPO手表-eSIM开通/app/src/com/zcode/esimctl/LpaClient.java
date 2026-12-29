package com.zcode.esimctl;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Bundle;
import android.os.IBinder;
import android.os.PowerManager;
import android.os.RemoteException;
import android.util.Log;

import com.qualcomm.qti.lpa.IUimLpaService;
import com.qualcomm.qti.lpa.IUimLpaServiceCallback;
import com.qualcomm.qti.lpa.UimLpaDownloadProgress;
import com.qualcomm.qti.lpa.UimLpaProfile;

import java.io.File;
import java.io.FileWriter;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 客户端封装：绑定 Qualcomm 参考 LPA（com.qualcomm.qti.lpa.UimLpaService），
 * 提供同步语义的 EID/Profiles 查询和异步 addProfile。
 *
 * 注意：服务端跑在 android.uid.phone，权限 com.qti.permission.USE_UIM_LPA_SERVICE
 * 是 signature|privileged，本应用必须作为 priv-app 安装。
 */
public final class LpaClient {

    static final String TAG = "EsimCtl";
    private static final String SVC_PKG = "com.qualcomm.qti.lpa";
    private static final String SVC_CLS = "com.qualcomm.qti.lpa.UimLpaService";
    private static final int SLOT = 0;
    private static final int RING_MAX = 800;

    private static LpaClient INSTANCE;

    public static synchronized LpaClient get(Context ctx) {
        if (INSTANCE == null) INSTANCE = new LpaClient(ctx.getApplicationContext());
        return INSTANCE;
    }

    private final Context ctx;
    private volatile IUimLpaService svc;
    private final IUimLpaServiceCallback cb;
    private final AtomicInteger nextReq = new AtomicInteger(1);
    private final ConcurrentHashMap<Integer, Waiter> waiters = new ConcurrentHashMap<>();
    private final ArrayDeque<String> ring = new ArrayDeque<>();
    private PowerManager.WakeLock wakeLock;

    private LpaClient(Context ctx) {
        this.ctx = ctx;
        this.cb = new Cb();
    }

    // ---------------- 绑定 ----------------

    public synchronized boolean ensureBound() {
        if (svc != null) return true;
        Intent in = new Intent();
        in.setClassName(SVC_PKG, SVC_CLS);
        final CountDownLatch latch = new CountDownLatch(1);
        ServiceConnection conn = new ServiceConnection() {
            @Override
            public void onServiceConnected(ComponentName name, IBinder binder) {
                svc = IUimLpaService.Stub.asInterface(binder);
                try {
                    int r = svc.registerCallback(cb);
                    log("registerCallback ret=" + r);
                } catch (Throwable t) {
                    log("registerCallback FAILED: " + t);
                }
                latch.countDown();
            }

            @Override
            public void onServiceDisconnected(ComponentName name) {
                svc = null;
                log("service disconnected");
            }
        };
        boolean ok;
        try {
            ok = ctx.bindService(in, conn, Context.BIND_AUTO_CREATE);
        } catch (Throwable t) {
            log("bindService threw: " + t);
            return false;
        }
        log("bindService ret=" + ok);
        if (!ok) return false;
        try {
            latch.await(15, TimeUnit.SECONDS);
        } catch (InterruptedException ignored) {
        }
        return svc != null;
    }

    public void fillStatus(Bundle out) {
        out.putBoolean("bound", svc != null);
        out.putInt("slot", SLOT);
        out.putString("service", SVC_PKG + "/" + SVC_CLS);
    }

    // ---------------- 查询 ----------------

    public void getEid(Bundle out) throws Exception {
        if (!ensureBound()) { out.putString("error", "not bound"); return; }
        int req = nextReq.getAndIncrement();
        Waiter w = new Waiter();
        waiters.put(req, w);
        int r = svc.uimLpaGetEid(SLOT, req);
        out.putInt("ret", r);
        out.putInt("req", req);
        if (r != 0) { waiters.remove(req); out.putString("error", "uimLpaGetEid ret=" + r); return; }
        if (!w.latch.await(20, TimeUnit.SECONDS)) { waiters.remove(req); out.putString("error", "timeout"); return; }
        out.putInt("result", w.result);
        out.putString("eid", w.eid == null ? "" : hex(w.eid));
    }

    public void getProfiles(Bundle out) throws Exception {
        if (!ensureBound()) { out.putString("error", "not bound"); return; }
        int req = nextReq.getAndIncrement();
        Waiter w = new Waiter();
        waiters.put(req, w);
        int r = svc.uimLpaGetProfiles(SLOT, req);
        out.putInt("ret", r);
        out.putInt("req", req);
        if (r != 0) { waiters.remove(req); out.putString("error", "uimLpaGetProfiles ret=" + r); return; }
        if (!w.latch.await(20, TimeUnit.SECONDS)) { waiters.remove(req); out.putString("error", "timeout"); return; }
        out.putInt("result", w.result);
        StringBuilder sb = new StringBuilder("[");
        if (w.profiles != null) {
            for (int i = 0; i < w.profiles.length; i++) {
                UimLpaProfile p = w.profiles[i];
                if (i > 0) sb.append(",");
                sb.append("{")
                        .append("\"iccid\":\"").append(p.geticcid() == null ? "" : hex(p.geticcid())).append("\",")
                        .append("\"enabled\":").append(p.getProfileState()).append(",")
                        .append("\"name\":\"").append(esc(p.getProfileName())).append("\",")
                        .append("\"nickname\":\"").append(esc(p.getNickname())).append("\",")
                        .append("\"spn\":\"").append(esc(p.getSpnName())).append("\",")
                        .append("\"class\":").append(p.getProfileClass()).append(",")
                        .append("\"policy\":").append(p.getProfilePolicy())
                        .append("}");
            }
        }
        sb.append("]");
        out.putString("profiles", sb.toString());
    }

    // ---------------- 操作 ----------------

    /** 触发 profile 下载；立即返回 req，进度从 /log 看，最终结果会写进日志。 */
    public void addProfile(String activationCode, Bundle extras, Bundle out) throws Exception {
        if (!ensureBound()) { out.putString("error", "not bound"); return; }
        if (activationCode == null || activationCode.isEmpty()) { out.putString("error", "empty activation code"); return; }
        String conf = extras == null ? null : extras.getString("cc");
        int req = nextReq.getAndIncrement();
        Waiter w = new Waiter();
        waiters.put(req, w);
        acquireWakeLock();
        int r = svc.uimLpaAddProfile(SLOT, req, activationCode.trim(), conf);
        out.putInt("ret", r);
        out.putInt("req", req);
        log("addProfile submitted req=" + req + " ret=" + r + " code=" + mask(activationCode));
    }

    /**
     * 走 HeyLPA 自带的 Profile Assistant（GSMA AgentService），内部用 telephony APDU，
     * 不依赖 OPPO 云端。下载进度由 HeyLPA 自己消费，结果用 /profiles 查。
     */
    public void heyAddProfile(String activationCode, Bundle extras, Bundle out) throws Exception {
        if (activationCode == null || activationCode.trim().isEmpty()) {
            out.putString("error", "empty activation code");
            return;
        }
        Intent in = new Intent("AgentService.ACTION_ADD_PROFILE");
        in.setClassName("com.heytap.wearable.lpa",
                "com.heytap.wearable.lpa.sdk.profileassistant.internal.AgentService");
        long actionId = System.currentTimeMillis();
        in.putExtra("AgentService.EXTRA_ACTION_ID", actionId);
        in.putExtra("AgentService.EXTRA_ACTIVATION_CODE", activationCode.trim());
        String cc = extras == null ? null : extras.getString("cc");
        if (cc != null) in.putExtra("AgentService.EXTRA_CONFIRMATION_CODE", cc);
        // 与 HeyLPA 自己的 AndroidAgentImpl 一致
        in.putExtra("AgentService.EXTRA_TARGET_SERVER",
                com.heytap.wearable.lpa.sdk.profileassistant.internal.b.b$b.SMDP_SERVER);
        acquireWakeLock();
        ComponentName cn = ctx.startService(in);
        out.putString("started", String.valueOf(cn));
        out.putLong("actionId", actionId);
        out.putInt("ret", cn == null ? 1 : 0);
        log("heyAddProfile submitted actionId=" + actionId + " component=" + cn + " code=" + mask(activationCode));
    }

    public void consent(String arg, Bundle out) throws Exception {
        if (!ensureBound()) { out.putString("error", "not bound"); return; }
        boolean ok = "1".equals(arg) || "true".equalsIgnoreCase(arg);
        int req = nextReq.getAndIncrement();
        int r = svc.uimLpaUserConsent(SLOT, req, ok);
        out.putInt("ret", r);
        log("userConsent ok=" + ok + " ret=" + r);
    }

    public void confCode(String code, Bundle out) throws Exception {
        if (!ensureBound()) { out.putString("error", "not bound"); return; }
        int req = nextReq.getAndIncrement();
        int r = svc.uimLpaConfirmationcodeReq(SLOT, req, code);
        out.putInt("ret", r);
        log("confirmationCode submitted ret=" + r);
    }

    public void enable(String iccidHex, Bundle out) throws Exception {
        profileOp("enable", iccidHex, out);
    }

    public void disable(String iccidHex, Bundle out) throws Exception {
        profileOp("disable", iccidHex, out);
    }

    public void delete(String iccidHex, Bundle out) throws Exception {
        profileOp("delete", iccidHex, out);
    }

    private void profileOp(String op, String iccidHex, Bundle out) throws Exception {
        if (!ensureBound()) { out.putString("error", "not bound"); return; }
        byte[] iccid = unhex(iccidHex);
        if (iccid == null || iccid.length == 0) { out.putString("error", "bad iccid hex"); return; }
        int req = nextReq.getAndIncrement();
        Waiter w = new Waiter();
        waiters.put(req, w);
        int r;
        if ("enable".equals(op)) r = svc.uimLpaEnableProfile(SLOT, req, iccid);
        else if ("disable".equals(op)) r = svc.uimLpaDisableProfile(SLOT, req, iccid);
        else r = svc.uimLpaDeleteProfile(SLOT, req, iccid);
        out.putInt("ret", r);
        out.putInt("req", req);
        if (r != 0) { waiters.remove(req); out.putString("error", op + " ret=" + r); return; }
        if (!w.latch.await(30, TimeUnit.SECONDS)) { waiters.remove(req); out.putString("error", "timeout"); return; }
        out.putInt("result", w.result);
        log(op + " iccid=" + iccidHex + " result=" + w.result);
    }

    public void getSrvAddr(Bundle out) throws Exception {
        if (!ensureBound()) { out.putString("error", "not bound"); return; }
        int req = nextReq.getAndIncrement();
        Waiter w = new Waiter();
        waiters.put(req, w);
        int r = svc.uimLpaGetSrvAddr(SLOT, req);
        out.putInt("ret", r);
        if (r != 0) { waiters.remove(req); out.putString("error", "ret=" + r); return; }
        if (!w.latch.await(20, TimeUnit.SECONDS)) { waiters.remove(req); out.putString("error", "timeout"); return; }
        out.putInt("result", w.result);
        out.putString("smdp", w.smdp == null ? "" : w.smdp);
        out.putString("smds", w.smds == null ? "" : w.smds);
    }

    // ---------------- 回调 ----------------

    private final class Cb extends IUimLpaServiceCallback.Stub {
        @Override
        public void uimLpaAddProfileResponse(int slot, int req, int res) {
            log("AddProfileResponse slot=" + slot + " req=" + req + " result=" + res
                    + " (" + addProfileResult(res) + ")");
            Waiter w = waiters.remove(req);
            if (w != null) { w.result = res; w.latch.countDown(); }
            releaseWakeLock();
        }

        @Override
        public void uimLpaEnableProfileResponse(int slot, int req, int res) {
            log("EnableProfileResponse req=" + req + " result=" + res);
            Waiter w = waiters.remove(req);
            if (w != null) { w.result = res; w.latch.countDown(); }
        }

        @Override
        public void uimLpaDisableProfileResponse(int slot, int req, int res) {
            log("DisableProfileResponse req=" + req + " result=" + res);
            Waiter w = waiters.remove(req);
            if (w != null) { w.result = res; w.latch.countDown(); }
        }

        @Override
        public void uimLpaDeleteProfileResponse(int slot, int req, int res) {
            log("DeleteProfileResponse req=" + req + " result=" + res);
            Waiter w = waiters.remove(req);
            if (w != null) { w.result = res; w.latch.countDown(); }
        }

        @Override
        public void uimLpaGetEidResponse(int slot, int req, int res, byte[] eid) {
            log("GetEidResponse req=" + req + " result=" + res + " eid=" + (eid == null ? "null" : hex(eid)));
            Waiter w = waiters.remove(req);
            if (w != null) { w.result = res; w.eid = eid; w.latch.countDown(); }
        }

        @Override
        public void uimLpaGetProfilesResponse(int slot, int req, int res, UimLpaProfile[] profiles) {
            log("GetProfilesResponse req=" + req + " result=" + res
                    + " count=" + (profiles == null ? 0 : profiles.length));
            Waiter w = waiters.remove(req);
            if (w != null) { w.result = res; w.profiles = profiles; w.latch.countDown(); }
        }

        @Override
        public void uimLpaDownloadProgressIndication(int slot, int req, UimLpaDownloadProgress p) {
            if (p == null) {
                log("DownloadProgress null");
                return;
            }
            log("DownloadProgress status=" + p.getStatus() + " (" + progressStatus(p.getStatus()) + ")"
                    + " cause=" + p.getCause() + " progress=" + p.getProgress()
                    + " policy=0x" + Integer.toHexString(p.getProfilePolicyMask())
                    + " consentRequired=" + p.getUserConsent());
        }

        @Override
        public void uimLpaRadioStateIndication(int slot, int state) {
            log("RadioState slot=" + slot + " state=" + state
                    + " (0=unavailable,1=off,2=on)");
        }

        @Override
        public void uimLpaGetSrvAddrResponse(int slot, int req, int res, String smdp, String smds) {
            log("SrvAddrResponse req=" + req + " result=" + res + " smdp=" + smdp + " smds=" + smds);
            Waiter w = waiters.remove(req);
            if (w != null) { w.result = res; w.smdp = smdp; w.smds = smds; w.latch.countDown(); }
        }

        @Override
        public void uimLpaSetSrvAddrResponse(int slot, int req, int res) {
            log("SetSrvAddrResponse req=" + req + " result=" + res);
        }

        @Override
        public void uimLpaUpdateNicknameResponse(int slot, int req, int res) {
            log("UpdateNicknameResponse req=" + req + " result=" + res);
        }

        @Override
        public void uimLpaeUICCMemoryResetResponse(int slot, int req, int res) {
            log("eUICCMemoryResetResponse req=" + req + " result=" + res);
        }

        @Override
        public void uimLpaConfirmationCodeResponse(int slot, int req, int res) {
            log("ConfirmationCodeResponse req=" + req + " result=" + res);
        }
    }

    // ---------------- 日志 ----------------

    public void log(String line) {
        String s = new SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(new Date()) + " " + line;
        Log.i(TAG, line);
        synchronized (ring) {
            ring.addLast(s);
            while (ring.size() > RING_MAX) ring.removeFirst();
        }
        try {
            File f = new File(ctx.getFilesDir(), "esimctl.log");
            FileWriter w = new FileWriter(f, true);
            try {
                w.write(s);
                w.write('\n');
            } finally {
                w.close();
            }
        } catch (Throwable ignored) {
        }
    }

    public String dumpLog(int n) {
        StringBuilder sb = new StringBuilder();
        synchronized (ring) {
            int skip = Math.max(0, ring.size() - n);
            int i = 0;
            for (String s : ring) {
                if (i++ >= skip) sb.append(s).append('\n');
            }
        }
        if (sb.length() == 0) {
            // 进程重启后内存日志为空，回退到文件
            try {
                java.io.BufferedReader r = new java.io.BufferedReader(new java.io.FileReader(
                        new File(ctx.getFilesDir(), "esimctl.log")));
                try {
                    java.util.ArrayList<String> all = new java.util.ArrayList<>();
                    String line;
                    while ((line = r.readLine()) != null) all.add(line);
                    int from = Math.max(0, all.size() - n);
                    for (int i = from; i < all.size(); i++) sb.append(all.get(i)).append('\n');
                } finally {
                    r.close();
                }
            } catch (Throwable ignored) {
            }
        }
        return sb.toString();
    }

    // ---------------- 工具 ----------------

    private void acquireWakeLock() {
        try {
            if (wakeLock == null) {
                PowerManager pm = (PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "esimctl:download");
                wakeLock.setReferenceCounted(false);
            }
            wakeLock.acquire(10 * 60 * 1000L);
        } catch (Throwable t) {
            log("wakeLock acquire failed: " + t);
        }
    }

    private void releaseWakeLock() {
        try {
            if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        } catch (Throwable ignored) {
        }
    }

    private static final class Waiter {
        final CountDownLatch latch = new CountDownLatch(1);
        int result;
        byte[] eid;
        UimLpaProfile[] profiles;
        String smdp;
        String smds;
    }

    static String addProfileResult(int r) {
        switch (r) {
            case 0: return "none";
            case 1: return "ERROR";
            case 2: return "DOWNLOAD_PROGRESS";
            case 3: return "INSTALLATION_PROGRESS";
            case 4: return "INSTALLATION_COMPLETE";
            case 5: return "GET_USER_CONSENT";
            case 6: return "GET_USER_CONFIRMATION_CODE";
            default: return "unknown";
        }
    }

    static String progressStatus(int s) {
        switch (s) {
            case 0: return "NONE";
            case 1: return "ERROR";
            case 2: return "DOWNLOAD_PROGRESS";
            case 3: return "INSTALLATION_PROGRESS";
            case 4: return "INSTALLATION_COMPLETE";
            case 5: return "GET_USER_CONSENT";
            case 6: return "GET_USER_CONFIRMATION_CODE";
            default: return "unknown";
        }
    }

    public static String hex(byte[] b) {
        if (b == null) return null;
        char[] d = "0123456789abcdef".toCharArray();
        char[] o = new char[b.length * 2];
        for (int i = 0; i < b.length; i++) {
            o[i * 2] = d[(b[i] >> 4) & 0xf];
            o[i * 2 + 1] = d[b[i] & 0xf];
        }
        return new String(o);
    }

    public static byte[] unhex(String s) {
        if (s == null) return null;
        s = s.replace(" ", "").replace(":", "");
        if ((s.length() & 1) != 0) return null;
        byte[] out = new byte[s.length() / 2];
        for (int i = 0; i < out.length; i++) {
            int hi = Character.digit(s.charAt(i * 2), 16);
            int lo = Character.digit(s.charAt(i * 2 + 1), 16);
            if (hi < 0 || lo < 0) return null;
            out[i] = (byte) ((hi << 4) | lo);
        }
        return out;
    }

    private static String mask(String code) {
        if (code == null || code.length() <= 12) return code;
        return code.substring(0, 12) + "..." + code.substring(code.length() - 4);
    }

    private static String esc(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
