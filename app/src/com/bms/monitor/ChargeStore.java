package com.bms.monitor;

import android.content.Context;
import android.util.Log;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.util.ArrayList;
import java.util.Locale;

/**
 * 充电记录仓库：在 BmsData.refresh() 的每次采样里自动判断充电状态并积分记录，
 * 供「充电助手」页面绘制曲线。数据同时持久化到应用私有目录 charge_last.csv。
 */
public final class ChargeStore {

    private static final String TAG = "BMSPROBE";
    private static final int MAX_POINTS = 3600;
    private static final int SAMPLE_EVERY_TICKS = 2; // 约 2 秒一个曲线点

    public static final class Pt {
        public long t;
        public float soc, pwr, tmax, tmin, tavg, curr, volt;
    }

    public final ArrayList<Pt> pts = new ArrayList<Pt>();
    public boolean recording = false;
    public boolean autoStarted = false;
    public long startMs = 0;
    public float startSoc = Float.NaN, startTmax = Float.NaN, startTmin = Float.NaN;
    public double energyKwh = 0;
    public float maxPwr = 0;
    public String lastStopReason = "";
    public long lastStopAt = 0;

    private final Context ctx;
    private int tickCount = 0, autoHold = 0, quietTicks = 0, armedQuiet = 0;
    private boolean armed = true;
    private long lastMs = 0;

    public ChargeStore(Context c) {
        ctx = c;
    }

    public boolean hasData() {
        return !pts.isEmpty();
    }

    /** 每秒由 BmsData.refresh() 调用（所有页面共用）。 */
    public void onSample(BmsData d) {
        float curr = d.ok[BmsData.I_CURR] ? (float) d.val[BmsData.I_CURR] : Float.NaN;
        float volt = d.ok[BmsData.I_PACK_V] ? (float) d.val[BmsData.I_PACK_V] : Float.NaN;
        float soc = d.ok[BmsData.I_SOC] ? (float) d.val[BmsData.I_SOC] : Float.NaN;
        float tmax = d.ok[BmsData.I_TMAX] ? (float) d.val[BmsData.I_TMAX] : Float.NaN;
        float tmin = d.ok[BmsData.I_TMIN] ? (float) d.val[BmsData.I_TMIN] : Float.NaN;
        float tavg = d.ok[BmsData.I_TAVG] ? (float) d.val[BmsData.I_TAVG] : Float.NaN;
        boolean parked = !d.ok[BmsData.I_SPEED] || d.val[BmsData.I_SPEED] < 2.0;
        float pwrKw = (!Float.isNaN(curr) && !Float.isNaN(volt))
                ? Math.abs(volt * curr) / 1000f : Float.NaN;

        if (!recording) {
            if (!armed) {
                if (!Float.isNaN(curr) && Math.abs(curr) < 1.0f) {
                    if (++armedQuiet >= 5) { armed = true; armedQuiet = 0; }
                } else {
                    armedQuiet = 0;
                }
            }
            boolean charging = armed && parked && !Float.isNaN(curr) && Math.abs(curr) >= 3.0f
                    && !Float.isNaN(volt) && volt > 200f;
            if (charging) {
                if (++autoHold >= 2) {
                    autoHold = 0;
                    begin(true, soc, tmax, tmin, tavg, curr, volt, pwrKw);
                }
            } else {
                autoHold = 0;
            }
            return;
        }

        long now = System.currentTimeMillis();
        if (!Float.isNaN(pwrKw)) {
            if (pwrKw > maxPwr) maxPwr = pwrKw;
            if (lastMs > 0) energyKwh += pwrKw * (now - lastMs) / 3600000.0;
        }
        lastMs = now;

        if (autoStarted) {
            if (!Float.isNaN(curr) && Math.abs(curr) < 1.0f) quietTicks++; else quietTicks = 0;
            if (quietTicks >= 15) {
                addPoint(now, soc, pwrKw, tmax, tmin, tavg, curr, volt);
                end("充电结束（电流已回落）");
                return;
            }
        }
        tickCount++;
        if (tickCount % SAMPLE_EVERY_TICKS == 0) {
            addPoint(now, soc, pwrKw, tmax, tmin, tavg, curr, volt);
            if (tickCount % 15 == 0) save();
        }
    }

    public void startManual(BmsData d) {
        if (recording) return;
        float curr = d.ok[BmsData.I_CURR] ? (float) d.val[BmsData.I_CURR] : Float.NaN;
        float volt = d.ok[BmsData.I_PACK_V] ? (float) d.val[BmsData.I_PACK_V] : Float.NaN;
        float soc = d.ok[BmsData.I_SOC] ? (float) d.val[BmsData.I_SOC] : Float.NaN;
        float tmax = d.ok[BmsData.I_TMAX] ? (float) d.val[BmsData.I_TMAX] : Float.NaN;
        float tmin = d.ok[BmsData.I_TMIN] ? (float) d.val[BmsData.I_TMIN] : Float.NaN;
        float tavg = d.ok[BmsData.I_TAVG] ? (float) d.val[BmsData.I_TAVG] : Float.NaN;
        float pwrKw = (!Float.isNaN(curr) && !Float.isNaN(volt))
                ? Math.abs(volt * curr) / 1000f : Float.NaN;
        begin(false, soc, tmax, tmin, tavg, curr, volt, pwrKw);
    }

