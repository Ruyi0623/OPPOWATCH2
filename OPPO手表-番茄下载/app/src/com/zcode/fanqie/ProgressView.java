package com.zcode.fanqie;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/** 圆角进度条（Material 3 linear progress 的简化实现）。 */
final class ProgressView extends View {
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final float radius;
    private float progress;

    ProgressView(Context c, int trackColor, int barColor) {
        super(c);
        track.setColor(trackColor);
        bar.setColor(barColor);
        radius = Ui.dp(c, 3);
    }

    void setProgress(float p) {
        progress = Math.max(0f, Math.min(1f, p));
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float h = getHeight();
        float w = getWidth();
        rect.set(0, 0, w, h);
        canvas.drawRoundRect(rect, radius, radius, track);
        if (progress > 0) {
            rect.set(0, 0, Math.max(h, w * progress), h);
            canvas.drawRoundRect(rect, radius, radius, bar);
        }
    }
}
