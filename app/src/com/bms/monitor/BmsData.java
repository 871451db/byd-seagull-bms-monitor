package com.bms.monitor;

import android.content.Context;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** 全局数据仓库：字段表、定时采集、派生值计算、CSV 记录。主界面与"更多信息"页共用。 */
public final class BmsData {

    public static final int T_INT = 0;
    public static final int T_FLOAT = 1;
    private static final String TAG = "BMSPROBE";

    public static final class F {
        public final String label;
        public final int tx, dev, fid, type;
        public final double min, max;
        public final String fmt;
        public final String unit;

        F(String label, int tx, int dev, int fid, int type, double min, double max, String fmt, String unit) {
            this.label = label; this.tx = tx; this.dev = dev; this.fid = fid; this.type = type;
            this.min = min; this.max = max; this.fmt = fmt; this.unit = unit;
        }
    }

    public static final int I_SOC = 0, I_RANGE = 1, I_SOH = 2, I_PACK_V = 3, I_CURR = 4,
            I_INST_CURR = 5, I_VMAX = 6, I_VMIN = 7, I_TMAX = 8, I_TMIN = 9, I_TAVG = 10,
            I_CELLS = 11, I_PROBES = 12, I_ISO = 13, I_ISO2 = 14, I_CAP = 15,
            I_FMOT_T = 16, I_FINV_T = 17, I_FMOT_I = 18, I_RMOT_T = 19, I_RINV_T = 20,
            I_V12 = 21, I_MILE = 22, I_KWH = 23, I_GEAR = 24, I_SPEED = 25, I_GUN = 26,
            I_BMS = 27, I_TYPE = 28, I_TCTL = 29, I_TCTL_ON = 30;

    public static final F[] FIELDS = new F[]{
            new F("SOC 电量", 7, 1014, 1246777400, T_FLOAT, 0, 100, "%.1f", "%"),
            new F("纯电续航", 5, 1014, 1246765118, T_INT, 0, 1000, "%d", "km"),
            new F("电池健康 SoH", 5, 1014, 1145045032, T_INT, 0, 100, "%d", "%"),
            new F("动力电池总电压", 5, 1009, 1145045000, T_INT, 0, 1000, "%d", "V"),
            new F("动力电池电流", 7, 1009, 1145045016, T_FLOAT, -500, 500, "%.2f", "A"),
            new F("瞬时电流", 7, 1039, 1151336480, T_FLOAT, -500, 500, "%.2f", "A"),
            new F("单体最高电压", 7, 1039, 1147142192, T_FLOAT, 0, 5, "%.3f", "V"),
            new F("单体最低电压", 7, 1039, 1147142160, T_FLOAT, 0, 5, "%.3f", "V"),
            new F("最高单体温度", 5, 1039, 1148190752, T_INT, -40, 150, "%d", "℃"),
            new F("最低单体温度", 5, 1039, 1148190736, T_INT, -40, 150, "%d", "℃"),
            new F("平均单体温度", 5, 1039, 1148190776, T_INT, -40, 150, "%d", "℃"),
            new F("电芯串联数", 5, 1001, 1134559240, T_INT, 1, 500, "%d", "串"),
            new F("温度探针数", 5, 1039, 1134559248, T_INT, 1, 100, "%d", "个"),
            new F("绝缘电阻(BMC)", 5, 1039, 1134559256, T_INT, 0, 100000, "%d", "kΩ"),
            new F("备用绝缘值", 5, 1039, 639631376, T_INT, 0, 100000, "%d", "kΩ"),
            new F("可用容量/功率(原始)", 5, 1039, 1145045048, T_INT, 0, 100000, "%d", ""),
            new F("前电机温度", 5, 1039, 1154482192, T_INT, -40, 200, "%d", "℃"),
            new F("前逆变器温度", 5, 1039, 1154482184, T_INT, -40, 200, "%d", "℃"),
            new F("前电机电流", 7, 1009, 1186988040, T_FLOAT, -500, 500, "%.1f", "A"),
            new F("后电机温度", 5, 1039, 1155530768, T_INT, -40, 200, "%d", "℃"),
            new F("后逆变器温度", 5, 1039, 1155530760, T_INT, -40, 200, "%d", "℃"),
            new F("12V 蓄电池电压", 7, 1001, 1128267816, T_FLOAT, 0, 20, "%.1f", "V"),
            new F("总里程", 5, 1014, 1246765072, T_INT, 0, 3000000, "%d", "km"),
            new F("累计电耗", 7, 1014, 1032871984, T_FLOAT, 0, 1000000, "%.1f", "kWh"),
            new F("挡位", 5, 1011, 555745336, T_INT, 0, 10, "%d", ""),
            new F("车速", 7, 1013, 303038472, T_FLOAT, 0, 250, "%.1f", "km/h"),
            new F("充电枪状态", 5, 1009, 876609586, T_INT, 0, 10, "%d", ""),
            new F("BMS 状态", 5, 1009, 876609560, T_INT, 0, 40, "%d", ""),
            new F("电池/充电类型", 5, 1009, 876609592, T_INT, 0, 10, "%d", ""),
            new F("直冷温控状态", 5, 1009, 1132462112, T_INT, -10, 20, "%d", ""),
            new F("温控在线信号", 5, 1009, 1132462114, T_INT, -10, 20, "%d", ""),
    };

