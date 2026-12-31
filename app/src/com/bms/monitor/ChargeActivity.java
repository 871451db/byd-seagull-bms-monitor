package com.bms.monitor;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Locale;

/** 充电助手：自动/手动记录充电过程，曲线展示电量、温度、功率、电流变化。 */
public class ChargeActivity extends Activity {

    private static final int C_BG = Color.rgb(14, 17, 22);
    private static final int C_CARD = Color.rgb(26, 34, 48);
    private static final int C_BORDER = Color.rgb(43, 54, 72);
    private static final int C_ACCENT = Color.rgb(51, 214, 200);
    private static final int C_LABEL = Color.rgb(154, 164, 178);
    private static final int C_WHITE = Color.rgb(240, 244, 250);
    private static final int C_RED = Color.rgb(240, 90, 90);

    private static final int C_SOC = Color.rgb(51, 214, 200);
    private static final int C_PWR = Color.rgb(255, 159, 67);
    private static final int C_TMAX = Color.rgb(255, 107, 107);
    private static final int C_TMIN = Color.rgb(130, 177, 255);
    private static final int C_CURR = Color.rgb(190, 150, 255);

    private BmsData data;
    private final Handler handler = new Handler();
    private TextView statusView;
    private TextView vGun, vBms, vType, vSoc, vTemp, vVolt, vCurr, vPwr, vCool, vCoolOn;
    private TextView vDur, vSocChg, vTempChg, vEnergy, vAvgP, vPts;
    private TextView btnStart;
    private TextView hintView;
    private LineChartView chart1, chart2;
    private boolean prevRecording = false;

