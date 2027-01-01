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
import java.util.Collections;
import java.util.Comparator;
import java.util.Locale;

/**
 * 充电记录仓库：在 BmsData.refresh() 的每次采样里自动判断充电状态并积分记录，
 * 供「充电助手」页面绘制曲线。当前记录持久化到 charge_last.csv，
 * 每次充电结束（自动/手动/下次启动时发现未归档）归档到 charge_history/hist_<startMs>.csv。
 */
public final class ChargeStore {

    private static final String TAG = "BMSPROBE";
    private static final int MAX_POINTS = 3600;
    private static final int MAX_HISTORY = 100;
    private static final int SAMPLE_EVERY_TICKS = 2; // 约 2 秒一个曲线点

    public static final class Pt {
        public long t;
        public float soc, pwr, tmax, tmin, tavg, curr, volt;
    }

    /** 一条历史充电记录摘要。 */
    public static final class Session {
        public long startMs, endMs;
        public boolean auto;
        public double energyKwh;
        public float maxPwr;
        public float startSoc = Float.NaN, endSoc = Float.NaN;
        public float startTmax = Float.NaN, endTmax = Float.NaN;
        public int points;
        public String reason = "";
        public File file;

        public int durationSec() {
            return (int) Math.max(0, (endMs - startMs) / 1000);
        }

        public double avgPowerKw() {
            double h = durationSec() / 3600.0;
            if (h > 0.0005) return energyKwh / h;
            return maxPwr;
        }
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
        // 手动停止后进入“待重新上枪”状态：电流回落到 1A 以下并保持 5 秒后才允许自动开始
        armed = false;
        armedQuiet = 0;
        autoHold = 0;
        quietTicks = 0;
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
        lastStopReason = "";
        addPoint(startMs, soc, pwrKw, tmax, tmin, tavg, curr, volt);
        save();
        Log.i(TAG, "charge start auto=" + auto + " soc=" + soc + " curr=" + curr);
    }

    private void end(String reason) {
        recording = false;
        lastStopReason = reason;
        lastStopAt = System.currentTimeMillis();
        save();
        archiveCurrent(reason);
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

    private File histDir() {
        File d = new File(ctx.getFilesDir(), "charge_history");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    public void save() {
        writeFile(file(), false, 0, "");
    }

    /** 把当前记录归档为一条历史充电记录（按 startMs 去重）。 */
    public void archiveCurrent(String reason) {
        if (pts.isEmpty() || startMs <= 0) return;
        File dir = histDir();
        File f = new File(dir, "hist_" + startMs + ".csv");
        if (!f.exists()) {
            long endMs = lastStopAt >= startMs ? lastStopAt : pts.get(pts.size() - 1).t;
            writeFile(f, true, endMs, reason == null ? "" : reason.replace(',', ' '));
            pruneHistory();
        }
    }

    private void pruneHistory() {
        File[] fs = histDir().listFiles();
        if (fs == null || fs.length <= MAX_HISTORY) return;
        ArrayList<File> list = new ArrayList<File>();
        for (File f : fs) if (f.getName().startsWith("hist_") && f.getName().endsWith(".csv")) list.add(f);
        Collections.sort(list, new Comparator<File>() {
            @Override
            public int compare(File a, File b) {
                return Long.compare(parseStartFromName(a), parseStartFromName(b));
            }
        });
        int remove = list.size() - MAX_HISTORY;
        for (int i = 0; i < remove; i++) list.get(i).delete();
    }

    private static long parseStartFromName(File f) {
        try {
            String n = f.getName();
            return Long.parseLong(n.substring(5, n.length() - 4));
        } catch (Throwable t) {
            return 0;
        }
    }

    private void writeFile(File target, boolean archive, long endMs, String reason) {
        try {
            StringBuilder sb = new StringBuilder();
            sb.append("#meta,").append(startMs).append(',').append(autoStarted ? 1 : 0)
                    .append(',').append(String.format(Locale.US, "%.4f", energyKwh))
                    .append(',').append(String.format(Locale.US, "%.3f", maxPwr));
            if (archive) sb.append(',').append(endMs).append(',').append(reason);
            sb.append('\n');
            sb.append("t,soc,pwr,tmax,tmin,tavg,curr,volt\n");
            for (Pt p : pts) {
                sb.append(p.t).append(',')
                        .append(f(p.soc)).append(',').append(f(p.pwr)).append(',')
                        .append(f(p.tmax)).append(',').append(f(p.tmin)).append(',')
                        .append(f(p.tavg)).append(',').append(f(p.curr)).append(',')
                        .append(f(p.volt)).append('\n');
            }
            Writer w = new OutputStreamWriter(new FileOutputStream(target, false), "UTF-8");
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
            long ms = 0;
            boolean auto = false;
            double en = 0;
            float mp = 0;
            BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(f), "UTF-8"));
            String line;
            while ((line = br.readLine()) != null) {
                if (line.startsWith("#meta,")) {
                    String[] a = line.split(",");
                    if (a.length >= 5) {
                        try { ms = Long.parseLong(a[1].trim()); } catch (Throwable ignore) {}
                        auto = "1".equals(a[2].trim());
                        try { en = Double.parseDouble(a[3].trim()); } catch (Throwable ignore) {}
                        try { mp = Float.parseFloat(a[4].trim()); } catch (Throwable ignore) {}
                    }
                }
            }
            br.close();
            ArrayList<Pt> list = readPoints(f);
            if (list.isEmpty()) return;
            pts.clear();
            pts.addAll(list);
            startMs = ms > 0 ? ms : pts.get(0).t;
            autoStarted = auto;
            energyKwh = en;
            maxPwr = mp;
            startSoc = pts.get(0).soc;
            startTmax = pts.get(0).tmax;
            startTmin = pts.get(0).tmin;
            archiveCurrent("自动归档");
        } catch (Throwable ignore) {
        }
    }

