package com.bms.monitor;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** 轻量曲线图：支持多条曲线、左右双 Y 轴、超时横向对齐（按点序号等距）。 */
public final class LineChartView extends View {

    public static final class Series {
        public final String name;
        public final int color;
        public final int axis; // 0 左轴，1 右轴
        public final float[] v;

        public Series(String name, int color, int axis, float[] v) {
            this.name = name;
            this.color = color;
            this.axis = axis;
            this.v = v;
        }
    }

    private static final int C_LABEL = Color.rgb(154, 164, 178);
    private static final int C_GRID = Color.rgb(43, 54, 72);

    private long[] times = new long[0];
    private Series[] ss = new Series[0];
    private String empty = "等待充电数据…";
    private final float density;
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public LineChartView(Context c) {
        super(c);
        density = c.getResources().getDisplayMetrics().density;
        gridPaint.setColor(C_GRID);
        gridPaint.setStrokeWidth(dp(1));
        textPaint.setColor(C_LABEL);
        textPaint.setTextSize(dp(12));
    }

    public void setEmptyText(String s) {
        empty = s;
    }

    public void setData(long[] t, Series... series) {
        times = t == null ? new long[0] : t;
        ss = series == null ? new Series[0] : series;
        invalidate();
    }

    private float dp(double v) {
        return (float) (v * density);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int W = getWidth(), H = getHeight();
        if (W <= 0 || H <= 0) return;

        // 图例
        float lx = dp(12), ly = dp(19);
        textPaint.setTextAlign(Paint.Align.LEFT);
        for (Series s : ss) {
            if (s.v.length == 0 || !hasValid(s.v)) continue;
            Paint sp = new Paint(Paint.ANTI_ALIAS_FLAG);
            sp.setColor(s.color);
            canvas.drawCircle(lx + dp(4), ly - dp(4), dp(4), sp);
            canvas.drawText(s.name, lx + dp(12), ly, textPaint);
            lx += dp(12) + textPaint.measureText(s.name) + dp(18);
        }

        // 范围
        double lmin = Double.MAX_VALUE, lmax = -Double.MAX_VALUE;
        double rmin = Double.MAX_VALUE, rmax = -Double.MAX_VALUE;
        boolean hasL = false, hasR = false;
        for (Series s : ss) {
            for (float v : s.v) {
                if (Float.isNaN(v)) continue;
                if (s.axis == 0) {
                    hasL = true;
                    if (v < lmin) lmin = v;
                    if (v > lmax) lmax = v;
                } else {
                    hasR = true;
                    if (v < rmin) rmin = v;
                    if (v > rmax) rmax = v;
                }
            }
        }
        if (times.length == 0 || (!hasL && !hasR)) {
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTextSize(dp(16));
            canvas.drawText(empty, W / 2f, H / 2f, textPaint);
            textPaint.setTextSize(dp(12));
            return;
        }
        if (hasL) {
            double pad = (lmax - lmin) > 1e-6 ? (lmax - lmin) * 0.10 : Math.max(Math.abs(lmax) * 0.05, 1.0);
            lmin -= pad;
            lmax += pad;
        }
        if (hasR) {
            double pad = (rmax - rmin) > 1e-6 ? (rmax - rmin) * 0.12 : Math.max(Math.abs(rmax) * 0.05, 1.0);
            rmin -= pad;
            rmax += pad;
            if (rmin < 0 && rmax > 0 && rmin > -rmax * 0.1) rmin = 0;
        }

        float padL = dp(46), padR = dp(46), padT = dp(30), padB = dp(22);
        float l = padL, r = W - padR, t = padT, b = H - padB;
        if (r - l < dp(40) || b - t < dp(30)) return;

        // 网格与刻度
        final int TICKS = 4;
        for (int i = 0; i <= TICKS; i++) {
            float y = t + (b - t) * i / TICKS;
            canvas.drawLine(l, y, r, y, gridPaint);
            if (hasL) {
                double val = lmax - (lmax - lmin) * i / TICKS;
                textPaint.setTextAlign(Paint.Align.RIGHT);
                canvas.drawText(tick(val, lmax - lmin), l - dp(6), y + dp(4), textPaint);
            }
            if (hasR) {
                double val = rmax - (rmax - rmin) * i / TICKS;
                textPaint.setTextAlign(Paint.Align.LEFT);
                canvas.drawText(tick(val, rmax - rmin), r + dp(6), y + dp(4), textPaint);
            }
        }

        // 时间刻度
        textPaint.setTextAlign(Paint.Align.LEFT);
        canvas.drawText(fmtTime(times[0]), l, H - dp(5), textPaint);
        if (times.length > 2) {
            textPaint.setTextAlign(Paint.Align.CENTER);
            canvas.drawText(fmtTime(times[times.length / 2]), (l + r) / 2f, H - dp(5), textPaint);
        }
        if (times.length > 1) {
            textPaint.setTextAlign(Paint.Align.RIGHT);
            canvas.drawText(fmtTime(times[times.length - 1]), r, H - dp(5), textPaint);
        }

        // 曲线
        int n = times.length;
        for (Series s : ss) {
            double mn = s.axis == 0 ? lmin : rmin;
            double mx = s.axis == 0 ? lmax : rmax;
            if (mx - mn < 1e-9) mx = mn + 1;
            int len = Math.min(s.v.length, n);
            Paint lp = new Paint(Paint.ANTI_ALIAS_FLAG);
            lp.setColor(s.color);
            lp.setStyle(Paint.Style.STROKE);
            lp.setStrokeWidth(dp(2.4));
            lp.setStrokeCap(Paint.Cap.ROUND);
            lp.setStrokeJoin(Paint.Join.ROUND);
            Path path = new Path();
            boolean started = false;
            int lastIdx = -1;
            for (int i = 0; i < len; i++) {
                float val = s.v[i];
                if (Float.isNaN(val)) {
                    started = false;
                    continue;
                }
                float x = n == 1 ? (l + r) / 2f : l + (r - l) * i / (n - 1);
                float y = (float) (b - (b - t) * (val - mn) / (mx - mn));
                if (!started) {
                    path.moveTo(x, y);
                    started = true;
                } else {
                    path.lineTo(x, y);
                }
                lastIdx = i;
            }
            canvas.drawPath(path, lp);
            if (lastIdx >= 0) {
                float val = s.v[lastIdx];
                float x = n == 1 ? (l + r) / 2f : l + (r - l) * lastIdx / (n - 1);
                float y = (float) (b - (b - t) * (val - mn) / (mx - mn));
                Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
                dot.setColor(s.color);
                canvas.drawCircle(x, y, dp(3.5), dot);
            }
        }
    }

    private static boolean hasValid(float[] v) {
        for (float x : v) if (!Float.isNaN(x)) return true;
        return false;
    }

    private static String tick(double v, double range) {
        if (range >= 20 || Math.abs(v) >= 100) return String.format(Locale.US, "%.0f", v);
        if (range >= 2) return String.format(Locale.US, "%.1f", v);
        return String.format(Locale.US, "%.2f", v);
    }

    private static String fmtTime(long ms) {
        return new SimpleDateFormat("HH:mm", Locale.US).format(new Date(ms));
    }
}