    private final Runnable loop = new Runnable() {
        @Override
        public void run() {
            data.refresh();
            updateUi();
            updateCharts();
            handler.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        data = BmsData.get(this);
        prevRecording = data.charge.recording;
        setContentView(buildUi());
    }

    private View buildUi() {
        int pad = dp(14);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(C_BG);
        root.setPadding(pad, dp(10), pad, dp(10));

        // 顶栏
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        Button back = new Button(this);
        back.setText("‹ 返回");
        back.setAllCaps(false);
        back.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        back.setTypeface(Typeface.DEFAULT_BOLD);
        back.setBackground(roundRect(C_CARD, C_BORDER, 10));
        back.setTextColor(C_ACCENT);
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        header.addView(back, new LinearLayout.LayoutParams(dp(96), dp(42)));

        TextView title = new TextView(this);
        title.setText("  充电助手");
        title.setTextColor(C_ACCENT);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        header.addView(title);

        statusView = new TextView(this);
        statusView.setTextColor(C_LABEL);
        statusView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        statusView.setGravity(Gravity.END);
        header.addView(statusView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(header);

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams bodyLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        bodyLp.topMargin = dp(8);

        // ===== 左列：状态 + 统计 =====
        ScrollView leftSv = new ScrollView(this);
        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);

        left.addView(sectionTitle("当前状态", false));
        LinearLayout statusCard = makeCard();
        vGun = addRow(statusCard, "充电枪状态");
        vBms = addRow(statusCard, "BMS 状态");
        vType = addRow(statusCard, "电池/充电类型");
        vSoc = addRow(statusCard, "电池 SOC");
        vTemp = addRow(statusCard, "电池温度 高/低/均");
        vVolt = addRow(statusCard, "动力电池总电压");
        vCurr = addRow(statusCard, "动力电池电流");
        vPwr = addRow(statusCard, "充电功率");
        vCool = addRow(statusCard, "直冷状态（电池温控）");
        vCoolOn = addRow(statusCard, "温控在线信号");
        left.addView(statusCard, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView coolNote = new TextView(this);
        coolNote.setText("海鸥为直冷散热：空调压缩机通过冷媒直接冷却电池。状态码 0=关闭 · 1=温控（直冷/加热）工作中 · 2=待机/未触发；插枪充电时若直冷启动应变为 1（待实测校准）。");
        coolNote.setTextColor(C_LABEL);
        coolNote.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        coolNote.setPadding(dp(2), dp(3), dp(2), 0);
        left.addView(coolNote);

        btnStart = new TextView(this);
        btnStart.setGravity(Gravity.CENTER);
        btnStart.setTypeface(Typeface.DEFAULT_BOLD);
        btnStart.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        btnStart.setBackground(roundRect(C_ACCENT, C_ACCENT, 10));
        btnStart.setTextColor(C_BG);
        btnStart.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (data.charge.recording) {
                    data.charge.stopManual();
                    Toast.makeText(ChargeActivity.this, "已停止充电记录", Toast.LENGTH_SHORT).show();
                } else {
                    data.refresh();
                    data.charge.startManual(data);
                    Toast.makeText(ChargeActivity.this, "开始充电记录", Toast.LENGTH_SHORT).show();
                }
                updateUi();
                updateCharts();
            }
        });
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(42));
        blp.topMargin = dp(6);
        left.addView(btnStart, blp);

        hintView = new TextView(this);
        hintView.setText("驻车且电流 ≥ 3 A 时自动开始记录，电流回落到 1 A 以下 15 秒自动停止；也可手动开始/停止。");
        hintView.setTextColor(C_LABEL);
        hintView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        hintView.setPadding(dp(2), dp(4), dp(2), 0);
        left.addView(hintView);

        left.addView(sectionTitle("本次充电记录", true));
        LinearLayout statCard = makeCard();
        vDur = addRow(statCard, "已记录时长");
        vSocChg = addRow(statCard, "SOC 变化");
        vTempChg = addRow(statCard, "最高温度变化");
        vEnergy = addRow(statCard, "充入电量（估算）");
        vAvgP = addRow(statCard, "平均功率");
        vPts = addRow(statCard, "曲线采样点");
        left.addView(statCard, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        leftSv.addView(left, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        body.addView(leftSv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.36f));

        // ===== 右列：两幅曲线 =====
        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setPadding(dp(10), 0, 0, 0);

        right.addView(sectionTitle("电量 SOC（%） · 充电功率（kW）", false));
        chart1 = new LineChartView(this);
        chart1.setBackground(roundRect(C_CARD, C_BORDER, 12));
        chart1.setEmptyText("开始充电后自动绘制曲线");
        right.addView(chart1, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        right.addView(sectionTitle("电池温度（℃） · 电流（A）", true));
        chart2 = new LineChartView(this);
        chart2.setBackground(roundRect(C_CARD, C_BORDER, 12));
        chart2.setEmptyText("开始充电后自动绘制曲线");
        right.addView(chart2, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        body.addView(right, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.64f));
        root.addView(body, bodyLp);
        return root;
    }

    private TextView sectionTitle(String text, boolean topMargin) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(C_ACCENT);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        if (topMargin) t.setPadding(0, dp(6), 0, dp(2));
        else t.setPadding(0, 0, 0, dp(3));
        return t;
    }

    private LinearLayout makeCard() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(roundRect(C_CARD, C_BORDER, 12));
        c.setPadding(dp(12), dp(4), dp(12), dp(4));
        return c;
    }

    private TextView addRow(LinearLayout card, String label) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(1), 0, dp(1));

        TextView l = new TextView(this);
        l.setText(label);
        l.setTextColor(C_LABEL);
        l.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        l.setSingleLine(true);
        row.addView(l, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView v = new TextView(this);
        v.setText("—");
        v.setTextColor(C_WHITE);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        v.setTypeface(Typeface.DEFAULT_BOLD);
        v.setGravity(Gravity.END);
        v.setSingleLine(true);
        row.addView(v, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.25f));

        card.addView(row);
        return v;
    }

    private GradientDrawable roundRect(int fill, int stroke, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(radiusDp));
        g.setStroke(dp(1), stroke);
        return g;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onResume() {
        super.onResume();
        handler.post(loop);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(loop);
    }

    private void updateUi() {
        statusView.setText(data.statusText);
        ChargeStore cs = data.charge;

        vGun.setText(data.txt[BmsData.I_GUN]);
        vBms.setText(data.txt[BmsData.I_BMS]);
        vType.setText(data.txt[BmsData.I_TYPE]);
        vSoc.setText(data.txt[BmsData.I_SOC]);
        vTemp.setText(data.txt[BmsData.I_TMAX] + " / " + data.txt[BmsData.I_TMIN] + " / " + data.txt[BmsData.I_TAVG]);
        vVolt.setText(data.txt[BmsData.I_PACK_V]);
        vCurr.setText(data.txt[BmsData.I_CURR]);

        if (data.ok[BmsData.I_PACK_V] && data.ok[BmsData.I_CURR]) {
            double p = Math.abs(data.val[BmsData.I_PACK_V] * data.val[BmsData.I_CURR]) / 1000.0;
            vPwr.setText(String.format(Locale.US, "%.2f kW", p));
        } else {
            vPwr.setText("—");
        }

        if (data.ok[BmsData.I_TCTL]) {
            int s = (int) Math.round(data.val[BmsData.I_TCTL]);
            if (s == 1) {
                vCool.setText("温控工作中 (1)");
                vCool.setTextColor(C_ACCENT);
            } else if (s == 2) {
                vCool.setText("待机/未触发 (2)");
                vCool.setTextColor(C_WHITE);
            } else if (s == 0) {
                vCool.setText("关闭 (0)");
                vCool.setTextColor(C_WHITE);
            } else {
                vCool.setText("状态码 " + s);
                vCool.setTextColor(C_WHITE);
            }
        } else {
            vCool.setText("—");
            vCool.setTextColor(C_WHITE);
        }
        if (data.ok[BmsData.I_TCTL_ON]) {
            int on = (int) Math.round(data.val[BmsData.I_TCTL_ON]);
            vCoolOn.setText(on == 1 ? "在线 (1)" : (on == 0 ? "未就绪 (0)" : String.valueOf(on)));
        } else {
            vCoolOn.setText("—");
        }

        if (cs.recording) {
            btnStart.setText("■ 停止记录（记录中）");
            btnStart.setBackground(roundRect(C_RED, C_RED, 10));
            btnStart.setTextColor(C_WHITE);
        } else {
            btnStart.setText("▶ 开始充电记录");
            btnStart.setBackground(roundRect(C_ACCENT, C_ACCENT, 10));
            btnStart.setTextColor(C_BG);
        }

        if (cs.recording && prevRecording == false) {
            // just auto-started
        }
        if (prevRecording && !cs.recording && !cs.lastStopReason.isEmpty()) {
            Toast.makeText(this, "充电记录已停止：" + cs.lastStopReason, Toast.LENGTH_SHORT).show();
        }
        prevRecording = cs.recording;

        int dur = cs.durationSec();
        vDur.setText(String.format(Locale.US, "%02d:%02d:%02d", dur / 3600, (dur % 3600) / 60, dur % 60));

        float socNow = !cs.recording && cs.hasData() && !Float.isNaN(cs.pts.get(cs.pts.size() - 1).soc)
                ? cs.pts.get(cs.pts.size() - 1).soc
                : (data.ok[BmsData.I_SOC] ? (float) data.val[BmsData.I_SOC] : Float.NaN);
        if (!Float.isNaN(cs.startSoc) && !Float.isNaN(socNow)) {
            vSocChg.setText(String.format(Locale.US, "%.1f%% → %.1f%%  (+%.1f)", cs.startSoc, socNow, socNow - cs.startSoc));
        } else {
            vSocChg.setText("—");
        }

        float tmaxNow = data.ok[BmsData.I_TMAX] ? (float) data.val[BmsData.I_TMAX] : Float.NaN;
        if (!Float.isNaN(cs.startTmax) && !Float.isNaN(tmaxNow)) {
            vTempChg.setText(String.format(Locale.US, "%.0f℃ → %.0f℃  (%+.0f)", cs.startTmax, tmaxNow, tmaxNow - cs.startTmax));
        } else {
            vTempChg.setText("—");
        }

        vEnergy.setText(cs.hasData() || cs.recording ? String.format(Locale.US, "%.2f kWh", cs.energyKwh) : "—");
        vAvgP.setText(cs.hasData() || cs.recording ? String.format(Locale.US, "%.2f kW", cs.avgPowerKw()) : "—");
        vPts.setText(String.valueOf(cs.pts.size()));
    }

    private void updateCharts() {
        ChargeStore cs = data.charge;
        ArrayList<ChargeStore.Pt> pts = cs.pts;
        int n = pts.size();
        if (n == 0) {
            chart1.setData(new long[0]);
            chart2.setData(new long[0]);
            return;
        }
        long[] ts = new long[n];
        float[] soc = new float[n], pwr = new float[n], tmax = new float[n], tmin = new float[n], curr = new float[n];
        for (int i = 0; i < n; i++) {
            ChargeStore.Pt p = pts.get(i);
            ts[i] = p.t;
            soc[i] = p.soc;
            pwr[i] = p.pwr;
            tmax[i] = p.tmax;
            tmin[i] = p.tmin;
            curr[i] = p.curr;
        }
        chart1.setData(ts,
                new LineChartView.Series("SOC %", C_SOC, 0, soc),
                new LineChartView.Series("功率 kW", C_PWR, 1, pwr));
        chart2.setData(ts,
                new LineChartView.Series("最高温 ℃", C_TMAX, 0, tmax),
                new LineChartView.Series("最低温 ℃", C_TMIN, 0, tmin),
                new LineChartView.Series("电流 A", C_CURR, 1, curr));
    }
}
