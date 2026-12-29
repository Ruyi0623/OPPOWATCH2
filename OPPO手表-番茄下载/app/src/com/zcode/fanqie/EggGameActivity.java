package com.zcode.fanqie;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.SystemClock;
import android.os.Vibrator;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Random;

/**
 * 彩蛋小游戏：在星空里点金色 Spark 星星，20 秒计分。
 * 触发方式：设置页开发者卡片连点 7 次。
 */
public class EggGameActivity extends ThemedActivity {
    private static final String PREF = "fanqie";
    private static final String KEY_BEST = "egg_best";

    private GameView game;
    private LinearLayout overCard;
    private TextView scoreLine;
    private TextView bestLine;
    private int best;
    private boolean overShown;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN
                | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        best = getSharedPreferences(PREF, MODE_PRIVATE).getInt(KEY_BEST, 0);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF141218);

        game = new GameView(this);
        game.setBest(best);
        root.addView(game, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        ImageView close = new ImageView(this);
        close.setImageResource(R.drawable.ic_close);
        close.setColorFilter(0xFFE6E0E9);
        close.setPadding(Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8));
        close.setBackground(Ui.borderless(this));
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(
                Ui.dp(this, 36), Ui.dp(this, 36));
        clp.gravity = Gravity.TOP | Gravity.START;
        clp.leftMargin = Ui.dp(this, 4);
        clp.topMargin = Ui.dp(this, 4);
        close.setLayoutParams(clp);
        close.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        root.addView(close);

        overCard = buildOverCard();
        overCard.setVisibility(View.GONE);
        FrameLayout.LayoutParams olp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        olp.gravity = Gravity.CENTER;
        olp.leftMargin = Ui.dp(this, 16);
        olp.rightMargin = Ui.dp(this, 16);
        overCard.setLayoutParams(olp);
        root.addView(overCard);

        game.setListener(new Listener() {
            @Override
            public void onGameOver(int score) {
                best = Math.max(best, score);
                SharedPreferences sp = getSharedPreferences(PREF, MODE_PRIVATE);
                sp.edit().putInt(KEY_BEST, best).apply();
                game.setBest(best);
                showOver(score);
            }
        });

        setContentView(root);
        game.postDelayed(new Runnable() {
            @Override
            public void run() {
                game.start();
            }
        }, 350);
    }

    private LinearLayout buildOverCard() {
        LinearLayout card = Ui.column(this);
        card.setPadding(Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14));
        card.setBackground(Ui.round(this, 0xFF211F26, 18));

        TextView title = Ui.text(this, "时间到", 18, 0xFFE6E0E9, true);
        title.setGravity(Gravity.CENTER);
        card.addView(title);

        scoreLine = Ui.text(this, "得分 0", 15, 0xFFD0BCFF, true);
        scoreLine.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams slp = Ui.lp(this, -1, -2);
        slp.topMargin = Ui.dp(this, 8);
        scoreLine.setLayoutParams(slp);
        card.addView(scoreLine);

        bestLine = Ui.text(this, "最高 " + best, 10, 0xFFCAC4D0, false);
        bestLine.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams blp = Ui.lp(this, -1, -2);
        blp.topMargin = Ui.dp(this, 2);
        bestLine.setLayoutParams(blp);
        card.addView(bestLine);

        LinearLayout row = Ui.row(this);
        LinearLayout.LayoutParams rlp = Ui.lp(this, -1, -2);
        rlp.topMargin = Ui.dp(this, 12);
        row.setLayoutParams(rlp);

        TextView again = Ui.text(this, "再来一局", 12, 0xFFFFFFFF, true);
        again.setGravity(Gravity.CENTER);
        again.setBackground(Ui.ripple(this, Ui.round(this, 0xFF6750A4, 20)));
        again.setLayoutParams(new LinearLayout.LayoutParams(0, Ui.dp(this, 40), 1f));
        again.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                overCard.setVisibility(View.GONE);
                overShown = false;
                game.start();
            }
        });
        row.addView(again);

        TextView quit = Ui.text(this, "退出", 12, 0xFFE8DEF8, true);
        quit.setGravity(Gravity.CENTER);
        quit.setBackground(Ui.ripple(this, Ui.round(this, 0xFF4A4458, 20)));
        LinearLayout.LayoutParams qlp = new LinearLayout.LayoutParams(0, Ui.dp(this, 40), 1f);
        qlp.leftMargin = Ui.dp(this, 8);
        quit.setLayoutParams(qlp);
        quit.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        row.addView(quit);
        card.addView(row);
        return card;
    }

    private void showOver(int score) {
        if (overShown) return;
        overShown = true;
        scoreLine.setText("得分 " + score);
        bestLine.setText("最高 " + best);
        overCard.setVisibility(View.VISIBLE);
        overCard.setAlpha(0f);
        overCard.setScaleX(0.9f);
        overCard.setScaleY(0.9f);
        overCard.animate().alpha(1f).scaleX(1f).scaleY(1f)
                .setDuration(220).start();
    }

    private void vibrate() {
        try {
            Vibrator v = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
            if (v != null) v.vibrate(8);
        } catch (Exception ignored) {
        }
    }

    // ---------------------------------------------------------------- 游戏画布

    private interface Listener {
        void onGameOver(int score);
    }

    private final class GameView extends View {
        private static final long DURATION_MS = 20000L;
        private final Random random = new Random();
        private final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint starPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint smallPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint popPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path starPath = new Path();

        private float[] bgStars = new float[0];
        private boolean playing;
        private long startAt;
        private int score;
        private int best;
        private float starX = -1;
        private float starY = -1;
        private float starR;
        private long popAt;
        private float popX;
        private float popY;
        private float downX;
        private float downY;
        private boolean downOnStar;
        private long lastHitAt;
        private Listener listener;

        GameView(Context c) {
            super(c);
            bg.setShader(null);
            dot.setColor(0x33FFFFFF);
            starPaint.setColor(0xFFFFC857);
            glowPaint.setColor(0xFFFFC857);
            textPaint.setColor(0xFFE6E0E9);
            textPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            smallPaint.setColor(0xFFCAC4D0);
            popPaint.setColor(0xFFFFD166);
            popPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            starR = dp(30);
        }

        void setListener(Listener l) {
            listener = l;
        }

        void setBest(int b) {
            best = b;
        }

        void start() {
            score = 0;
            playing = true;
            startAt = SystemClock.uptimeMillis();
            popAt = 0;
            spawnStar();
            invalidate();
        }

        private float dp(float v) {
            return v * getResources().getDisplayMetrics().density;
        }

        private float sp(float v) {
            return v * getResources().getDisplayMetrics().scaledDensity;
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            bg.setShader(new LinearGradient(0, 0, 0, h,
                    0xFF1D1B20, 0xFF0F0D13, Shader.TileMode.CLAMP));
            int n = 70;
            bgStars = new float[n * 2];
            for (int i = 0; i < n; i++) {
                bgStars[i * 2] = random.nextFloat() * w;
                bgStars[i * 2 + 1] = random.nextFloat() * h;
            }
            if (!playing) {
                starX = w / 2f;
                starY = h / 2f;
            }
        }

        private void spawnStar() {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;
            float marginX = dp(42);
            float top = dp(86);
            float bottom = dp(56);
            starX = marginX + random.nextFloat() * Math.max(1, w - 2 * marginX);
            starY = top + random.nextFloat() * Math.max(1, h - top - bottom);
            starR = dp(30);
        }

        private void hit() {
            score++;
            vibrate();
            long now = SystemClock.uptimeMillis();
            popAt = now;
            popX = starX;
            popY = starY;
            spawnStar();
            invalidate();
        }

        private boolean hitTest(float x, float y) {
            float dx = x - starX;
            float dy = y - starY;
            float r = Math.max(starR * 1.65f, dp(26));
            return dx * dx + dy * dy <= r * r;
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            if (!playing) return false;
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = e.getX();
                    downY = e.getY();
                    downOnStar = hitTest(downX, downY);
                    return true;
                case MotionEvent.ACTION_UP:
                    if (downOnStar) {
                        float dx = e.getX() - downX;
                        float dy = e.getY() - downY;
                        if (dx * dx + dy * dy <= dp(22) * dp(22)) {
                            long now = SystemClock.uptimeMillis();
                            if (now - lastHitAt > 90) {
                                lastHitAt = now;
                                hit();
                            }
                        }
                    }
                    downOnStar = false;
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    downOnStar = false;
                    return true;
                default:
                    return true;
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            canvas.drawRect(0, 0, w, h, bg);
            float d = dp(1);
            for (int i = 0; i < bgStars.length; i += 2) {
                canvas.drawCircle(bgStars[i], bgStars[i + 1], d * 0.7f, dot);
            }

            long now = SystemClock.uptimeMillis();
            long elapsed = playing ? now - startAt : 0;
            int remain = (int) Math.max(0, (DURATION_MS - elapsed + 999) / 1000);
            if (playing && elapsed >= DURATION_MS) {
                playing = false;
                if (listener != null) listener.onGameOver(score);
            }

            // HUD
            textPaint.setTextSize(sp(26));
            canvas.drawText(String.valueOf(score), dp(48), dp(42), textPaint);
            smallPaint.setTextSize(sp(9));
            canvas.drawText("分数", dp(49), dp(56), smallPaint);
            if (best > 0) {
                canvas.drawText("最高 " + best, dp(49), dp(70), smallPaint);
            }
            String time = remain + "s";
            smallPaint.setTextSize(sp(13));
            float tw = smallPaint.measureText(time);
            canvas.drawText(time, w - dp(16) - tw, dp(34), smallPaint);

            // 星星
            if (starX >= 0) {
                float pulse = 1f + 0.06f * (float) Math.sin(now / 150.0);
                float r = starR * pulse;
                glowPaint.setColor(0x22FFC857);
                canvas.drawCircle(starX, starY, r * 2.0f, glowPaint);
                glowPaint.setColor(0x44FFC857);
                canvas.drawCircle(starX, starY, r * 1.35f, glowPaint);
                buildStar(starX, starY, r);
                canvas.drawPath(starPath, starPaint);
                // 星芯
                Paint core = starPaint;
                core.setAlpha(255);
                canvas.drawCircle(starX, starY, r * 0.14f, core);
            }

            // 开头提示
            if (playing && elapsed < 2600) {
                smallPaint.setTextSize(sp(11));
                String hint = "点金色星星";
                float hw = smallPaint.measureText(hint);
                canvas.drawText(hint, (w - hw) / 2f, h - dp(24), smallPaint);
            }

            // +1 飘字
            if (popAt > 0 && now - popAt < 650) {
                float t = (now - popAt) / 650f;
                popPaint.setAlpha((int) (255 * (1 - t)));
                popPaint.setTextSize(sp(16));
                canvas.drawText("+1", popX - dp(8), popY - dp(12) - dp(22) * t, popPaint);
            }

            if (playing) postInvalidateOnAnimation();
        }

        private void buildStar(float cx, float cy, float r) {
            starPath.reset();
            float inner = r * 0.30f;
            for (int i = 0; i < 8; i++) {
                double a = -Math.PI / 2 + i * Math.PI / 4;
                float rad = (i % 2 == 0) ? r : inner;
                float x = cx + (float) (Math.cos(a) * rad);
                float y = cy + (float) (Math.sin(a) * rad);
                if (i == 0) starPath.moveTo(x, y);
                else starPath.lineTo(x, y);
            }
            starPath.close();
        }
    }
}
