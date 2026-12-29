package com.zcode.deepchat;

import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Locale;
import java.util.Random;

/** 开发者卡片连点 7 次进入的声呐彩蛋：点一下，发一声，收一次深度。 */
public class SonarEchoActivity extends ThemedActivity {
    private final Random random = new Random();
    private SonarView sonar;
    private TextView readout;
    private TextView hint;
    private TextView count;
    private int pings;
    private boolean done;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        int surface = Ui.color(this, R.color.md_surface);
        int onSurface = Ui.color(this, R.color.md_on_surface);
        int variant = Ui.color(this, R.color.md_on_surface_variant);
        int sonarColor = Ui.color(this, R.color.md_sonar);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(surface);

        LinearLayout page = Ui.column(this);
        page.setGravity(Gravity.CENTER_HORIZONTAL);
        page.setPadding(Ui.dp(this, 12), Ui.dp(this, 10),
                Ui.dp(this, 12), Ui.dp(this, 10));
        root.addView(page, new FrameLayout.LayoutParams(-1, -1));

        TextView title = Ui.light(this, getString(R.string.echo_title), 16, onSurface);
        title.setGravity(Gravity.CENTER);
        page.addView(title);

        hint = Ui.text(this, getString(R.string.echo_hint), 9, variant, false);
        hint.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams hlp = Ui.lp(this, -1, -2);
        hlp.topMargin = Ui.dp(this, 1);
        page.addView(hint, hlp);

        FrameLayout box = new FrameLayout(this);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, 0, 1f);
        blp.topMargin = Ui.dp(this, 2);
        page.addView(box, blp);

        sonar = new SonarView(this);
        box.addView(sonar, new FrameLayout.LayoutParams(-1, -1));

        readout = Ui.text(this, "待命", 10, variant, true);
        readout.setGravity(Gravity.CENTER);
        box.addView(readout, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER));

        count = Ui.text(this, getString(R.string.echo_count, 0), 9, variant, false);
        count.setGravity(Gravity.CENTER);
        page.addView(count);

        root.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                ping();
            }
        });
        setContentView(root);
    }

    private void ping() {
        if (done) {
            finish();
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
            return;
        }
        pings++;
        haptic(12);
        sonar.pushLevel(0.45f + random.nextFloat() * 0.55f);
        int depth = 180 + random.nextInt(1800);
        readout.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12);
        readout.setTextColor(Ui.color(this, R.color.md_sonar));
        readout.setText(getString(R.string.echo_depth,
                String.format(Locale.US, "%,d", depth)));
        count.setText(getString(R.string.echo_count, pings));
        if (pings >= 7) {
            done = true;
            readout.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 10.5f);
            readout.setText(getString(R.string.echo_surface));
            hint.setText(getString(R.string.echo_back));
        }
    }
}
