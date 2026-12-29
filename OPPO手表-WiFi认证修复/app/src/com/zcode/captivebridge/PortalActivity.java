package com.zcode.captivebridge;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.util.Log;

/**
 * Receives the system's captive-portal sign-in intent
 * (android.net.conn.CAPTIVE_PORTAL) and hands it to the preinstalled OPPO
 * browser's WifiLoginActivity, which knows how to render the login page on
 * this watch. Falls back to our own WebView if that activity is unavailable.
 */
public class PortalActivity extends Activity {

    private static final String TAG = "CaptiveBridge";
    private static final String OPPO_PKG = "com.wearable.browser";
    private static final String OPPO_ACTIVITY = "com.wearable.browser.module.web.ui.WifiLoginActivity";
    private static final String EXTRA_URL = "android.net.extra.CAPTIVE_PORTAL_URL";
    private static final String DEFAULT_PROBE = "http://connectivitycheck.gstatic.com/generate_204";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Intent source = getIntent();
        if (source == null) {
            finish();
            return;
        }
        String url = source.getStringExtra(EXTRA_URL);
        Log.i(TAG, "portal intent received, url=" + url);

        ComponentName oppo = new ComponentName(OPPO_PKG, OPPO_ACTIVITY);
        boolean oppoAvailable = false;
        if (hasPermission("com.wearable.browser.permission.BROWSER_WIFI_LOGIN")) {
            try {
                ActivityInfo info = getPackageManager().getActivityInfo(oppo, 0);
                oppoAvailable = info.exported;
            } catch (PackageManager.NameNotFoundException e) {
                Log.w(TAG, "OPPO login activity not found", e);
            }
        } else {
            Log.w(TAG, "BROWSER_WIFI_LOGIN permission not granted");
        }

        if (oppoAvailable) {
            Intent forward = new Intent(source);
            forward.setComponent(oppo);
            forward.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try {
                startActivity(forward);
                finish();
                return;
            } catch (Exception e) {
                Log.w(TAG, "cannot start OPPO login activity, using fallback", e);
            }
        }

        Intent fallback = new Intent(this, LoginActivity.class);
        Bundle extras = source.getExtras();
        if (extras != null) {
            fallback.putExtras(extras);
        }
        if (url == null || url.isEmpty()) {
            fallback.putExtra(EXTRA_URL, DEFAULT_PROBE);
        }
        startActivity(fallback);
        finish();
    }

    private boolean hasPermission(String permission) {
        return checkCallingOrSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
    }
}
