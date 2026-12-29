package com.zcode.fanqie;

import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** 设置：下载线程数自定义。 */
public class SettingsActivity extends ThemedActivity {
    private TextView value;
    private TextView minus;
    private TextView plus;
    private ScrollView scrollView;
    private boolean changingTheme;
    private int devTaps;
    private long lastDevTap;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(Ui.color(this, R.color.md_surface));

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Ui.color(this, R.color.md_surface));

        LinearLayout page = Ui.column(this);
        page.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        page.addView(Ui.topBar(this, "设置", true, null));

        ScrollView sv = new ScrollView(this);
        scrollView = sv;
        sv.setFillViewport(true);
        LinearLayout body = Ui.column(this);
        body.setPadding(Ui.dp(this, 10), Ui.dp(this, 4), Ui.dp(this, 10), Ui.dp(this, 14));
        sv.addView(body, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout look = Ui.card(this);
        look.addView(Ui.section(this, "外观"));
        LinearLayout lookRow = Ui.row(this);
        LinearLayout.LayoutParams lrLp = Ui.lp(this, -1, -2);
        lrLp.topMargin = Ui.dp(this, 8);
        lookRow.setLayoutParams(lrLp);
        addThemeChip(lookRow, "自动", Settings.THEME_SYSTEM);
        addThemeChip(lookRow, "浅色", Settings.THEME_LIGHT);
        addThemeChip(lookRow, "深色", Settings.THEME_DARK);
        look.addView(lookRow);
        body.addView(look);

        LinearLayout card = Ui.card(this);
        LinearLayout.LayoutParams cardLp = Ui.lp(this, -1, -2);
        cardLp.topMargin = Ui.dp(this, 10);
        card.setLayoutParams(cardLp);
        card.addView(Ui.section(this, "下载线程数"));

        LinearLayout stepper = Ui.row(this);
        stepper.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams stLp = Ui.lp(this, -1, -2);
        stLp.topMargin = Ui.dp(this, 8);
        stepper.setLayoutParams(stLp);

        minus = Ui.tonalButton(this, "−");
        minus.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 22);
        minus.setGravity(Gravity.CENTER);
        minus.setPadding(0, 0, 0, 0);
        minus.setMinWidth(0);
        minus.setMinHeight(0);
        minus.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40)));
        stepper.addView(minus);

        value = Ui.text(this, String.valueOf(Settings.threads(this)), 26,
                Ui.color(this, R.color.md_primary), true);
        value.setGravity(Gravity.CENTER);
        value.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 56), Ui.dp(this, 40)));
        stepper.addView(value);

        plus = Ui.tonalButton(this, "+");
        plus.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 22);
        plus.setGravity(Gravity.CENTER);
        plus.setPadding(0, 0, 0, 0);
        plus.setMinWidth(0);
        plus.setMinHeight(0);
        plus.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40)));
        stepper.addView(plus);
        card.addView(stepper);

        TextView range = Ui.text(this, "线程数 = 并发设备身份数（1 – 12）", 9,
                Ui.color(this, R.color.md_on_surface_variant), false);
        range.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams rLp = Ui.lp(this, -1, -2);
        rLp.topMargin = Ui.dp(this, 4);
        range.setLayoutParams(rLp);
        card.addView(range);

        LinearLayout presets = Ui.row(this);
        LinearLayout.LayoutParams plp = Ui.lp(this, -1, -2);
        plp.topMargin = Ui.dp(this, 8);
        presets.setLayoutParams(plp);
        presets.setGravity(Gravity.CENTER);
        addPreset(presets, "省电", 1);
        addPreset(presets, "推荐", 3);
        addPreset(presets, "极速", 12);
        card.addView(presets);
        body.addView(card);

        LinearLayout tip = Ui.card(this);
        LinearLayout.LayoutParams tLp = Ui.lp(this, -1, -2);
        tLp.topMargin = Ui.dp(this, 10);
        tip.setLayoutParams(tLp);
        tip.addView(Ui.section(this, "说明"));
        TextView text = Ui.text(this,
                "每个线程使用独立的匿名设备身份：番茄按 device_id 限流，多个身份可以真正并行。"
                        + "实测 3 线程约为单身份的 3 倍，6 线程约 5–6 倍；线程越多越快，但同一 IP 过密仍可能被限流，"
                        + "触发后会自动换身份重试。修改后对下一次下载任务生效。",
                9.5f, Ui.color(this, R.color.md_on_surface_variant), false);
        LinearLayout.LayoutParams xLp = Ui.lp(this, -1, -2);
        xLp.topMargin = Ui.dp(this, 5);
        text.setLayoutParams(xLp);
        tip.addView(text);
        body.addView(tip);

        // 开发者卡片
        LinearLayout dev = Ui.card(this);
        LinearLayout.LayoutParams dLp = Ui.lp(this, -1, -2);
        dLp.topMargin = Ui.dp(this, 10);
        dev.setLayoutParams(dLp);
        dev.addView(Ui.section(this, "开发者"));

        LinearLayout devRow = Ui.row(this);
        LinearLayout.LayoutParams drLp = Ui.lp(this, -1, -2);
        drLp.topMargin = Ui.dp(this, 8);
        devRow.setLayoutParams(drLp);

        android.widget.FrameLayout avatarWrap = new android.widget.FrameLayout(this);
        avatarWrap.setBackground(Ui.round(this, Ui.color(this, R.color.md_primary_container), 24));
        avatarWrap.setClipToOutline(true);
        avatarWrap.setLayoutParams(new LinearLayout.LayoutParams(
                Ui.dp(this, 48), Ui.dp(this, 48)));
        android.widget.ImageView avatar = new android.widget.ImageView(this);
        avatar.setImageResource(R.drawable.dev_avatar);
        avatar.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
        avatarWrap.addView(avatar, new android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        devRow.addView(avatarWrap);

        LinearLayout devInfo = Ui.column(this);
        LinearLayout.LayoutParams diLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        diLp.leftMargin = Ui.dp(this, 10);
        devInfo.setLayoutParams(diLp);
        LinearLayout nameRow = Ui.row(this);
        nameRow.addView(Ui.text(this, "如一", 14,
                Ui.color(this, R.color.md_on_surface), true));
        android.widget.ImageView mark = new android.widget.ImageView(this);
        mark.setImageResource(R.drawable.studio_mark);
        mark.setColorFilter(Ui.color(this, R.color.md_primary));
        LinearLayout.LayoutParams markLp = new LinearLayout.LayoutParams(
                Ui.dp(this, 16), Ui.dp(this, 16));
        markLp.leftMargin = Ui.dp(this, 6);
        mark.setLayoutParams(markLp);
        nameRow.addView(mark);
        devInfo.addView(nameRow);
        devInfo.addView(Ui.text(this, "SparkCore Studio", 8.5f,
                Ui.color(this, R.color.md_on_surface_variant), false));
        devInfo.addView(Ui.text(this, "FanQie Downloader v1.0", 8f,
                Ui.color(this, R.color.md_primary), false));
        devRow.addView(devInfo);
        dev.addView(devRow);
        dev.setBackground(Ui.ripple(this, Ui.round(this,
                Ui.color(this, R.color.md_surface_container), 14)));
        dev.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                long now = android.os.SystemClock.elapsedRealtime();
                if (now - lastDevTap > 2500) devTaps = 1;
                else devTaps++;
                lastDevTap = now;
                if (devTaps >= 7) {
                    devTaps = 0;
                    startActivity(new Intent(SettingsActivity.this, EggGameActivity.class));
                    overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
                }
            }
        });
        body.addView(dev);

        page.addView(sv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(page);
        setContentView(root);
        sv.post(new Runnable() {
            @Override
            public void run() {
                sv.scrollTo(0, 0);
            }
        });

        minus.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setThreads(Settings.threads(SettingsActivity.this) - 1);
            }
        });
        plus.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setThreads(Settings.threads(SettingsActivity.this) + 1);
            }
        });
        refresh();
    }

    private void addThemeChip(LinearLayout row, String label, final int mode) {
        TextView chip = Ui.chip(this, label);
        chip.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.leftMargin = Ui.dp(this, 3);
        lp.rightMargin = Ui.dp(this, 3);
        chip.setLayoutParams(lp);
        if (Settings.theme(this) == mode) {
            chip.setBackground(Ui.ripple(this, Ui.round(this,
                    Ui.color(this, R.color.md_primary_container), 13)));
            chip.setTextColor(Ui.color(this, R.color.md_on_primary_container));
            chip.setTypeface(android.graphics.Typeface.create(
                    "sans-serif-medium", android.graphics.Typeface.NORMAL));
        }
        chip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (changingTheme) return;
                if (Settings.theme(SettingsActivity.this) == mode) return;
                changingTheme = true;
                Settings.setTheme(SettingsActivity.this, mode);
                Settings.bumpThemeGeneration(SettingsActivity.this);
                // 等这次触摸结束再重建，避免 UP 事件落到新布局的其它按钮上
                v.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        recreate();
                    }
                }, 250);
            }
        });
        row.addView(chip);
    }

    private void addPreset(LinearLayout row, String label, final int n) {
        TextView chip = Ui.chip(this, label);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = Ui.dp(this, 4);
        lp.rightMargin = Ui.dp(this, 4);
        chip.setLayoutParams(lp);
        chip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setThreads(n);
            }
        });
        row.addView(chip);
    }

    private void setThreads(int n) {
        Settings.setThreads(this, n);
        refresh();
    }

    private void refresh() {
        int n = Settings.threads(this);
        value.setText(String.valueOf(n));
        minus.setAlpha(n > Settings.MIN_THREADS ? 1f : 0.35f);
        plus.setAlpha(n < Settings.MAX_THREADS ? 1f : 0.35f);
        minus.setEnabled(n > Settings.MIN_THREADS);
        plus.setEnabled(n < Settings.MAX_THREADS);
    }
}
