package com.bms.monitor;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewParent;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

/**
 * 扁平风格趋势图：
 * - 多曲线、左右双 Y 轴，自动取整刻度（1/2/2.5/5×10^n）；
 * - 曲线先做居中滑动平均（可按曲线指定窗口）再单调三次插值，平滑且不过冲；
 * - 顶部图例直接显示每条曲线当前（或选中点）的数值，避免曲线末端标注重叠；
 * - 触摸/拖动可查看任意时刻的数值，松手恢复显示最新值；
 * - 支持固定坐标轴范围（如 SOC 固定 0–100）。
 */
public final class LineChartView extends View {

    public static final class Series {
        public final String name;
        public final int color;
        public final int axis; // 0 左轴，1 右轴
        public final float[] v;
        public final String fmt;
        /** 平滑窗口（采样点数）；0 = 按点数自动选择。对 SOC / 温度等台阶状量化数据可设大一些。 */
        public final int smooth;

        public Series(String name, int color, int axis, float[] v, String fmt) {
            this(name, color, axis, v, fmt, 0);
        }

        public Series(String name, int color, int axis, float[] v, String fmt, int smooth) {
            this.name = name;
            this.color = color;
            this.axis = axis;
            this.v = v;
            this.fmt = fmt;
            this.smooth = smooth;
        }

        public Series(String name, int color, int axis, float[] v) {
            this(name, color, axis, v, "%.1f", 0);
        }
    }

    private long[] times = new long[0];
    private Series[] ss = new Series[0];
    private String empty = "等待充电数据…";
    private final float density;
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint smallPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint vGridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint cursorPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private boolean fixedL = false, fixedR = false;
    private float fixLMin = 0, fixLMax = 100, fixRMin = 0, fixRMax = 100;

    // 最近一次绘制的绘图区（用于触摸取点）
    private float plotL, plotR, plotT, plotB;
    private int plotN = 0;
    private int selIdx = -1;

    private static final int TICKS = 4;

    public LineChartView(Context c) {
        super(c);
        density = c.getResources().getDisplayMetrics().density;
        gridPaint.setColor(Ui.DIVIDER);
        gridPaint.setStrokeWidth(dp(1));
        gridPaint.setStyle(Paint.Style.STROKE);
        vGridPaint.setColor(Ui.DIVIDER);
        vGridPaint.setAlpha(110);
        vGridPaint.setStrokeWidth(dp(1));
        vGridPaint.setStyle(Paint.Style.STROKE);
        vGridPaint.setPathEffect(new DashPathEffect(new float[]{dp(3), dp(5)}, 0));
        textPaint.setColor(Ui.TEXT3);
        textPaint.setTextSize(dp(10.5f));
        smallPaint.setColor(Ui.TEXT3);
        smallPaint.setTextSize(dp(9.5f));
        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeCap(Paint.Cap.ROUND);
        linePaint.setStrokeJoin(Paint.Join.ROUND);
        cursorPaint.setColor(Ui.TEXT2);
        cursorPaint.setStrokeWidth(dp(1));
        cursorPaint.setStyle(Paint.Style.STROKE);
        setFocusable(false);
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
        if (selIdx >= times.length) selIdx = -1;
        invalidate();
    }

