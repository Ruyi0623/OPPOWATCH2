package com.zcode.captivebridge;

import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.util.Log;

/**
 * The app is installed as a persistent priv-app, so the system starts this
 * process by itself at boot and restarts it if it dies. ColorOS drops
 * BOOT_COMPLETED for non-whitelisted apps and force-stops background apps
 * (which also clears their receivers), so broadcasts alone are not reliable
 * here — the persistent process is what keeps the watch alive.
 */
public class MainApplication extends Application {

    private static final String TAG = "CaptiveBridge";

    @Override
    public void onCreate() {
        super.onCreate();
        Log.i(TAG, "app process created, starting portal service");
        startPortalService(this);
    }

    static void startPortalService(Context context) {
        Intent service = new Intent(context, PortalService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(service);
        } else {
            context.startService(service);
        }
    }
}
