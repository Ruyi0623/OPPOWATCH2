package com.zcode.fanqie;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;

/** 下载设置（目前只有线程数，后续可扩展）。 */
final class Settings {
    static final int MIN_THREADS = 1;
    static final int MAX_THREADS = 12;
    static final int DEFAULT_THREADS = 3;

    static final int THEME_SYSTEM = 0;
    static final int THEME_LIGHT = 1;
    static final int THEME_DARK = 2;

    private Settings() {}

    private static SharedPreferences p(Context c) {
        return c.getSharedPreferences("fanqie", Context.MODE_PRIVATE);
    }

    static int threads(Context c) {
        int n = p(c).getInt("threads", DEFAULT_THREADS);
        return Math.max(MIN_THREADS, Math.min(MAX_THREADS, n));
    }

    static void setThreads(Context c, int n) {
        n = Math.max(MIN_THREADS, Math.min(MAX_THREADS, n));
        p(c).edit().putInt("threads", n).apply();
    }

    // ---------------------------------------------------------------- 外观

    static int theme(Context c) {
        return p(c).getInt("theme", THEME_SYSTEM);
    }

    static void setTheme(Context c, int mode) {
        p(c).edit().putInt("theme", mode).apply();
    }

    static int themeGeneration(Context c) {
        return p(c).getInt("theme_gen", 0);
    }

    static void bumpThemeGeneration(Context c) {
        p(c).edit().putInt("theme_gen", themeGeneration(c) + 1).apply();
    }

    /** 按设置覆盖 UI 模式，让 values / values-night 资源正确切换。 */
    static Context wrap(Context base) {
        int mode = theme(base);
        if (mode == THEME_SYSTEM) return base;
        Configuration cfg = new Configuration(base.getResources().getConfiguration());
        int mask = Configuration.UI_MODE_NIGHT_MASK;
        int night = mode == THEME_DARK
                ? Configuration.UI_MODE_NIGHT_YES : Configuration.UI_MODE_NIGHT_NO;
        cfg.uiMode = (cfg.uiMode & ~mask) | night;
        return base.createConfigurationContext(cfg);
    }
}
