package com.zcode.esimctl;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.Binder;
import android.os.Bundle;
import android.os.Process;

/**
 * 给 adb 用的控制入口：
 *   adb shell content call --uri content://com.zcode.esimctl --method /eid
 *
 * 只有 root(0) / system(1000) / shell(2000) / 本应用可以调用。
 */
public class EsimProvider extends ContentProvider {

    static final String AUTHORITY = "com.zcode.esimctl";

    private LpaClient client;
    private ApduClient apdu;

    @Override
    public boolean onCreate() {
        client = LpaClient.get(getContext());
        apdu = new ApduClient(getContext());
        return true;
    }

    private static void enforceCaller() {
        int uid = Binder.getCallingUid();
        if (uid == 0 || uid == Process.SYSTEM_UID || uid == Process.SHELL_UID || uid == Process.myUid()) {
            return;
        }
        throw new SecurityException("caller uid " + uid + " not allowed");
    }

    @Override
    public Bundle call(String method, String arg, Bundle extras) {
        enforceCaller();
        if (client == null) client = LpaClient.get(getContext());
        if (apdu == null) apdu = new ApduClient(getContext());
        Bundle out = new Bundle();
        String m = method == null ? "" : method;
        try {
            switch (m) {
                case "/status":
                    client.fillStatus(out);
                    break;
                case "/bind":
                    out.putBoolean("ok", client.ensureBound());
                    break;
                case "/eid":
                    client.getEid(out);
                    break;
                case "/profiles":
                    client.getProfiles(out);
                    break;
                case "/addprofile":
                    client.addProfile(arg, extras, out);
                    break;
                case "/heyadd":
                    client.heyAddProfile(arg, extras, out);
                    break;
                case "/apdu_open":
                    apdu.open(arg, out);
                    break;
                case "/apdu_tx":
                    apdu.transmit(arg, out);
                    break;
                case "/apdu_close":
                    apdu.close();
                    out.putBoolean("ok", true);
                    break;
                case "/apdu_eid":
                    apdu.getEid(out);
                    break;
                case "/es10_profiles":
                    apdu.getProfiles(out);
                    break;
                case "/es10_enable":
                    apdu.enable(arg, out);
                    break;
                case "/es10_disable":
                    apdu.disable(arg, out);
                    break;
                case "/es10_delete":
                    apdu.delete(arg, out);
                    break;
                case "/consent":
                    client.consent(arg, out);
                    break;
                case "/confcode":
                    client.confCode(arg, out);
                    break;
                case "/enable":
                    client.enable(arg, out);
                    break;
                case "/disable":
                    client.disable(arg, out);
                    break;
                case "/delete":
                    client.delete(arg, out);
                    break;
                case "/srvaddr":
                    client.getSrvAddr(out);
                    break;
                case "/log": {
                    int n = extras == null ? 200 : extras.getInt("n", 200);
                    out.putString("log", client.dumpLog(n));
                    break;
                }
                default:
                    out.putString("error", "unknown method: " + m);
                    break;
            }
        } catch (Throwable t) {
            out.putString("error", t.getClass().getSimpleName() + ": " + t.getMessage());
        }
        return out;
    }

    // 以下是 ContentProvider 的必需实现，本 Provider 只用于 call()。

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        return null;
    }

    @Override
    public String getType(Uri uri) {
        return null;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        return 0;
    }
}
