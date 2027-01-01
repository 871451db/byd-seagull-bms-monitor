package com.bms.monitor;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** 轻量扁平风格曲线图：多曲线、左右双 Y 轴、可固定坐标轴范围（如 SOC 0–100）、末点数值标注。 */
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

    private long[] times = new long[0];
    private Series[] ss = new Series[0];
    private String empty = "等待充电数据…";
    private final float density;
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private boolean fixedL = false, fixedR = false;
    private float fixLMin = 0, fixLMax = 100, fixRMin = 0, fixRMax = 100;

    public LineChartView(Context c) {
        super(c);
        density = c.getResources().getDisplayMetrics().density;
        gridPaint.setColor(Ui.DIVIDER);
        gridPaint.setStrokeWidth(dp(1));
        textPaint.setColor(Ui.TEXT3);
        textPaint.setTextSize(dp(11));
        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeCap(Paint.Cap.ROUND);
        linePaint.setStrokeJoin(Paint.Join.ROUND);
    }

    public void setEmptyText(String s) {
        empty = s;
    }

    /** 固定某一侧 Y 轴范围，例如 setAxisRange(0, 0, 100) 让 SOC 纵轴固定为 0–100。 */
    public void setAxisRange(int axis, float min, float max) {
        if (max <= min) return;
        if (axis == 0) {
            fixedL = true; fixLMin = min; fixLMax = max;
        } else {
            fixedR = true; fixRMin = min; fixRMax = max;
        }
        invalidate();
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
        float lx = dp(14), ly = dp(20);
        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setTextSize(dp(11));
        for (Series s : ss) {
            if (s.v.length == 0 || !hasValid(s.v)) continue;
            dotPaint.setColor(s.color);
            canvas.drawCircle(lx + dp(4), ly - dp(4), dp(3.5), dotPaint);
            canvas.drawText(s.name, lx + dp(12), ly, textPaint);
            lx += dp(12) + textPaint.measureText(s.name) + dp(16);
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
            textPaint.setTextSize(dp(14));
            canvas.drawText(empty, W / 2f, H / 2f, textPaint);
            return;
        }
        if (hasL) {
            if (fixedL) {
                lmin = fixLMin; lmax = fixLMax;
            } else {
                double[] r = autoRange(lmin, lmax, 0.12);
                lmin = r[0]; lmax = r[1];
            }
        }
        if (hasR) {
            if (fixedR) {
                rmin = fixRMin; rmax = fixRMax;
            } else {
                double[] r = autoRange(rmin, rmax, 0.14);
                rmin = r[0]; rmax = r[1];
                if (rmin < 0 && rmax > 0 && rmin > -rmax * 0.1) rmin = 0;
            }
        }

        float padL = dp(40), padR = dp(42), padT = dp(30), padB = dp(22);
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
        linePaint.setStrokeWidth(dp(2.4));
        int si = 0;
        for (Series s : ss) {
            double mn = s.axis == 0 ? lmin : rmin;
            double mx = s.axis == 0 ? lmax : rmax;
            if (mx - mn < 1e-9) mx = mn + 1;
            int len = Math.min(s.v.length, n);
            linePaint.setColor(s.color);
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
            canvas.drawPath(path, linePaint);
            if (lastIdx >= 0) {
                float val = s.v[lastIdx];
                float x = n == 1 ? (l + r) / 2f : l + (r - l) * lastIdx / (n - 1);
                float y = (float) (b - (b - t) * (val - mn) / (mx - mn));
                dotPaint.setColor(s.color);
                canvas.drawCircle(x, y, dp(3.5), dotPaint);
                // 末点数值标注：奇偶交替放在点上方/下方，避免多曲线同高时重叠
                Paint lp = new Paint(Paint.ANTI_ALIAS_FLAG);
                lp.setColor(s.color);
                lp.setTextSize(dp(10.5f));
                lp.setFakeBoldText(true);
                boolean below = (si % 2 == 1);
                float ty = below ? y + dp(15) : y - dp(7);
                if (!below && ty < t + dp(9)) ty = y + dp(15);
                if (below && ty > b - dp(2)) ty = y - dp(7);
                String label = tick(val, mx - mn);
                if (x - l < dp(36)) {
                    lp.setTextAlign(Paint.Align.LEFT);
                    canvas.drawText(label, x + dp(6), ty, lp);
                } else {
                    lp.setTextAlign(Paint.Align.RIGHT);
                    canvas.drawText(label, x - dp(5), ty, lp);
                }
            }
            si++;
        }
    }

    /** 自动量程：留出边距，并对近乎恒定的曲线保证最小可视跨度，避免刻度数值重复。 */
    private static double[] autoRange(double min, double max, double padRatio) {
        double span = max - min;
        double mid = (max + min) / 2.0;
        double minSpan = Math.max(Math.abs(mid) * 0.04, 0.5);
        if (span < minSpan) {
            return new double[]{mid - minSpan / 2.0, mid + minSpan / 2.0};
        }
        double pad = span * padRatio;
        return new double[]{min - pad, max + pad};
    }

    private static boolean hasValid(float[] v) {
        for (float x : v) if (!Float.isNaN(x)) return true;
        return false;
    }

    private static String tick(double v, double range) {
        if (range >= 20) return String.format(Locale.US, "%.0f", v);
        if (Math.abs(v) >= 100) return range >= 2 ? String.format(Locale.US, "%.1f", v) : String.format(Locale.US, "%.2f", v);
        if (range >= 2) return String.format(Locale.US, "%.1f", v);
        return String.format(Locale.US, "%.2f", v);
    }

    private static String fmtTime(long ms) {
        return new SimpleDateFormat("HH:mm", Locale.US).format(new Date(ms));
    }
}