    /** 派生指标：0 单体压差(mV), 1 平均单体电压(V), 2 百公里电耗(kWh/100km) */
    public static final int D_DIFF = 0, D_AVGV = 1, D_KWH100 = 2;
    public static final String[] DERIVED = new String[]{"单体压差", "平均单体电压", "百公里电耗"};

    private static BmsData instance;

    public static synchronized BmsData get(Context ctx) {
        if (instance == null) instance = new BmsData(ctx.getApplicationContext());
        return instance;
    }

    private final Context appCtx;
    private final BmsReader reader;
    public final ChargeStore charge;
    public final double[] val = new double[FIELDS.length];
    public final boolean[] ok = new boolean[FIELDS.length];
    public final String[] txt = new String[FIELDS.length];
    public final double[] derived = new double[DERIVED.length];
    public final boolean[] derivedOk = new boolean[DERIVED.length];
    public final String[] derivedTxt = new String[DERIVED.length];
    public String statusText = "正在初始化…";
    public boolean sdkReady = false;
    public String sdkError = "";
    private int tick = 0;
    private String lastErr = "";

    private BmsData(Context ctx) {
        appCtx = ctx;
        reader = new BmsReader(ctx);
        java.util.Arrays.fill(txt, "—");
        java.util.Arrays.fill(derivedTxt, "—");
        charge = new ChargeStore(appCtx);
        charge.load();
        initAc();
    }

    // ===== 空调面板状态（系统服务 airconditioning -> android.app.AirConditioningManager）=====
    public static final String[] AC_KEYS = new String[]{
            "A/C 电源", "压缩机按键", "风量", "设定温度", "自动模式", "最大制冷",
            "内循环", "前风挡除霜", "后风挡除霜", "出风模式", "预热信号", "温度区状态"};
    public final String[] acTxt = new String[AC_KEYS.length];
    public boolean acReady = false;
    private Object acMgr;
    private Object[] acMethods;
    private static final String[] AC_METHODS = new String[]{
            "getAcPowerButtonState", "getAcCompressorButtonState", "getWindLevel", "getMainTemperatureValue",
            "getAutomaticModeButtonState", "getMaxCoolingButtonState", "getInternalCycleModeButtonState",
            "getFrontDefrostButtonState", "getRearDefrostButtonState", "getWindModeButtonState",
            "getPreHeatSignalState", "getTemperatureAreaState"};

    private void initAc() {
        java.util.Arrays.fill(acTxt, "—");
        try {
            acMgr = appCtx.getSystemService("airconditioning");
            if (acMgr == null) return;
            Class<?> c = acMgr.getClass();
            Object[] ms = new Object[AC_METHODS.length];
            for (int i = 0; i < AC_METHODS.length; i++) {
                java.lang.reflect.Method m = c.getMethod(AC_METHODS[i]);
                m.setAccessible(true);
                ms[i] = m;
            }
            acMethods = ms;
            acReady = true;
        } catch (Throwable t) {
            Log.w(TAG, "AC init fail: " + t);
            acReady = false;
        }
    }

    private void readAc() {
        if (!acReady) return;
        for (int i = 0; i < acMethods.length; i++) {
            try {
                Object r = ((java.lang.reflect.Method) acMethods[i]).invoke(acMgr);
                if (r == null) {
                    acTxt[i] = "—";
                } else if (i == 3) {
                    String t = String.valueOf(r);
                    acTxt[i] = t.matches("-?\\d+(\\.\\d+)?") ? t + " ℃" : t;
                } else {
                    int v = ((Number) r).intValue();
                    if (i == 2) acTxt[i] = v <= 0 ? "关" : (v + " 档");
                    else if (i == 10 || i == 11) acTxt[i] = String.valueOf(v);
                    else acTxt[i] = v == 0 ? "关" : (v == 1 ? "开" : (v == 2 ? "不可用" : String.valueOf(v)));
                }
            } catch (Throwable t) {
                acTxt[i] = "—";
            }
        }
    }