    private float dp(double v) {
        return (float) (v * density);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int n = Math.min(times.length, maxSeriesLen());
        if (n < 2 || plotN < 2 || plotR <= plotL) return false;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_MOVE: {
                float x = e.getX();
                if (x < plotL - dp(12) || x > plotR + dp(12)) {
                    if (selIdx >= 0) { selIdx = -1; invalidate(); }
                    return false;
                }
                int idx = Math.round((x - plotL) / (plotR - plotL) * (n - 1));
                if (idx < 0) idx = 0;
                if (idx > n - 1) idx = n - 1;
                if (idx != selIdx) {
                    selIdx = idx;
                    invalidate();
                }
                ViewParent p = getParent();
                if (p != null) p.requestDisallowInterceptTouchEvent(true);
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                if (selIdx >= 0) {
                    selIdx = -1;
                    invalidate();
                }
                return true;
            }
        }
        return super.onTouchEvent(e);
    }

    private int maxSeriesLen() {
        int m = 0;
        for (Series s : ss) if (s.v.length > m) m = s.v.length;
        return m;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int W = getWidth(), H = getHeight();
        if (W <= 0 || H <= 0) return;

        // 1) 计算范围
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
            textPaint.setTextSize(dp(13));
            canvas.drawText(empty, W / 2f, H / 2f, textPaint);
            plotN = 0;
            return;
        }

        double[] lr, rr;
        if (hasL) {
            lr = fixedL ? fixedRange(fixLMin, fixLMax) : niceRange(lmin, lmax, TICKS);
            lmin = lr[0]; lmax = lr[1];
        } else {
            lr = new double[]{0, 1, 1};
        }
        if (hasR) {
            rr = fixedR ? fixedRange(fixRMin, fixRMax) : niceRange(rmin, rmax, TICKS);
            rmin = rr[0]; rmax = rr[1];
        } else {
            rr = new double[]{0, 1, 1};
        }

        double lstep = lr[2];
        double rstep = rr[2];

        // 2) 图例（含当前数值；拖动时显示选中点数值），支持自动换行
        int showIdx = selIdx >= 0 ? Math.min(selIdx, times.length - 1) : -1;
        float legendX = dp(14), legendY = dp(20);
        float legendRowH = dp(17);
        int legendRows = 1;
        for (Series s : ss) {
            if (s.v.length == 0 || !hasValid(s.v)) continue;
            float val = valueAt(s, showIdx >= 0 ? Math.min(showIdx, s.v.length - 1) : latestValidIndex(s));
            String valStr = Float.isNaN(val) ? "—" : String.format(Locale.US, s.fmt, val);
            float nameW = textPaint.measureText(s.name);
            textPaint.setTextSize(dp(10.5f));
            float valW = textPaint.measureText(valStr);
            float itemW = dp(12) + nameW + dp(4) + valW + dp(14);
            if (legendX + itemW > W - dp(10) && legendX > dp(14)) {
                legendX = dp(14);
                legendY += legendRowH;
                legendRows++;
            }
            float cy = legendY - dp(3.6f);
            dotPaint.setColor(s.color);
            canvas.drawCircle(legendX + dp(3), cy, dp(3.2f), dotPaint);
            textPaint.setTextAlign(Paint.Align.LEFT);
            textPaint.setTextSize(dp(10.5f));
            textPaint.setColor(Ui.TEXT2);
            canvas.drawText(s.name, legendX + dp(10), legendY, textPaint);
            textPaint.setColor(s.color);
            textPaint.setFakeBoldText(true);
            canvas.drawText(valStr, legendX + dp(10) + nameW + dp(4), legendY, textPaint);
            textPaint.setFakeBoldText(false);
            legendX += itemW;
        }

        // 3) 绘图区
        float padL = hasL ? dp(42) : dp(14);
        float padR = hasR ? dp(44) : dp(14);
        float padT = legendRows * legendRowH + dp(23);
        float padB = dp(22);
        float l = padL, r = W - padR, t = padT, b = H - padB;
        if (r - l < dp(40) || b - t < dp(30)) return;
        plotL = l; plotR = r; plotT = t; plotB = b;
        plotN = times.length;

        // 4) 横向网格与左右刻度
        for (int i = 0; i <= TICKS; i++) {
            float y = t + (b - t) * i / TICKS;
            if (i > 0 && i < TICKS) canvas.drawLine(l, y, r, y, gridPaint);
            textPaint.setTextSize(dp(10.5f));
            if (hasL) {
                double val = lmax - lstep * i;
                textPaint.setColor(Ui.TEXT3);
                textPaint.setTextAlign(Paint.Align.RIGHT);
                canvas.drawText(fmtTick(val, lstep), l - dp(6), y + dp(3.6f), textPaint);
            }
            if (hasR) {
                double val = rmax - rstep * i;
                textPaint.setColor(Ui.TEXT3);
                textPaint.setTextAlign(Paint.Align.LEFT);
                canvas.drawText(fmtTick(val, rstep), r + dp(6), y + dp(3.6f), textPaint);
            }
        }
        // 底轴
        canvas.drawLine(l, b, r, b, gridPaint);

        // 5) 纵向时间网格：开始 / 1/3 / 2/3 / 结束
        int n = times.length;
        float[] fx = new float[]{0f, 1f / 3f, 2f / 3f, 1f};
        int[] fi = new int[]{
                0,
                n > 1 ? (int) Math.round((n - 1) / 3.0) : 0,
                n > 1 ? (int) Math.round((n - 1) * 2.0 / 3.0) : 0,
                Math.max(0, n - 1)
        };
        for (int k = 1; k < 3; k++) {
            if (n > 2) {
                float x = l + (r - l) * fx[k];
                canvas.drawLine(x, t, x, b, vGridPaint);
            }
        }
        smallPaint.setTextAlign(Paint.Align.LEFT);
        canvas.drawText(fmtTime(times[0]), l, H - dp(5), smallPaint);
        if (n > 2) {
            smallPaint.setTextAlign(Paint.Align.CENTER);
            canvas.drawText(fmtTime(times[fi[1]]), l + (r - l) / 3f, H - dp(5), smallPaint);
            canvas.drawText(fmtTime(times[fi[2]]), l + (r - l) * 2f / 3f, H - dp(5), smallPaint);
        }
        if (n > 1) {
            smallPaint.setTextAlign(Paint.Align.RIGHT);
            canvas.drawText(fmtTime(times[n - 1]), r, H - dp(5), smallPaint);
        }

        // 6) 曲线：居中滑动平均滤掉台阶/毛刺，再用单调三次插值平滑连接
        linePaint.setStrokeWidth(dp(2.1f));
        for (Series s : ss) {
            double mn = s.axis == 0 ? lmin : rmin;
            double mx = s.axis == 0 ? lmax : rmax;
            double span = mx - mn;
            if (span < 1e-9) span = 1;
            int len = Math.min(s.v.length, n);
            if (len == 0) continue;
            linePaint.setColor(s.color);
            float[] sm = smoothSeries(s.v, len, s.smooth);
            Path path = new Path();
            buildCurve(path, sm, len, l, r, t, b, mn, span, n);
            canvas.drawPath(path, linePaint);

            // 最新点（未选中时）或选中点
            int idx = showIdx >= 0 ? showIdx : latestValidIndex(s);
            if (idx >= 0 && idx < len && !Float.isNaN(s.v[idx])) {
                float val = s.v[idx];
                float x = n == 1 ? (l + r) / 2f : l + (r - l) * idx / (n - 1);
                float y = (float) (b - (b - t) * (val - mn) / span);
                if (showIdx >= 0) {
                    dotPaint.setColor(Ui.SURFACE);
                    canvas.drawCircle(x, y, dp(5), dotPaint);
                }
                dotPaint.setColor(s.color);
                canvas.drawCircle(x, y, showIdx >= 0 ? dp(3.4f) : dp(3.0f), dotPaint);
            }
        }

        // 7) 选中光标线与时间标签
        if (showIdx >= 0) {
            float x = n == 1 ? (l + r) / 2f : l + (r - l) * showIdx / (n - 1);
            canvas.drawLine(x, t, x, b, cursorPaint);
            String ts = new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date(times[showIdx]));
            textPaint.setTextSize(dp(10));
            float tw = textPaint.measureText(ts);
            float bx = x - tw / 2f;
            if (bx < l) bx = l;
            if (bx + tw > r) bx = r - tw;
            Paint bg = dotPaint;
            bg.setColor(Ui.SURFACE_2);
            canvas.drawRoundRect(bx - dp(5), t - dp(14), bx + tw + dp(5), t - dp(1), dp(4), dp(4), bg);
            textPaint.setColor(Ui.TEXT);
            textPaint.setTextAlign(Paint.Align.LEFT);
            canvas.drawText(ts, bx, t - dp(4), textPaint);
        }
    }

    /** 居中滑动平均（自动跳过 NaN）；win>0 使用指定窗口，否则按点数自动选择。 */
    private static float[] smoothSeries(float[] v, int len, int win) {
        int w = win > 1 ? win : autoWindow(len);
        float[] out = new float[len];
        if (w <= 1) {
            System.arraycopy(v, 0, out, 0, len);
            return out;
        }
        int half = w / 2;
        for (int i = 0; i < len; i++) {
            float c = v[i];
            if (Float.isNaN(c)) {
                out[i] = Float.NaN;
                continue;
            }
            float sum = 0;
            int cnt = 0;
            int a = Math.max(0, i - half);
            int b = Math.min(len - 1, i + half);
            for (int j = a; j <= b; j++) {
                float x = v[j];
                if (!Float.isNaN(x)) {
                    sum += x;
                    cnt++;
                }
            }
            out[i] = cnt > 0 ? sum / cnt : c;
        }
        return out;
    }

    private static int autoWindow(int len) {
        if (len >= 240) return 9;
        if (len >= 80) return 7;
        if (len >= 24) return 5;
        if (len >= 8) return 3;
        return 1;
    }

    private static float py(float val, float t, float b, double mn, double span) {
        return (float) (b - (b - t) * (val - mn) / span);
    }

    /**
     * 把一串等间隔采样点画成平滑曲线：单调三次 Hermite（Fritsch–Carlson）插值，
     * 始终保持单调不过冲，既不是生硬的折线也不会在峰谷处鼓包。
     */
    private void buildCurve(Path path, float[] ys, int len, float l, float r, float t, float b,
                            double mn, double span, int n) {
        float hpx = n <= 1 ? 0f : (r - l) / (n - 1);
        int i = 0;
        while (i < len) {
            if (Float.isNaN(ys[i])) {
                i++;
                continue;
            }
            int s = i;
            while (i < len && !Float.isNaN(ys[i])) i++;
            int m = i - s;
            float[] px = new float[m];
            float[] pyv = new float[m];
            for (int k = 0; k < m; k++) {
                int idx = s + k;
                px[k] = n <= 1 ? (l + r) / 2f : l + hpx * idx;
                pyv[k] = py(ys[idx], t, b, mn, span);
            }
            path.moveTo(px[0], pyv[0]);
            if (m == 1) continue;
            if (m == 2) {
                path.lineTo(px[1], pyv[1]);
                continue;
            }
            // 各段斜率
            float[] d = new float[m - 1];
            for (int k = 0; k < m - 1; k++) {
                d[k] = (pyv[k + 1] - pyv[k]) / Math.max(1e-3f, px[k + 1] - px[k]);
            }
            float[] tg = new float[m];
            tg[0] = d[0];
            tg[m - 1] = d[m - 2];
            for (int k = 1; k < m - 1; k++) {
                tg[k] = (d[k - 1] * d[k] <= 0) ? 0f : (d[k - 1] + d[k]) / 2f;
            }
            // Fritsch–Carlson 单调性限制
            for (int k = 0; k < m - 1; k++) {
                float dk = d[k];
                if (Math.abs(dk) < 1e-6f) {
                    tg[k] = 0f;
                    tg[k + 1] = 0f;
                    continue;
                }
                float a = tg[k] / dk;
                float bb = tg[k + 1] / dk;
                float sq = a * a + bb * bb;
                if (sq > 9f) {
                    float tau = 3f / (float) Math.sqrt(sq);
                    tg[k] = tau * a * dk;
                    tg[k + 1] = tau * bb * dk;
                }
            }
            for (int k = 0; k < m - 1; k++) {
                float h = px[k + 1] - px[k];
                float c1x = px[k] + h / 3f;
                float c1y = pyv[k] + tg[k] * h / 3f;
                float c2x = px[k + 1] - h / 3f;
                float c2y = pyv[k + 1] - tg[k + 1] * h / 3f;
                path.cubicTo(c1x, c1y, c2x, c2y, px[k + 1], pyv[k + 1]);
            }
        }
    }

    private int latestValidIndex(Series s) {
        int end = Math.min(s.v.length, times.length) - 1;
        for (int i = end; i >= 0; i--) {
            if (!Float.isNaN(s.v[i])) return i;
        }
        return -1;
    }

    private float valueAt(Series s, int idx) {
        if (idx < 0 || idx >= s.v.length) return Float.NaN;
        return s.v[idx];
    }

    private static double[] fixedRange(double min, double max) {
        return new double[]{min, max, (max - min) / TICKS};
    }

    /**
     * 自动量程：包含数据、取整为“好看”的刻度，并保证正好 TICKS 个等分区间，
     * 左右轴因此共用同一组横向网格线。返回 {lo, hi, step}。
     */
    private static double[] niceRange(double min, double max, int ticks) {
        if (Double.isNaN(min) || Double.isNaN(max)) return new double[]{0, 1, 1.0 / ticks};
        double span = max - min;
        if (span < 1e-9) {
            double mid = (max + min) / 2.0;
            double minSpan = Math.max(Math.abs(mid) * 0.10, 0.5);
            min = mid - minSpan / 2.0;
            max = mid + minSpan / 2.0;
            span = max - min;
        }
        double pad = span * 0.08;
        min -= pad;
        max += pad;
        // 最小可视跨度：避免电流/功率几乎不变时纵轴过度放大、满屏都是噪声
        double mid = (min + max) / 2.0;
        double minSpan = Math.max(Math.abs(mid) * 0.05, 1.0);
        if (max - min < minSpan) {
            min = mid - minSpan / 2.0;
            max = mid + minSpan / 2.0;
        }
        double step = niceStep((max - min) / ticks);
        double lo = Math.floor(min / step) * step;
        double hi = lo + step * ticks;
        if (hi < max - 1e-9) {
            lo += step;
            hi += step;
        }
        return new double[]{lo, hi, step};
    }

    private static double niceStep(double raw) {
        if (raw <= 0 || Double.isNaN(raw) || Double.isInfinite(raw)) return 1;
        double exp = Math.floor(Math.log10(raw));
        double f = raw / Math.pow(10, exp);
        double nf;
        if (f <= 1.0) nf = 1.0;
        else if (f <= 2.0) nf = 2.0;
        else if (f <= 2.5) nf = 2.5;
        else if (f <= 5.0) nf = 5.0;
        else nf = 10.0;
        return nf * Math.pow(10, exp);
    }

    private static String fmtTick(double v, double step) {
        if (Math.abs(v) < step * 1e-6) v = 0;
        // 根据步长的最小有效小数位决定刻度标签精度（如 0.25 → 两位小数）
        double a = Math.abs(step);
        int dec = 0;
        while (dec < 4 && Math.abs(a - Math.round(a)) > 1e-6) {
            a *= 10;
            dec++;
        }
        String s = String.format(Locale.US, "%." + dec + "f", v);
        if (dec > 0 && s.indexOf('.') >= 0) {
            s = s.replaceAll("0+$", "");
            if (s.endsWith(".")) s = s.substring(0, s.length() - 1);
        }
        if ("-0".equals(s)) s = "0";
        return s;
    }

    private static boolean hasValid(float[] v) {
        for (float x : v) if (!Float.isNaN(x)) return true;
        return false;
    }

    private static String fmtTime(long ms) {
        return new SimpleDateFormat("HH:mm", Locale.US).format(new Date(ms));
    }
}
