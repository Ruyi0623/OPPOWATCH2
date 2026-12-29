package com.zcode.deepchat;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 启动页：品牌 logo + 呼吸动画，900ms 后进入聊天；点击可跳过。 */
public class SplashActivity extends ThemedActivity {
    private boolean launched;
    private final Handler ui = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        int surface = Ui.color(this, R.color.md_surface);
        int onSurface = Ui.color(this, R.color.md_on_surface);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(surface);

        LinearLayout page = Ui.column(this);
        page.setGravity(Gravity.CENTER);
        page.setPadding(0, 0, 0, Ui.dp(this, 20));
        root.addView(page, new FrameLayout.LayoutParams(-1, -1));

        FrameLayout mark = new FrameLayout(this);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                Ui.dp(this, 88), Ui.dp(this, 88));
        page.addView(mark, llp);
        SonarView sonar = new SonarView(this);
        mark.addView(sonar, new FrameLayout.LayoutParams(-1, -1));

        TextView title = Ui.light(this, "深聊", 22, onSurface);
        title.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tlp = Ui.lp(this, -1, -2);
        tlp.topMargin = Ui.dp(this, 8);
        page.addView(title, tlp);

        TextView sub = Ui.text(this, getString(R.string.app_subtitle), 9,
                Ui.color(this, R.color.md_on_surface_variant), false);
        sub.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams slp = Ui.lp(this, -1, -2);
        slp.topMargin = Ui.dp(this, 3);
        page.addView(sub, slp);

        TextView studio = Ui.text(this, "SparkCore Studio", 8,
                Ui.color(this, R.color.md_outline), false);
        studio.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        flp.bottomMargin = Ui.dp(this, 12);
        root.addView(studio, flp);

        mark.setAlpha(0f);
        mark.setScaleX(0.86f);
        mark.setScaleY(0.86f);
        mark.animate().alpha(1f).scaleX(1f).scaleY(1f)
                .setDuration(480).setInterpolator(new OvershootInterpolator(1.2f)).start();
        title.setAlpha(0f);
        title.animate().alpha(1f).setDuration(420).setStartDelay(90).start();
        sub.setAlpha(0f);
        sub.animate().alpha(1f).setDuration(420).setStartDelay(180).start();

        View.OnClickListener skip = new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                go();
            }
        };
        root.setOnClickListener(skip);
        mark.setOnClickListener(skip);

        setContentView(root);
        ui.postDelayed(new Runnable() {
            @Override
            public void run() {
                go();
            }
        }, 950);
    }

    private void go() {
        if (launched) return;
        launched = true;
        startActivity(new Intent(this, ChatActivity.class));
        overridePendingTransition(0, 0);
        finish();
    }

    @Override
    protected void onDestroy() {
        ui.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