    public synchronized void refresh() {
        if (!reader.ready()) reader.init();
        if (!reader.ready()) {
            sdkReady = false;
            sdkError = reader.errorText();
            statusText = "未连接到车辆 SDK: " + sdkError;
            Log.w(TAG, "binder not ready: " + sdkError);
            return;
        }
        sdkReady = true;
        sdkError = "";

        String firstErr = "";
        for (int i = 0; i < FIELDS.length; i++) {
            F f = FIELDS[i];
            String text;
            boolean isOk = false;
            double v = Double.NaN;
            if (f.type == T_FLOAT) {
                float x = reader.getFloat(f.dev, f.fid);
                double d = x;
                if (!Float.isNaN(x) && d >= f.min && d <= f.max) {
                    isOk = true; v = d;
                    text = String.format(Locale.US, f.fmt, d) + (f.unit.isEmpty() ? "" : " " + f.unit);
                } else {
                    text = "—";
                }
            } else {
                BmsReader.Res r = reader.getInt(f.dev, f.fid);
                double vv = r.ok ? (double) r.value : Double.NaN;
                // 总里程原始单位为 0.1 km
                if (i == I_MILE && r.ok) vv = r.value / 10.0;
                boolean rearAbsent = (i == I_RMOT_T || i == I_RINV_T) && r.ok && r.value <= -40;
                if (r.ok && !rearAbsent && vv >= f.min && vv <= f.max) {
                    isOk = true; v = vv;
                    if (i == I_MILE) text = String.format(Locale.US, "%.1f km", vv);
                    else text = String.format(Locale.US, f.fmt, (long) Math.round(vv)) + (f.unit.isEmpty() ? "" : " " + f.unit);
                } else {
                    text = "—";
                    if (!r.ok && firstErr.isEmpty()) firstErr = "fid " + f.fid + ": " + r.err;
                }
            }
            val[i] = v;
            ok[i] = isOk;
            txt[i] = text;
        }

        // 派生值
        if (ok[I_VMAX] && ok[I_VMIN]) {
            derived[D_DIFF] = (val[I_VMAX] - val[I_VMIN]) * 1000.0;
            derivedOk[D_DIFF] = true;
            derivedTxt[D_DIFF] = String.format(Locale.US, "%.0f mV", derived[D_DIFF]);
        } else {
            derivedOk[D_DIFF] = false; derivedTxt[D_DIFF] = "—";
        }
        if (ok[I_PACK_V] && ok[I_CELLS] && val[I_CELLS] > 0) {
            derived[D_AVGV] = val[I_PACK_V] / val[I_CELLS];
            derivedOk[D_AVGV] = true;
            derivedTxt[D_AVGV] = String.format(Locale.US, "%.3f V", derived[D_AVGV]);
        } else {
            derivedOk[D_AVGV] = false; derivedTxt[D_AVGV] = "—";
        }
        if (ok[I_KWH] && ok[I_MILE] && val[I_MILE] > 0) {
            derived[D_KWH100] = val[I_KWH] * 100.0 / val[I_MILE];
            derivedOk[D_KWH100] = true;
            derivedTxt[D_KWH100] = String.format(Locale.US, "%.2f", derived[D_KWH100]);
        } else {
            derivedOk[D_KWH100] = false; derivedTxt[D_KWH100] = "—";
        }

        lastErr = firstErr;
        String now = new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date());
        statusText = "更新于 " + now + (lastErr.isEmpty() ? "" : " · " + lastErr);

        readAc();
        charge.onSample(this);
        tick++;
        if (tick <= 2 || tick % 5 == 0) {
            Log.i(TAG, "soc=" + (ok[I_SOC] ? val[I_SOC] : -1)
                    + " vmax=" + (ok[I_VMAX] ? val[I_VMAX] : -1)
                    + " vmin=" + (ok[I_VMIN] ? val[I_VMIN] : -1)
                    + " packV=" + (ok[I_PACK_V] ? val[I_PACK_V] : -1)
                    + " tmax=" + (ok[I_TMAX] ? val[I_TMAX] : -999)
                    + " soh=" + (ok[I_SOH] ? val[I_SOH] : -1)
                    + " err=" + firstErr);
        }
    }

    /** 导出当前全部字段到 CSV（一行）。 */
    public synchronized void appendCsv() {
        StringBuilder sb = new StringBuilder(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date()));
        for (int i = 0; i < FIELDS.length; i++) {
            sb.append(',');
            if (ok[i]) {
                if (FIELDS[i].type == T_FLOAT) sb.append(String.format(Locale.US, "%.4f", val[i]));
                else sb.append((long) val[i]);
            }
        }
        sb.append('\n');
        try {
            Writer w = new OutputStreamWriter(new FileOutputStream(csvFile(), true), "UTF-8");
            w.write(sb.toString());
            w.close();
        } catch (Throwable ignore) {
        }
    }

    public void writeCsvHeader() {
        StringBuilder sb = new StringBuilder("time");
        for (F fd : FIELDS) sb.append(',').append(fd.label);
        sb.append('\n');
        try {
            Writer w = new OutputStreamWriter(new FileOutputStream(csvFile(), false), "UTF-8");
            w.write(sb.toString());
            w.close();
        } catch (Throwable ignore) {
        }
    }

    public File csvFile() {
        File dir = appCtx.getExternalFilesDir(null);
        if (dir == null) dir = appCtx.getFilesDir();
        if (!dir.exists()) dir.mkdirs();
        return new File(dir, "bms_log.csv");
    }
}