    public void stopManual() {
        if (!recording) return;
        end("已手动停止");
    }

    private void begin(boolean auto, float soc, float tmax, float tmin, float tavg,
                       float curr, float volt, float pwrKw) {
        recording = true;
        autoStarted = auto;
        pts.clear();
        startMs = System.currentTimeMillis();
        startSoc = soc;
        startTmax = tmax;
        startTmin = tmin;
        energyKwh = 0;
        maxPwr = Float.isNaN(pwrKw) ? 0 : pwrKw;
        lastMs = 0;
        tickCount = 0;
        quietTicks = 0;
        autoHold = 0;
        armed = true;
        armedQuiet = 0;
        addPoint(startMs, soc, pwrKw, tmax, tmin, tavg, curr, volt);
        save();
        Log.i(TAG, "charge start auto=" + auto + " soc=" + soc + " curr=" + curr);
    }

    private void end(String reason) {
        recording = false;
        lastStopReason = reason;
        lastStopAt = System.currentTimeMillis();
        save();
        Log.i(TAG, "charge end: " + reason + " pts=" + pts.size() + " energy=" + energyKwh);
    }

    private void addPoint(long t, float soc, float pwr, float tmax, float tmin, float tavg,
                          float curr, float volt) {
        if (pts.size() >= MAX_POINTS) {
            for (int i = pts.size() - 2; i > 0; i -= 2) pts.remove(i);
        }
        Pt p = new Pt();
        p.t = t;
        p.soc = soc;
        p.pwr = pwr;
        p.tmax = tmax;
        p.tmin = tmin;
        p.tavg = tavg;
        p.curr = curr;
        p.volt = volt;
        pts.add(p);
    }

    public int durationSec() {
        if (startMs <= 0) return 0;
        long end = recording ? System.currentTimeMillis()
                : (pts.isEmpty() ? startMs : pts.get(pts.size() - 1).t);
        return (int) Math.max(0, (end - startMs) / 1000);
    }

    public double avgPowerKw() {
        double h = durationSec() / 3600.0;
        if (h > 0.0005) return energyKwh / h;
        return (!pts.isEmpty() && !Float.isNaN(pts.get(pts.size() - 1).pwr)) ? pts.get(pts.size() - 1).pwr : 0;
    }

    private File file() {
        return new File(ctx.getFilesDir(), "charge_last.csv");
    }

    public void save() {
        try {
            StringBuilder sb = new StringBuilder();
            sb.append("#meta,").append(startMs).append(',').append(autoStarted ? 1 : 0)
                    .append(',').append(String.format(Locale.US, "%.4f", energyKwh))
                    .append(',').append(String.format(Locale.US, "%.3f", maxPwr)).append('\n');
            sb.append("t,soc,pwr,tmax,tmin,tavg,curr,volt\n");
            for (Pt p : pts) {
                sb.append(p.t).append(',')
                        .append(f(p.soc)).append(',').append(f(p.pwr)).append(',')
                        .append(f(p.tmax)).append(',').append(f(p.tmin)).append(',')
                        .append(f(p.tavg)).append(',').append(f(p.curr)).append(',')
                        .append(f(p.volt)).append('\n');
            }
            Writer w = new OutputStreamWriter(new FileOutputStream(file(), false), "UTF-8");
            w.write(sb.toString());
            w.close();
        } catch (Throwable ignore) {
        }
    }

    private static String f(float v) {
        return Float.isNaN(v) ? "" : String.format(Locale.US, "%.3f", v);
    }

    public void load() {
        try {
            File f = file();
            if (!f.exists()) return;
            BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(f), "UTF-8"));
            String line;
            pts.clear();
            while ((line = br.readLine()) != null) {
                if (line.startsWith("#meta,")) {
                    String[] a = line.split(",");
                    if (a.length >= 5) {
                        startMs = Long.parseLong(a[1]);
                        autoStarted = a[2].equals("1");
                        energyKwh = Double.parseDouble(a[3]);
                        maxPwr = Float.parseFloat(a[4]);
                    }
                    continue;
                }
                if (line.startsWith("t,")) continue;
                String[] a = line.split(",");
                if (a.length < 8) continue;
                try {
                    Pt p = new Pt();
                    p.t = Long.parseLong(a[0]);
                    p.soc = pf(a[1]);
                    p.pwr = pf(a[2]);
                    p.tmax = pf(a[3]);
                    p.tmin = pf(a[4]);
                    p.tavg = pf(a[5]);
                    p.curr = pf(a[6]);
                    p.volt = pf(a[7]);
                    pts.add(p);
                } catch (Throwable ignore) {
                }
            }
            br.close();
            if (!pts.isEmpty()) {
                startSoc = pts.get(0).soc;
                startTmax = pts.get(0).tmax;
                startTmin = pts.get(0).tmin;
            }
        } catch (Throwable ignore) {
        }
    }

    private static float pf(String s) {
        if (s == null || s.isEmpty()) return Float.NaN;
        try {
            return Float.parseFloat(s);
        } catch (Throwable t) {
            return Float.NaN;
        }
    }
}
