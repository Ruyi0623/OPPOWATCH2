package com.zcode.captivebridge;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkInfo;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.util.Log;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

/**
 * Sign-in page: a full-screen WebView bound to the Wi-Fi network, showing the
 * portal's login form. Closes itself once the connectivity probe succeeds.
 */
public class LoginActivity extends Activity {

    private static final String TAG = "CaptiveBridge";
    private static final long POLL_INTERVAL_MS = 3000;
    private static final long SCREEN_ON_MS = 12000;

    private WebView web;
    private String probeUrl;
    private ConnectivityManager cm;
    private PowerManager.WakeLock wakeLock;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable validator = new Runnable() {
        @Override
        public void run() {
            new Thread(new Runnable() {
                @Override
                public void run() {
                    final boolean ok = PortalChecker.isProbeSuccessful(probeUrl);
                    handler.post(new Runnable() {
                        @Override
                        public void run() {
                            if (isFinishing() || isDestroyed()) {
                                return;
                            }
                            if (ok) {
                                Log.i(TAG, "network validated, closing login page");
                                PortalChecker.cancelPrompt(LoginActivity.this);
                                finish();
                            } else {
                                handler.postDelayed(validator, POLL_INTERVAL_MS);
                            }
                        }
                    });
                }
            }, "portal-validate").start();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Intent intent = getIntent();
        PortalChecker.cancelPrompt(this);
        probeUrl = intent.getStringExtra(PortalChecker.EXTRA_URL);
        if (probeUrl == null || probeUrl.isEmpty()) {
            probeUrl = "http://conn1.oppomobile.com/generate_204";
        }

        cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        Network wifi = findWifiNetwork();
        if (wifi != null) {
            try {
                cm.bindProcessToNetwork(wifi);
            } catch (Exception e) {
                Log.w(TAG, "bindProcessToNetwork failed", e);
            }
        }

        getWindow().addFlags(
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                        | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                        | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                        | WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD);
        wakeScreen();

        web = new WebView(this);
        web.setBackgroundColor(Color.WHITE);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        s.setUserAgentString(PortalChecker.UA);
        web.setWebViewClient(new WebViewClient());
        setContentView(web, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        Log.i(TAG, "loading portal url " + probeUrl);
        web.loadUrl(probeUrl);

        handler.postDelayed(validator, POLL_INTERVAL_MS);
    }

    private void wakeScreen() {
        try {
            PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
            wakeLock = pm.newWakeLock(
                    PowerManager.SCREEN_BRIGHT_WAKE_LOCK | PowerManager.ACQUIRE_CAUSES_WAKEUP,
                    "CaptiveBridge:screen");
            wakeLock.acquire(SCREEN_ON_MS);
        } catch (Exception e) {
            Log.w(TAG, "wake lock failed", e);
        }
    }

    private Network findWifiNetwork() {
        NetworkInfo info = cm.getActiveNetworkInfo();
        if (info != null && info.isConnected() && info.getType() == ConnectivityManager.TYPE_WIFI) {
            for (Network network : cm.getAllNetworks()) {
                NetworkCapabilities nc = cm.getNetworkCapabilities(network);
                if (nc != null && nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                    return network;
                }
            }
        }
        return null;
    }

    @Override
    public void onBackPressed() {
        if (web != null && web.canGoBack()) {
            web.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(validator);
        if (wakeLock != null && wakeLock.isHeld()) {
            wakeLock.release();
        }
        if (web != null) {
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }
}
