package com.zcode.captivebridge;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.util.Log;

/**
 * Runs a portal probe whenever Wi-Fi connects. Manifest-registered because
 * Android 8.1 still delivers CONNECTIVITY_ACTION to manifest receivers.
 */
public class ConnectivityReceiver extends BroadcastReceiver {

    private static final String TAG = "CaptiveBridge";

    @Override
    public void onReceive(Context context, Intent intent) {
        NetworkInfo info = intent.getParcelableExtra(ConnectivityManager.EXTRA_NETWORK_INFO);
        if (info == null) {
            ConnectivityManager cm =
                    (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            info = cm == null ? null : cm.getActiveNetworkInfo();
        }
        if (info == null || info.getType() != ConnectivityManager.TYPE_WIFI || !info.isConnected()) {
            return;
        }
        Log.i(TAG, "wifi connected: " + info.getExtraInfo());
        MainApplication.startPortalService(context);
        final PendingResult pending = goAsync();
        final Context app = context.getApplicationContext();
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    PortalChecker.checkAndLaunch(app);
                } finally {
                    pending.finish();
                }
            }
        }, "portal-probe").start();
    }
}
