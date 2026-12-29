package com.zcode.captivebridge;

import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.util.Log;

import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Detects a captive portal on the connected Wi-Fi without relying on the ROM's
 * own check (which disconnects the network instead of showing a login page)
 * and launches the sign-in WebView.
 */
final class PortalChecker {

    private static final String TAG = "CaptiveBridge";
    static final String EXTRA_URL = "android.net.extra.CAPTIVE_PORTAL_URL";
    private static final int ALERT_NOTIFICATION_ID = 2;
    static final String UA =
            "Mozilla/5.0 (Linux; Android 8.1.0; OW20W2) AppleWebKit/537.36 "
                    + "(KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36";

    private static final String[] PROBE_URLS = {
            "http://conn1.oppomobile.com/generate_204",
            "http://connectivitycheck.gstatic.com/generate_204",
            "http://www.google.cn/generate_204",
            "http://114.114.114.114/",
    };

    private static long sLastPromptAt;
    private static String sLastPromptNetwork;

    private PortalChecker() {
    }

    static void checkAndLaunch(Context context) {
        ConnectivityManager cm =
                (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) {
            return;
        }

        Network wifi = findWifiNetwork(cm);
        if (wifi == null) {
            Log.d(TAG, "no wifi network, skip");
            return;
        }
        String key = wifi.toString();
        if (key.equals(sLastPromptNetwork) && System.currentTimeMillis() - sLastPromptAt < 15000) {
            Log.d(TAG, "prompt recently shown, skip");
            return;
        }

        try {
            cm.bindProcessToNetwork(wifi);
        } catch (Exception e) {
            Log.w(TAG, "bindProcessToNetwork failed", e);
        }

        for (int attempt = 0; attempt < 3; attempt++) {
            String portal = probeOnce();
            if (portal == null) {
                Log.d(TAG, "network looks normal");
                cancelPrompt(context);
                return;
            }
            if (!portal.isEmpty()) {
                Log.i(TAG, "captive portal detected via " + portal);
                sLastPromptNetwork = key;
                sLastPromptAt = System.currentTimeMillis();
                prompt(context, portal);
                return;
            }
            sleep(3000);
        }
        Log.d(TAG, "probe inconclusive, giving up");
    }

    /**
     * @return null when the network responds 204 (normal), a probe URL when an
     *         HTTP response other than 204 arrives (captive portal), or "" when
     *         every probe failed at the network level.
     */
    private static String probeOnce() {
        for (String url : PROBE_URLS) {
            int code = probe(url);
            if (code == 204) {
                return null;
            }
            if (code > 0) {
                return url;
            }
        }
        return "";
    }

    private static int probe(String url) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(4000);
            connection.setReadTimeout(4000);
            connection.setRequestProperty("User-Agent", UA);
            connection.setRequestProperty("Cache-Control", "no-cache");
            int code = connection.getResponseCode();
            Log.d(TAG, "probe " + url + " -> " + code);
            return code;
        } catch (Exception e) {
            Log.d(TAG, "probe " + url + " failed: " + e);
            return -1;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private static Network findWifiNetwork(ConnectivityManager cm) {
        for (Network network : cm.getAllNetworks()) {
            NetworkCapabilities nc = cm.getNetworkCapabilities(network);
            if (nc != null && nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                return network;
            }
        }
        return null;
    }

    static boolean isProbeSuccessful(String probeUrl) {
        return probe(probeUrl) == 204;
    }

    static void cancelPrompt(Context context) {
        try {
            NotificationManager nm =
                    (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) {
                nm.cancel(ALERT_NOTIFICATION_ID);
            }
        } catch (Exception e) {
            Log.w(TAG, "cannot cancel portal notification", e);
        }
    }

    private static void prompt(Context context, String url) {
        Intent intent = new Intent(context, LoginActivity.class);
        intent.putExtra(EXTRA_URL, url);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        try {
            context.startActivity(intent);
        } catch (Exception e) {
            Log.w(TAG, "cannot start login activity", e);
        }
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
