package com.zcode.captivebridge;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

public class BootReceiver extends BroadcastReceiver {

    private static final String TAG = "CaptiveBridge";

    @Override
    public void onReceive(Context context, Intent intent) {
        Log.i(TAG, "boot completed, starting portal service");
        MainApplication.startPortalService(context);
    }
}
