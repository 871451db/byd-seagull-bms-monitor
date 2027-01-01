package com.bms.monitor;

import android.app.Activity;
import android.content.Intent;
import android.content.res.Configuration;
import android.os.Bundle;
import android.os.Handler;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Locale;

/** 充电助手：自动/手动记录充电过程，曲线展示电量、温度、功率、电流变化；支持横竖屏与历史记录。 */
public class ChargeActivity extends Activity {

    private static final int C_SOC = Ui.PRIMARY;
    private static final int C_PWR = android.graphics.Color.rgb(245, 181, 107);
    private static final int C_TMAX = android.graphics.Color.rgb(242, 139, 130);
    private static final int C_TMIN = android.graphics.Color.rgb(138, 180, 248);
    private static final int C_CURR = android.graphics.Color.rgb(197, 138, 249);
    private static final int C_STOP_BG = android.graphics.Color.rgb(179, 38, 30);

    private BmsData data;
    private final Handler handler = new Handler();
    private TextView statusView;
    private TextView vGun, vBms, vType, vSoc, vTemp, vVolt, vCurr, vPwr, vCool, vCoolOn;
    private TextView vDur, vSocChg, vTempChg, vEnergy, vAvgP, vPts;
    private TextView btnStart, btnHistory;
    private LineChartView chart1, chart2;
    private boolean prevRecording = false;
    private boolean landscape = true;
    private int histCount = -1;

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
        landscape = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        setContentView(buildUi());
    }

    private View buildUi() {
        int pad = Ui.dp(this, landscape ? 16 : 18);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BG);
        root.setPadding(pad, Ui.dp(this, 10), pad, Ui.dp(this, 10));

        // 顶栏
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView back = Ui.button(this, "‹", false, 12);
        back.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 22);
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        header.addView(back, new LinearLayout.LayoutParams(Ui.dp(this, 44), Ui.dp(this, 40)));

        TextView title = Ui.text(this, "充电助手", 22, Ui.TEXT, true);
        title.setPadding(Ui.dp(this, 12), 0, 0, 0);
        header.addView(title);

        statusView = Ui.text(this, "", 12, Ui.TEXT3, false);
        statusView.setGravity(Gravity.END);
        statusView.setSingleLine(true);
        header.addView(statusView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(header);

        LinearLayout.LayoutParams bodyLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        bodyLp.topMargin = Ui.dp(this, 10);

        if (landscape) {
            LinearLayout body = new LinearLayout(this);
            body.setOrientation(LinearLayout.HORIZONTAL);

            ScrollView leftSv = new ScrollView(this);
            LinearLayout leftContent = buildLeftColumn();
            leftContent.setPadding(0, 0, Ui.dp(this, 8), 0);
            leftSv.addView(leftContent, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            leftSv.setClipToPadding(false);
            body.addView(leftSv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.37f));

            LinearLayout right = new LinearLayout(this);
            right.setOrientation(LinearLayout.VERTICAL);
            right.addView(sectionTitle("电量 SOC（%）· 充电功率（kW）", false));
            chart1 = makeChart();
            right.addView(chart1, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

            right.addView(sectionTitle("电池温度（℃）· 电流（A）", true));
            chart2 = makeChart();
            right.addView(chart2, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

            body.addView(right, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.63f));
            root.addView(body, bodyLp);
        } else {
            ScrollView sv = new ScrollView(this);
            LinearLayout content = new LinearLayout(this);
            content.setOrientation(LinearLayout.VERTICAL);
            content.addView(buildLeftColumn());

            content.addView(sectionTitle("电量 SOC（%）· 充电功率（kW）", true));
            chart1 = makeChart();
            LinearLayout.LayoutParams c1 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 220));
            content.addView(chart1, c1);

            content.addView(sectionTitle("电池温度（℃）· 电流（A）", true));
            chart2 = makeChart();
            LinearLayout.LayoutParams c2 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 220));
            c2.bottomMargin = Ui.dp(this, 10);
            content.addView(chart2, c2);

            sv.addView(content, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            root.addView(sv, bodyLp);
        }
        return root;
    }

    private LineChartView makeChart() {
        LineChartView c = new LineChartView(this);
        c.setBackground(Ui.round(this, Ui.SURFACE, 20));
        c.setEmptyText("开始充电后自动绘制曲线");
        return c;
    }

    private LinearLayout buildLeftColumn() {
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

        // 操作按钮：开始/停止 + 历史记录
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 46));
        alp.topMargin = Ui.dp(this, 10);

        btnStart = Ui.button(this, "开始充电记录", true, 14);
        btnStart.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (data.charge.recording) {
                    data.charge.stopManual();
                    refreshHistoryCount();
                    Toast.makeText(ChargeActivity.this, "已停止充电记录并保存到历史", Toast.LENGTH_SHORT).show();
                } else {
                    data.refresh();
                    data.charge.startManual(data);
                    Toast.makeText(ChargeActivity.this, "开始充电记录", Toast.LENGTH_SHORT).show();
                }
                updateUi();
                updateCharts();
            }
        });
        actions.addView(btnStart, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.35f));

        btnHistory = Ui.button(this, "历史记录", false, 14);
        btnHistory.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(ChargeActivity.this, HistoryActivity.class));
            }
        });
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        hlp.leftMargin = Ui.dp(this, 10);
        actions.addView(btnHistory, hlp);
        left.addView(actions, alp);

        left.addView(sectionTitle("本次充电记录", true));
        LinearLayout statCard = makeCard();
        vDur = addRow(statCard, "已记录时长");
        vSocChg = addRow(statCard, "SOC 变化");
        vTempChg = addRow(statCard, "最高温度变化");
        vEnergy = addRow(statCard, "充入电量（估算）");
        vAvgP = addRow(statCard, "平均功率");
        vPts = addRow(statCard, "曲线采样点");
        left.addView(statCard, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView coolNote = Ui.text(this, "海鸥为直冷散热：状态码 0=关闭 · 1=温控工作中 · 2=待机/未触发。", 11, Ui.TEXT3, false);
        coolNote.setPadding(Ui.dp(this, 2), Ui.dp(this, 8), Ui.dp(this, 2), 0);
        coolNote.setLineSpacing(0, 1.2f);
        left.addView(coolNote);

        TextView hintView = Ui.text(this, "驻车且电流 ≥ 3 A 时自动开始记录，电流回落到 1 A 以下 15 秒自动停止；记录结束会自动保存到历史记录。", 11, Ui.TEXT3, false);
        hintView.setPadding(Ui.dp(this, 2), Ui.dp(this, 4), Ui.dp(this, 2), 0);
        hintView.setLineSpacing(0, 1.2f);
        left.addView(hintView);
        return left;
    }

    private TextView sectionTitle(String text, boolean topMargin) {
        TextView t = Ui.text(this, text, 13, Ui.PRIMARY, true);
        if (topMargin) t.setPadding(Ui.dp(this, 2), Ui.dp(this, 12), 0, Ui.dp(this, 5));
        else t.setPadding(Ui.dp(this, 2), 0, 0, Ui.dp(this, 5));
        return t;
    }

    private LinearLayout makeCard() {
        return Ui.card(this, 20, 14, 8);
    }

    private TextView addRow(LinearLayout card, String label) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, Ui.dp(this, 2), 0, Ui.dp(this, 2));

        TextView l = Ui.text(this, label, 13, Ui.TEXT2, false);
        l.setSingleLine(true);
        row.addView(l, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView v = Ui.text(this, "—", 14, Ui.TEXT, true);
        v.setGravity(Gravity.END);
        v.setSingleLine(true);
        row.addView(v, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.2f));

        card.addView(row);
        return v;
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshHistoryCount();
        handler.post(loop);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(loop);
    }

    private void refreshHistoryCount() {
        histCount = data.charge.listHistory().size();
    }

    private void updateUi() {
        statusView.setText(data.statusText);
        ChargeStore cs = data.charge;

        vGun.setText(data.txt[BmsData.I_GUN]);
        vBms.setText(data.txt[BmsData.I_BMS]);
        vType.setText(data.txt[BmsData.I_TYPE]);
        vSoc.setText(data.txt[BmsData.I_SOC]);
        vTemp.setText(fmt0(BmsData.I_TMAX) + " / " + fmt0(BmsData.I_TMIN) + " / " + fmt0(BmsData.I_TAVG) + " ℃");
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
                vCool.setTextColor(Ui.PRIMARY);
            } else if (s == 2) {
                vCool.setText("待机/未触发 (2)");
                vCool.setTextColor(Ui.TEXT);
            } else if (s == 0) {
                vCool.setText("关闭 (0)");
                vCool.setTextColor(Ui.TEXT);
            } else {
                vCool.setText("状态码 " + s);
                vCool.setTextColor(Ui.TEXT);
            }
        } else {
            vCool.setText("—");
            vCool.setTextColor(Ui.TEXT);
        }
        if (data.ok[BmsData.I_TCTL_ON]) {
            int on = (int) Math.round(data.val[BmsData.I_TCTL_ON]);
            vCoolOn.setText(on == 1 ? "在线 (1)" : (on == 0 ? "未就绪 (0)" : String.valueOf(on)));
        } else {
            vCoolOn.setText("—");
        }

        if (cs.recording) {
            btnStart.setText("■ 停止记录（记录中）");
            btnStart.setBackground(Ui.ripple(this, C_STOP_BG, 14));
            btnStart.setTextColor(android.graphics.Color.WHITE);
        } else {
            btnStart.setText("▶ 开始充电记录");
            btnStart.setBackground(Ui.ripple(this, Ui.PRIMARY, 14));
            btnStart.setTextColor(Ui.ON_PRIMARY);
        }
        btnHistory.setText(histCount > 0 ? "历史记录 " + histCount : "历史记录");

        if (prevRecording && !cs.recording) {
            refreshHistoryCount();
            btnHistory.setText(histCount > 0 ? "历史记录 " + histCount : "历史记录");
            if (!cs.lastStopReason.isEmpty()) {
                Toast.makeText(this, "充电记录已停止：" + cs.lastStopReason, Toast.LENGTH_SHORT).show();
            }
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

    private String fmt0(int idx) {
        return data.ok[idx] ? String.format(Locale.US, "%.0f", data.val[idx]) : "—";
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
        // SOC 纵轴固定 0–100
        chart1.setAxisRange(0, 0, 100);
        chart1.setData(ts,
                new LineChartView.Series("SOC %", C_SOC, 0, soc),
                new LineChartView.Series("功率 kW", C_PWR, 1, pwr));
        chart2.setData(ts,
                new LineChartView.Series("最高温 ℃", C_TMAX, 0, tmax),
                new LineChartView.Series("最低温 ℃", C_TMIN, 0, tmin),
                new LineChartView.Series("电流 A", C_CURR, 1, curr));
    }
}
