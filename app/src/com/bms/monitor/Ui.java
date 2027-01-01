package com.bms.monitor;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 扁平化 Material 风格公共样式与控件工厂。 */
final class Ui {

    static final int BG = Color.rgb(14, 19, 24);
    static final int SURFACE = Color.rgb(25, 32, 40);
    static final int SURFACE_2 = Color.rgb(35, 44, 54);
    static final int DIVIDER = Color.rgb(42, 52, 63);
    static final int PRIMARY = Color.rgb(126, 216, 204);
    static final int ON_PRIMARY = Color.rgb(4, 32, 28);
    static final int TEXT = Color.rgb(231, 236, 242);
    static final int TEXT2 = Color.rgb(163, 175, 189);
    static final int TEXT3 = Color.rgb(124, 136, 150);
    static final int ERROR = Color.rgb(242, 133, 126);

    static final Typeface REG = Typeface.create("sans-serif", Typeface.NORMAL);
    static final Typeface MED = Typeface.create("sans-serif-medium", Typeface.NORMAL);

    private Ui() {
    }

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    static GradientDrawable round(Context c, int fill, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(c, radiusDp));
        return g;
    }

    static GradientDrawable roundStroke(Context c, int fill, int stroke, float radiusDp, float strokeDp) {
        GradientDrawable g = round(c, fill, radiusDp);
        g.setStroke(dp(c, strokeDp), stroke);
        return g;
    }

    static RippleDrawable ripple(Context c, int fill, float radiusDp) {
        GradientDrawable content = round(c, fill, radiusDp);
        return new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), content, null);
    }

    static TextView text(Context c, String s, float sp, int color, boolean medium) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextColor(color);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTypeface(medium ? MED : REG);
        return t;
    }

    /** 扁平按钮：filled=true 为主按钮（主题色底），否则为 tonal 按钮（深色底 + 主题色文字）。 */
    static TextView button(Context c, String s, boolean filled, float radiusDp) {
        TextView b = new TextView(c);
        b.setText(s);
        b.setGravity(Gravity.CENTER);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        b.setTypeface(MED);
        b.setSingleLine(true);
        b.setTextColor(filled ? ON_PRIMARY : PRIMARY);
        b.setBackground(filled ? ripple(c, PRIMARY, radiusDp) : ripple(c, SURFACE_2, radiusDp));
        b.setClickable(true);
        b.setFocusable(true);
        return b;
    }

    static LinearLayout card(Context c, float radiusDp, float padH, float padV) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackground(round(c, SURFACE, radiusDp));
        l.setPadding(dp(c, padH), dp(c, padV), dp(c, padH), dp(c, padV));
        return l;
    }

    static ViewGroup.MarginLayoutParams margins(int w, int h, int left, int top, int right, int bottom) {
        ViewGroup.MarginLayoutParams lp = new ViewGroup.MarginLayoutParams(w, h);
        lp.setMargins(left, top, right, bottom);
        return lp;
    }
}
