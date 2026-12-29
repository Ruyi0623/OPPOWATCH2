package com.zcode.deepchat;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.SweepGradient;
import android.view.View;

/**
 * 语音页的声呐盘：同心圆 + 旋转扫描 + 一圈随声音起伏的轨迹。
 * 比对称的音波柱更安静，也更贴合“深度求索”的意象。
 */
final class SonarView extends View {
    private static final int POINTS = 64;
    private final float[] levels = new float[POINTS];
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sweep = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint trace = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint disc = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint discRing = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();

    private int sonarColor;
    private float smooth;
    private float angle;
    private boolean active = true;
    private long lastTick;

    SonarView(Context c) {
        super(c);
        sonarColor = Ui.color(c, R.color.md_sonar);

        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(dp(0.8f));
        ring.setColor(sonarColor);
        ring.setAlpha(54);

        sweep.setStyle(Paint.Style.FILL);

        trace.setStyle(Paint.Style.STROKE);
        trace.setStrokeWidth(dp(1.6f));
        trace.setStrokeCap(Paint.Cap.ROUND);
        trace.setColor(sonarColor);

        disc.setStyle(Paint.Style.FILL);
        disc.setColor(Ui.color(c, R.color.md_surface_container_high));

        discRing.setStyle(Paint.Style.STROKE);
        discRing.setStrokeWidth(dp(0.9f));
        discRing.setColor(sonarColor);
        discRing.setAlpha(120);
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    void pushLevel(float v) {
        smooth = smooth * 0.55f + v * 0.45f;
        System.arraycopy(levels, 1, levels, 0, POINTS - 1);
        levels[POINTS - 1] = smooth;
        invalidate();
    }

    void reset() {
        smooth = 0;
        for (int i = 0; i < POINTS; i++) levels[i] = 0;
        invalidate();
    }

    void setActive(boolean on) {
        active = on;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float base = Math.min(getWidth(), getHeight()) / 2f - dp(10);
        if (base < dp(36)) base = dp(36);

        // 同心测距环
        canvas.drawCircle(cx, cy, base, ring);
        canvas.drawCircle(cx, cy, base - dp(12), ring);
        canvas.drawCircle(cx, cy, base - dp(24), ring);

        // 旋转扫描扇面
        if (active) {
            if (sweep.getShader() == null) {
                int transparent = Color.argb(0, Color.red(sonarColor),
                        Color.green(sonarColor), Color.blue(sonarColor));
                int soft = Color.argb(56, Color.red(sonarColor),
                        Color.green(sonarColor), Color.blue(sonarColor));
                sweep.setShader(new SweepGradient(cx, cy,
                        new int[]{transparent, soft, transparent},
                        new float[]{0f, 0.12f, 0.24f}));
            }
            canvas.save();
            canvas.rotate(angle, cx, cy);
            canvas.drawCircle(cx, cy, base, sweep);
            canvas.restore();

            long now = System.currentTimeMillis();
            angle = (angle + 1.6f) % 360f;
            if (now - lastTick > 33) {
                lastTick = now;
                postInvalidateDelayed(33);
            }
        }

        // 声音轨迹：绕着圆盘起伏
        path.reset();
        for (int i = 0; i < POINTS; i++) {
            double a = Math.toRadians(-90 + i * (360.0 / POINTS));
            float r = base - dp(5) + levels[i] * dp(9);
            float x = (float) (cx + Math.cos(a) * r);
            float y = (float) (cy + Math.sin(a) * r);
            if (i == 0) path.moveTo(x, y);
            else path.lineTo(x, y);
        }
        canvas.drawPath(path, trace);

        // 中心圆盘 + 细环
        canvas.drawCircle(cx, cy, base * 0.54f, disc);
        canvas.drawCircle(cx, cy, base * 0.54f, discRing);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (active) postInvalidateDelayed(33);
    }
}
