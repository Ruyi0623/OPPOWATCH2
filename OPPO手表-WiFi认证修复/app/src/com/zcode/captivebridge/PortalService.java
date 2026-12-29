package com.zcode.captivebridge;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.os.IBinder;
import android.util.Log;

/**
 * Keeps the app alive (ColorOS force-stops background apps when the screen
 * turns off) and watches for Wi-Fi networks so a portal can be detected and
 * opened even while the watch is asleep.
 */
public class PortalService extends Service {

    private static final String TAG = "CaptiveBridge";
    private static final String CHANNEL = "portal_watch";
    private static final int NOTIFICATION_ID = 1;

    private ConnectivityManager cm;
    private ConnectivityManager.NetworkCallback callback;

    @Override
    public void onCreate() {
        super.onCreate();
        startForeground(NOTIFICATION_ID, buildNotification());
        cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) {
            return;
        }
        callback = new ConnectivityManager.NetworkCallback() {
            @Override
            public void onAvailable(Network network) {
                check(network);
            }

            @Override
            public void onCapabilitiesChanged(Network network, NetworkCapabilities caps) {
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                    check(network);
                }
            }
        };
        NetworkRequest request = new NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .build();
        try {
            cm.registerNetworkCallback(request, callback);
        } catch (Exception e) {
            Log.w(TAG, "registerNetworkCallback failed", e);
        }
        Log.i(TAG, "portal service started");
    }

    private void check(Network network) {
        Log.i(TAG, "wifi network available: " + network);
        new Thread(new Runnable() {
            @Override
            public void run() {
                PortalChecker.checkAndLaunch(getApplicationContext());
            }
        }, "portal-probe").start();
    }

    private Notification buildNotification() {
        NotificationManager nm =
                (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null && nm.getNotificationChannel(CHANNEL) == null) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL, "WiFi 登录", NotificationManager.IMPORTANCE_MIN);
            channel.setShowBadge(false);
            channel.setSound(null, null);
            nm.createNotificationChannel(channel);
        }
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("WiFi 登录")
                .setContentText("自动检测需要网页认证的网络")
                .setOngoing(true)
                .setLocalOnly(true)
                .setShowWhen(false)
                .build();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        if (cm != null && callback != null) {
            try {
                cm.unregisterNetworkCallback(callback);
            } catch (Exception ignored) {
            }
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
