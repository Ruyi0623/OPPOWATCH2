package com.zcode.sumgr;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** Material 3 风格的手表 UI 小工具（深色，不依赖 AndroidX）。 */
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
        t.setTypeface(Typeface.create(medium ? "sans-serif-medium" : "sans-serif",
                Typeface.NORMAL));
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
        d.setStroke(Math.max(1, dp(c, 0.9f)), strokeColor);
        return d;
    }

    static Drawable ripple(Context c, Drawable content) {
        return new RippleDrawable(ColorStateList.valueOf(color(c, R.color.md_ripple)),
                content, null);
    }

    static Drawable rippleOnly(Context c) {
        return new RippleDrawable(ColorStateList.valueOf(color(c, R.color.md_ripple)),
                null, null);
    }

    static LinearLayout card(Context c) {
        LinearLayout l = column(c);
        l.setPadding(dp(c, 12), dp(c, 11), dp(c, 12), dp(c, 11));
        l.setBackground(round(c, color(c, R.color.md_surface_container), 18));
        return l;
    }

    static TextView section(Context c, String label) {
        TextView t = text(c, label, 9.5f, color(c, R.color.md_on_surface_variant), true);
        t.setLetterSpacing(0.06f);
        return t;
    }

    static TextView chip(Context c, CharSequence label, boolean selected) {
        TextView t = text(c, label, 10f, color(c, R.color.md_on_surface_variant), true);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setMinHeight(dp(c, 33));
        t.setPadding(dp(c, 6), dp(c, 7), dp(c, 6), dp(c, 7));
        styleChip(c, t, selected);
        t.setClickable(true);
        t.setFocusable(false);
        t.setFocusableInTouchMode(false);
        return t;
    }

    static void styleChip(Context c, TextView t, boolean selected) {
        t.setTextColor(selected ? color(c, R.color.md_on_primary_container)
                : color(c, R.color.md_on_surface_variant));
        t.setBackground(ripple(c, selected
                ? stroke(c, color(c, R.color.md_primary_container),
                        color(c, R.color.md_primary), 16)
                : round(c, color(c, R.color.md_surface_container_high), 16)));
    }

    static TextView iconButton(Context c, CharSequence glyph, int colorRes, int sizeDp, float sp) {
        TextView t = text(c, glyph, sp, color(c, colorRes), true);
        t.setGravity(Gravity.CENTER);
        int s = dp(c, sizeDp);
        t.setLayoutParams(new LinearLayout.LayoutParams(s, s));
        t.setBackground(ripple(c, round(c, color(c, R.color.md_surface_container_high),
                sizeDp / 2f)));
        t.setPadding(0, 0, 0, 0);
        t.setMinWidth(0);
        t.setMinHeight(0);
        t.setClickable(true);
        t.setFocusable(false);
        t.setFocusableInTouchMode(false);
        return t;
    }

    static View hairline(Context c) {
        View v = new View(c);
        v.setBackgroundColor(color(c, R.color.md_outline_variant));
        v.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(c, 0.7f))));
        return v;
    }

    static LinearLayout topBar(Activity a, String title, View right) {
        LinearLayout bar = row(a);
        bar.setPadding(dp(a, 16), dp(a, 10), dp(a, 12), dp(a, 4));
        TextView t = text(a, title, 20, color(a, R.color.md_on_surface), true);
        bar.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        if (right != null) bar.addView(right);
        return bar;
    }

    static void toast(Context c, String s) {
        Toast.makeText(c, s, Toast.LENGTH_SHORT).show();
    }
}
