package com.zcode.deepchat;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

/** Material 3 风格的手表 UI 小工具（不依赖 AndroidX）。 */
final class Ui {
    private Ui() {}

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    static int color(Context c, int res) {
        return c.getColor(res);
    }

    static TextView text(Context c, CharSequence s, float sp, int color, boolean medium) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setIncludeFontPadding(false);
        t.setLineSpacing(dp(c, 1.5f), 1f);
        if (medium) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return t;
    }

    /** 细笔画的大字，只用于欢迎页标题和启动页字标。 */
    static TextView light(Context c, CharSequence s, float sp, int color) {
        TextView t = text(c, s, sp, color, false);
        t.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        return t;
    }

    static TextView medium(Context c, CharSequence s, float sp, int color) {
        TextView t = text(c, s, sp, color, true);
        return t;
    }

    static View dot(Context c, int color, float sizeDp) {
        View v = new View(c);
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(color);
        v.setBackground(d);
        int s = dp(c, sizeDp);
        v.setLayoutParams(new LinearLayout.LayoutParams(s, s));
        return v;
    }

    static View hairline(Context c) {
        View v = new View(c);
        v.setBackgroundColor(color(c, R.color.md_outline_variant));
        v.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(c, 0.7f))));
        return v;
    }

    /** 助手回答左侧的“声呐线”：一条竖线 + 顶端一个圆点。 */
    static Drawable depthRule(final Context c) {
        return depthRule(c, R.color.md_sonar);
    }

    static Drawable depthRule(final Context c, final int colorRes) {
        return new Drawable() {
            final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

            {
                p.setColor(color(c, colorRes));
            }

            @Override
            public void draw(Canvas canvas) {
                float w = dp(c, 1.6f);
                float top = dp(c, 6);
                canvas.drawRect(0, top, w, getBounds().height(), p);
                canvas.drawCircle(w / 2f, dp(c, 3.2f), dp(c, 2.2f), p);
            }

            @Override
            public void setAlpha(int alpha) {
                p.setAlpha(alpha);
            }

            @Override
            public void setColorFilter(ColorFilter cf) {
                p.setColorFilter(cf);
            }

            @Override
            public int getOpacity() {
                return PixelFormat.TRANSLUCENT;
            }
        };
    }

    /** 历史页的时间线：左侧一条细线 + 当前条目的声呐点。 */
    static Drawable timelineRule(final Context c) {
        return new Drawable() {
            final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
            final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);

            {
                dot.setColor(color(c, R.color.md_sonar));
                line.setColor(color(c, R.color.md_outline_variant));
            }

            @Override
            public void draw(Canvas canvas) {
                float x = dp(c, 7);
                canvas.drawRect(x - dp(c, 0.35f), 0, x + dp(c, 0.35f),
                        getBounds().height(), line);
                canvas.drawCircle(x, dp(c, 10), dp(c, 2.4f), dot);
            }

            @Override
            public void setAlpha(int alpha) {
                dot.setAlpha(alpha);
                line.setAlpha(alpha);
            }

            @Override
            public void setColorFilter(ColorFilter cf) {
                dot.setColorFilter(cf);
                line.setColorFilter(cf);
            }

            @Override
            public int getOpacity() {
                return PixelFormat.TRANSLUCENT;
            }
        };
    }

    /** 小号文字动作，不带胶囊底色。 */
    static TextView link(Context c, CharSequence label, int color, float sp) {
        TextView t = text(c, label, sp, color, true);
        t.setPadding(dp(c, 6), dp(c, 7), dp(c, 6), dp(c, 7));
        t.setBackground(borderless(c));
        t.setClickable(true);
        return t;
    }

    static LinearLayout column(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    static GradientDrawable round(Context c, int color, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(c, radiusDp));
        return d;
    }

    static GradientDrawable stroke(Context c, int fill, int strokeColor, float radiusDp) {
        GradientDrawable d = round(c, fill, radiusDp);
        d.setStroke(dp(c, 1), strokeColor);
        return d;
    }

    /** 聊天气泡：外侧大圆角，靠说话人一侧的小圆角。 */
    static GradientDrawable bubble(Context c, boolean user) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color(c, user ? R.color.md_user_bubble : R.color.md_bubble));
        float r = dp(c, 15);
        float s = dp(c, 5);
        if (user) {
            d.setCornerRadii(new float[]{r, r, r, r, s, s, r, r});
        } else {
            d.setCornerRadii(new float[]{r, r, r, r, r, r, s, s});
        }
        return d;
    }

    static Drawable ripple(Context c, Drawable content) {
        return new RippleDrawable(ColorStateList.valueOf(color(c, R.color.md_ripple)), content, null);
    }

    static Drawable borderless(Context c) {
        TypedValue tv = new TypedValue();
        c.getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, tv, true);
        return c.getDrawable(tv.resourceId);
    }

    static LinearLayout card(Context c) {
        LinearLayout l = column(c);
        l.setPadding(dp(c, 10), dp(c, 10), dp(c, 10), dp(c, 10));
        l.setBackground(round(c, color(c, R.color.md_surface_container), 14));
        return l;
    }

    static TextView filledButton(Context c, CharSequence label) {
        TextView t = text(c, label, 12, color(c, R.color.md_on_primary), true);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(c, 40));
        t.setPadding(dp(c, 14), dp(c, 8), dp(c, 14), dp(c, 8));
        t.setBackground(ripple(c, round(c, color(c, R.color.md_primary), 20)));
        t.setFocusable(false);
        t.setFocusableInTouchMode(false);
        return t;
    }

    static TextView tonalButton(Context c, CharSequence label) {
        TextView t = text(c, label, 12, color(c, R.color.md_on_primary_container), true);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(c, 40));
        t.setPadding(dp(c, 14), dp(c, 8), dp(c, 14), dp(c, 8));
        t.setBackground(ripple(c, round(c, color(c, R.color.md_primary_container), 20)));
        t.setFocusable(false);
        t.setFocusableInTouchMode(false);
        return t;
    }

    static TextView textButton(Context c, CharSequence label) {
        TextView t = text(c, label, 11, color(c, R.color.md_primary), true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(c, 8), dp(c, 6), dp(c, 8), dp(c, 6));
        t.setBackground(borderless(c));
        t.setFocusable(false);
        t.setFocusableInTouchMode(false);
        return t;
    }

    static TextView chip(Context c, CharSequence label) {
        TextView t = text(c, label, 10, color(c, R.color.md_on_surface_variant), false);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(c, 9), dp(c, 5), dp(c, 9), dp(c, 5));
        t.setBackground(ripple(c, round(c, color(c, R.color.md_surface_container_high), 13)));
        t.setFocusable(false);
        t.setFocusableInTouchMode(false);
        return t;
    }

    static ImageView icon(Context c, int res, int tint, int sizeDp) {
        ImageView iv = new ImageView(c);
        iv.setImageResource(res);
        iv.setColorFilter(tint);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp));
        iv.setLayoutParams(lp);
        return iv;
    }

    static ImageView iconButton(Context c, int res, int tint) {
        ImageView iv = new ImageView(c);
        iv.setImageResource(res);
        iv.setColorFilter(tint);
        int size = dp(c, 36);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
        iv.setLayoutParams(lp);
        iv.setPadding(dp(c, 8), dp(c, 8), dp(c, 8), dp(c, 8));
        iv.setBackground(borderless(c));
        iv.setFocusable(false);
        iv.setFocusableInTouchMode(false);
        return iv;
    }

    static LinearLayout topBar(Activity a, String title, boolean back, View right) {
        LinearLayout bar = row(a);
        bar.setPadding(dp(a, 4), 0, dp(a, 6), 0);
        bar.setBackgroundColor(color(a, R.color.md_surface));
        bar.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(a, 40)));
        if (back) {
            ImageView iv = iconButton(a, R.drawable.ic_back, color(a, R.color.md_on_surface));
            iv.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    a.onBackPressed();
                }
            });
            bar.addView(iv);
        }
        TextView t = text(a, title, 15, color(a, R.color.md_on_surface), true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.leftMargin = back ? dp(a, 2) : dp(a, 8);
        t.setLayoutParams(lp);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        bar.addView(t);
        if (right != null) bar.addView(right);
        return bar;
    }

    /** 品牌小 logo：蓝色圆角方块 + 白色星芒。 */
    static LinearLayout logo(Context c) {
        LinearLayout box = new LinearLayout(c);
        box.setGravity(Gravity.CENTER);
        box.setBackground(round(c, color(c, R.color.md_primary), 9));
        int size = dp(c, 28);
        box.setLayoutParams(new LinearLayout.LayoutParams(size, size));
        ImageView star = new ImageView(c);
        star.setImageResource(R.drawable.ic_spark);
        star.setColorFilter(color(c, R.color.md_on_primary));
        box.addView(star, new LinearLayout.LayoutParams(dp(c, 17), dp(c, 17)));
        return box;
    }

    static View divider(Context c) {
        View v = new View(c);
        v.setBackgroundColor(color(c, R.color.md_outline_variant));
        v.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(c, 0.6f))));
        return v;
    }

    static TextView section(Context c, String label) {
        TextView t = text(c, label, 10, color(c, R.color.md_on_surface_variant), true);
        t.setLetterSpacing(0.06f);
        return t;
    }

    static ProgressBar spinner(Context c) {
        ProgressBar p = new ProgressBar(c);
        p.setIndeterminate(true);
        p.setIndeterminateTintList(ColorStateList.valueOf(color(c, R.color.md_primary)));
        return p;
    }

    static LinearLayout empty(Context c, int iconRes, String message) {
        LinearLayout l = column(c);
        l.setGravity(Gravity.CENTER);
        l.setPadding(dp(c, 12), dp(c, 24), dp(c, 12), dp(c, 24));
        ImageView iv = icon(c, iconRes, color(c, R.color.md_on_surface_variant), 28);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(c, 28), dp(c, 28));
        ilp.gravity = Gravity.CENTER_HORIZONTAL;
        iv.setLayoutParams(ilp);
        l.addView(iv);
        TextView t = text(c, message, 11, color(c, R.color.md_on_surface_variant), false);
        t.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = dp(c, 8);
        tlp.gravity = Gravity.CENTER_HORIZONTAL;
        t.setLayoutParams(tlp);
        l.addView(t);
        return l;
    }

    static EditText field(Context c, String hint) {
        EditText e = new EditText(c);
        e.setHint(hint);
        e.setHintTextColor(color(c, R.color.md_on_surface_variant));
        e.setTextColor(color(c, R.color.md_on_surface));
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        e.setSingleLine(true);
        e.setBackground(stroke(c, color(c, R.color.md_surface_container_lowest),
                color(c, R.color.md_outline_variant), 12));
        e.setPadding(dp(c, 10), dp(c, 7), dp(c, 10), dp(c, 7));
        e.setMinHeight(dp(c, 38));
        e.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        e.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
        e.setIncludeFontPadding(false);
        return e;
    }

    static void margins(View v, int l, int t, int r, int b) {
        if (!(v.getLayoutParams() instanceof ViewGroup.MarginLayoutParams)) return;
        ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) v.getLayoutParams();
        lp.setMargins(dp(v.getContext(), l), dp(v.getContext(), t),
                dp(v.getContext(), r), dp(v.getContext(), b));
        v.setLayoutParams(lp);
    }

    static LinearLayout.LayoutParams lp(Context c, int wDp, int hDp) {
        return new LinearLayout.LayoutParams(
                wDp < 0 ? ViewGroup.LayoutParams.MATCH_PARENT : dp(c, wDp),
                hDp < 0 ? ViewGroup.LayoutParams.WRAP_CONTENT : dp(c, hDp));
    }

    static void toast(Context c, String s) {
        Toast.makeText(c, s, Toast.LENGTH_SHORT).show();
    }

    static String sizeLabel(long bytes) {
        if (bytes >= 1024 * 1024) return String.format(java.util.Locale.US, "%.1f MB", bytes / 1048576f);
        if (bytes >= 1024) return String.format(java.util.Locale.US, "%.0f KB", bytes / 1024f);
        return bytes + " B";
    }
}
