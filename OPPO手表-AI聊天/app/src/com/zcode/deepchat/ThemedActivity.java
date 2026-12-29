package com.zcode.deepchat;

import android.app.Activity;
import android.content.Context;
import android.os.Bundle;

/** 所有页面的基类：按设置强制浅色/深色，并在主题变更后自动重建。 */
public class ThemedActivity extends Activity {
    private int themeGeneration;

    protected int themeRes() {
        return R.style.AppTheme;
    }

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(Settings.wrap(newBase));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        setTheme(themeRes());
        super.onCreate(savedInstanceState);
        themeGeneration = Settings.themeGeneration(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        int gen = Settings.themeGeneration(this);
        if (gen != themeGeneration) {
            themeGeneration = gen;
            recreate();
        }
    }

    void haptic(int ms) {
        try {
            android.os.Vibrator v = (android.os.Vibrator) getSystemService(VIBRATOR_SERVICE);
            if (v != null && v.hasVibrator()) v.vibrate(ms);
        } catch (Throwable ignored) {
        }
    }
}
