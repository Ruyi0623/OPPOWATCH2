package com.zcode.fanqie;

import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.app.Activity;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 启动图：SparkCore Studio 出品。 */
public class SplashActivity extends ThemedActivity {
    private boolean launched;

    @Override
    protected int themeRes() {
        return R.style.SplashTheme;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(Ui.color(this, R.color.md_surface));

        FrameLayout root = new FrameLayout(this);
        GradientDrawable bg = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Ui.color(this, R.color.md_surface),
                        Ui.color(this, R.color.md_surface_container)});
        root.setBackground(bg);

        LinearLayout center = Ui.column(this);
        center.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams cLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cLp.gravity = Gravity.CENTER;
        center.setLayoutParams(cLp);

        // 光晕 + Logo
        FrameLayout logoWrap = new FrameLayout(this);
        LinearLayout.LayoutParams lwLp = new LinearLayout.LayoutParams(
                Ui.dp(this, 106), Ui.dp(this, 106));
        lwLp.gravity = Gravity.CENTER_HORIZONTAL;
        logoWrap.setLayoutParams(lwLp);
        logoWrap.setBackground(Ui.round(this, Ui.color(this, R.color.md_primary_container), 53));

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.logo);
        FrameLayout.LayoutParams logoLp = new FrameLayout.LayoutParams(
                Ui.dp(this, 86), Ui.dp(this, 86));
        logoLp.gravity = Gravity.CENTER;
        logo.setLayoutParams(logoLp);
        logoWrap.addView(logo);
        center.addView(logoWrap);

        TextView title = Ui.text(this, "FanQie Downloader", 16,
                Ui.color(this, R.color.md_on_surface), true);
        title.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tLp = Ui.lp(this, -1, -2);
        tLp.topMargin = Ui.dp(this, 10);
        title.setLayoutParams(tLp);
        center.addView(title);

        TextView sub = Ui.text(this, "番茄小说下载器", 9.5f,
                Ui.color(this, R.color.md_on_surface_variant), false);
        sub.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams sLp = Ui.lp(this, -1, -2);
        sLp.topMargin = Ui.dp(this, 3);
        sub.setLayoutParams(sLp);
        center.addView(sub);

        TextView studio = Ui.text(this, "SparkCore Studio 出品", 9,
                Ui.color(this, R.color.md_primary), true);
        studio.setGravity(Gravity.CENTER);
        studio.setLetterSpacing(0.1f);
        LinearLayout.LayoutParams stLp = Ui.lp(this, -1, -2);
        stLp.topMargin = Ui.dp(this, 16);
        studio.setLayoutParams(stLp);
        center.addView(studio);
        root.addView(center);

        setContentView(root);

        // 入场动画
        logoWrap.setAlpha(0f);
        logoWrap.setScaleX(0.72f);
        logoWrap.setScaleY(0.72f);
        logoWrap.animate().alpha(1f).scaleX(1f).scaleY(1f)
                .setDuration(520).setInterpolator(new DecelerateInterpolator()).start();

        title.setAlpha(0f);
        title.setTranslationY(Ui.dp(this, 10));
        title.animate().alpha(1f).translationY(0)
                .setStartDelay(160).setDuration(420)
                .setInterpolator(new DecelerateInterpolator()).start();

        sub.setAlpha(0f);
        sub.animate().alpha(1f).setStartDelay(300).setDuration(380).start();

        studio.setAlpha(0f);
        studio.setTranslationY(Ui.dp(this, 6));
        studio.animate().alpha(1f).translationY(0)
                .setStartDelay(480).setDuration(420).start();

        // 轻微呼吸
        ObjectAnimator pulse = ObjectAnimator.ofPropertyValuesHolder(logoWrap,
                PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.035f),
                PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.035f));
        pulse.setStartDelay(700);
        pulse.setDuration(800);
        pulse.setRepeatMode(ObjectAnimator.REVERSE);
        pulse.setRepeatCount(1);
        pulse.start();

        root.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startMain();
            }
        });

        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
            @Override
            public void run() {
                startMain();
            }
        }, 1750);
    }

    private void startMain() {
        if (launched) return;
        launched = true;
        startActivity(new Intent(this, MainActivity.class));
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        finish();
    }
}