    /** 读取一条记录文件的全部采样点（同时兼容 charge_last.csv 与历史文件）。 */
    public static ArrayList<Pt> readPoints(File f) {
        ArrayList<Pt> out = new ArrayList<Pt>();
        try {
            BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(f), "UTF-8"));
            String line;
            while ((line = br.readLine()) != null) {
                if (line.startsWith("#meta,")) {
                    String[] a = line.split(",");
                    if (a.length >= 5) {
                        // meta 由调用方按需读取；此处仅跳过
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
                    out.add(p);
                } catch (Throwable ignore) {
                }
            }
            br.close();
        } catch (Throwable ignore) {
        }
        return out;
    }

    /** 列出历史充电记录（新的在前）。 */
    public ArrayList<Session> listHistory() {
        ArrayList<Session> out = new ArrayList<Session>();
        File[] fs = histDir().listFiles();
        if (fs == null) return out;
        for (File f : fs) {
            if (!f.getName().startsWith("hist_") || !f.getName().endsWith(".csv")) continue;
            Session s = parseSession(f);
            if (s != null) out.add(s);
        }
        Collections.sort(out, new Comparator<Session>() {
            @Override
            public int compare(Session a, Session b) {
                return Long.compare(b.startMs, a.startMs);
            }
        });
        return out;
    }

    public void deleteHistory(File f) {
        if (f != null && f.exists()) f.delete();
    }

    public static Session parseSession(File f) {
        try {
            Session s = new Session();
            s.file = f;
            BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(f), "UTF-8"));
            String line;
            boolean first = true;
            Pt firstPt = null, lastPt = null;
            while ((line = br.readLine()) != null) {
                if (line.startsWith("#meta,")) {
                    String[] a = line.split(",");
                    if (a.length >= 5) {
                        s.startMs = Long.parseLong(a[1].trim());
                        s.auto = "1".equals(a[2].trim());
                        s.energyKwh = Double.parseDouble(a[3].trim());
                        s.maxPwr = Float.parseFloat(a[4].trim());
                    }
                    if (a.length >= 6) {
                        try { s.endMs = Long.parseLong(a[5].trim()); } catch (Throwable ignore) {}
                    }
                    if (a.length >= 7) {
                        StringBuilder rs = new StringBuilder(a[6]);
                        for (int i = 7; i < a.length; i++) rs.append(',').append(a[i]);
                        s.reason = rs.toString();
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
                    if (firstPt == null) firstPt = p;
                    lastPt = p;
                    s.points++;
                } catch (Throwable ignore) {
                }
            }
            br.close();
            if (firstPt == null || s.startMs <= 0) return null;
            s.startSoc = firstPt.soc;
            s.endSoc = lastPt.soc;
            s.startTmax = firstPt.tmax;
            s.endTmax = lastPt.tmax;
            if (s.endMs < s.startMs) s.endMs = lastPt.t;
            return s;
        } catch (Throwable t) {
            return null;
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
