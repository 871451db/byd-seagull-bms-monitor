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

/**
 * 充电助手 v1.9：
 * - 顶部「充电功率」主卡片（大字号）+ 每分钟充入电量/续航两枚速率指标；
 * - 下方趋势图（SOC·功率 / 温度·电流），支持触摸查看任意时刻数值；
 * - 当前状态与本次统计；支持横竖屏自适应与历史充电记录。
 */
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
    private TextView vPwrBig, vHeroSub, vKwhRate, vKmRate;
    private TextView vGun, vBms, vType, vTemp, vCool, vCoolOn;
    private TextView vDur, vSocChg, vRangeChg, vTempChg, vEnergy, vAvgP, vPts;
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
        root.setPadding(pad, Ui.dp(this, 8), pad, Ui.dp(this, 8));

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
        bodyLp.topMargin = Ui.dp(this, 8);

        if (landscape) {
            LinearLayout body = new LinearLayout(this);
            body.setOrientation(LinearLayout.HORIZONTAL);

            ScrollView leftSv = new ScrollView(this);
            leftSv.setVerticalScrollBarEnabled(false);
            LinearLayout leftContent = buildLeftColumn();
            leftContent.setPadding(0, 0, Ui.dp(this, 10), 0);
            leftSv.addView(leftContent, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            leftSv.setClipToPadding(false);
            body.addView(leftSv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.37f));

            LinearLayout right = new LinearLayout(this);
            right.setOrientation(LinearLayout.VERTICAL);
            chart1 = makeChart();
            right.addView(chart1, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

            chart2 = makeChart();
            LinearLayout.LayoutParams c2lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
            c2lp.topMargin = Ui.dp(this, 10);
            right.addView(chart2, c2lp);

            body.addView(right, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.63f));
            root.addView(body, bodyLp);
        } else {
            ScrollView sv = new ScrollView(this);
            sv.setVerticalScrollBarEnabled(false);
            LinearLayout content = new LinearLayout(this);
            content.setOrientation(LinearLayout.VERTICAL);
            content.setPadding(0, 0, 0, Ui.dp(this, 12));

            content.addView(buildLeftColumn());

            content.addView(sectionTitle("趋势图（可触摸查看数值）", true));
            chart1 = makeChart();
            content.addView(chart1, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 240)));

            chart2 = makeChart();
            LinearLayout.LayoutParams c2 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 250));
            c2.topMargin = Ui.dp(this, 10);
            content.addView(chart2, c2);

            sv.addView(content, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            root.addView(sv, bodyLp);
        }
        return root;
    }

    private LineChartView makeChart() {
        LineChartView c = new LineChartView(this);
        c.setBackground(Ui.round(this, Ui.SURFACE, 20));
        c.setEmptyText("开始充电后自动绘制趋势图");
        return c;
    }

    private LinearLayout buildLeftColumn() {
        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);

        // 主卡片：充电功率（大字号）+ 每分钟充入电量 / 续航
        LinearLayout hero = Ui.card(this, 22, landscape ? 18 : 20, landscape ? 14 : 18);

        LinearLayout heroTop = new LinearLayout(this);
        heroTop.setOrientation(LinearLayout.HORIZONTAL);
        heroTop.setGravity(Gravity.CENTER_VERTICAL);
        TextView heroLabel = Ui.text(this, "充电功率", 14, Ui.PRIMARY, true);
        heroTop.addView(heroLabel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView heroTag = Ui.text(this, "实时", 11, Ui.TEXT3, false);
        heroTop.addView(heroTag);
        hero.addView(heroTop);

        LinearLayout pwrRow = new LinearLayout(this);
        pwrRow.setOrientation(LinearLayout.HORIZONTAL);
        pwrRow.setGravity(Gravity.BOTTOM);
        pwrRow.setPadding(0, Ui.dp(this, 2), 0, 0);

        vPwrBig = Ui.text(this, "—", landscape ? 56 : 60, Ui.TEXT, true);
        vPwrBig.setSingleLine(true);
        vPwrBig.setIncludeFontPadding(false);
        pwrRow.addView(vPwrBig);

        TextView unit = Ui.text(this, "kW", 20, Ui.PRIMARY, true);
        unit.setPadding(Ui.dp(this, 8), 0, 0, Ui.dp(this, 9));
        pwrRow.addView(unit);
        hero.addView(pwrRow);

        vHeroSub = Ui.text(this, "SOC — · — A · — V", 12, Ui.TEXT2, false);
        vHeroSub.setSingleLine(true);
        vHeroSub.setPadding(0, Ui.dp(this, 6), 0, 0);
        hero.addView(vHeroSub);

        View div = new View(this);
        div.setBackgroundColor(Ui.DIVIDER);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 1));
        dlp.topMargin = Ui.dp(this, 12);
        dlp.bottomMargin = Ui.dp(this, 10);
        hero.addView(div, dlp);

        LinearLayout tiles = new LinearLayout(this);
        tiles.setOrientation(LinearLayout.HORIZONTAL);

        LinearLayout t1 = makeRateTile("每分钟充入电量");
        vKwhRate = (TextView) t1.getChildAt(1);
        tiles.addView(t1, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout t2 = makeRateTile("每分钟充入续航");
        vKmRate = (TextView) t2.getChildAt(1);
        LinearLayout.LayoutParams t2lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        t2lp.leftMargin = Ui.dp(this, 12);
        tiles.addView(t2, t2lp);

        hero.addView(tiles);
        left.addView(hero, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 操作按钮：开始/停止 + 历史记录
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 44));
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

        // 本次统计
        left.addView(sectionTitle("本次充电记录", true));
        LinearLayout statCard = makeCard();
        vDur = addRow(statCard, "已记录时长");
        vSocChg = addRow(statCard, "SOC 变化");
        vRangeChg = addRow(statCard, "续航变化");
        vTempChg = addRow(statCard, "最高温度变化");
        vEnergy = addRow(statCard, "充入电量（估算）");
        vAvgP = addRow(statCard, "平均功率");
        vPts = addRow(statCard, "曲线采样点");
        left.addView(statCard, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 当前状态
        left.addView(sectionTitle("充电状态", true));
        LinearLayout statusCard = makeCard();
        vGun = addRow(statusCard, "充电枪状态");
        vBms = addRow(statusCard, "BMS 状态");
        vType = addRow(statusCard, "电池/充电类型");
        vTemp = addRow(statusCard, "电池温度 高/低/均");
        vCool = addRow(statusCard, "直冷状态（电池温控）");
        vCoolOn = addRow(statusCard, "温控在线信号");
        left.addView(statusCard, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView note = Ui.text(this,
                "海鸥为直冷散热：状态码 0=关闭 · 1=温控工作中 · 2=待机/未触发。"
                        + "驻车且电流 ≥ 3 A 时自动开始记录，电流回落到 1 A 以下 15 秒自动停止；"
                        + "历史记录自动屏蔽 SOC 增长不足 5% 的碎片充电。",
                11, Ui.TEXT3, false);
        note.setPadding(Ui.dp(this, 2), Ui.dp(this, 10), Ui.dp(this, 2), 0);
        note.setLineSpacing(0, 1.22f);
        left.addView(note);
        return left;
    }

    private LinearLayout makeRateTile(String label) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        TextView l = Ui.text(this, label, 11, Ui.TEXT3, false);
        l.setSingleLine(true);
        tile.addView(l);
        TextView v = Ui.text(this, "—", 21, Ui.TEXT, true);
        v.setSingleLine(true);
        v.setPadding(0, Ui.dp(this, 3), 0, 0);
        tile.addView(v);
        return tile;
    }

    private TextView sectionTitle(String text, boolean topMargin) {
        TextView t = Ui.text(this, text, 12, Ui.PRIMARY, true);
        if (topMargin) t.setPadding(Ui.dp(this, 2), Ui.dp(this, 12), 0, Ui.dp(this, 5));
        else t.setPadding(Ui.dp(this, 2), 0, 0, Ui.dp(this, 5));
        return t;
    }

    private LinearLayout makeCard() {
        return Ui.card(this, 20, landscape ? 16 : 18, landscape ? 10 : 12);
    }

    private TextView addRow(LinearLayout card, String label) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, Ui.dp(this, landscape ? 2 : 3), 0, Ui.dp(this, landscape ? 2 : 3));

        TextView l = Ui.text(this, label, landscape ? 13 : 14, Ui.TEXT2, false);
        l.setSingleLine(true);
        row.addView(l, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView v = Ui.text(this, "—", landscape ? 14 : 15, Ui.TEXT, true);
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

        // 主功率
        boolean hasPower = data.ok[BmsData.I_PACK_V] && data.ok[BmsData.I_CURR];
        double pwr = hasPower ? Math.abs(data.val[BmsData.I_PACK_V] * data.val[BmsData.I_CURR]) / 1000.0 : Double.NaN;
        vPwrBig.setText(hasPower ? String.format(Locale.US, "%.1f", pwr) : "—");
        if (hasPower) vPwrBig.setTextColor(cs.recording ? Ui.PRIMARY : Ui.TEXT);
        else vPwrBig.setTextColor(Ui.TEXT);

        String soc = data.ok[BmsData.I_SOC] ? String.format(Locale.US, "%.1f%%", data.val[BmsData.I_SOC]) : "—";
        String curr = data.ok[BmsData.I_CURR] ? String.format(Locale.US, "%.1f A", data.val[BmsData.I_CURR]) : "—";
        String volt = data.ok[BmsData.I_PACK_V] ? String.format(Locale.US, "%.0f V", data.val[BmsData.I_PACK_V]) : "—";
        vHeroSub.setText("SOC " + soc + " · 电流 " + curr + " · 总压 " + volt);

        // 每分钟充入电量 / 续航
        boolean haveRec = cs.recording || cs.hasData();
        if (haveRec && (cs.durationSec() >= 10 || !cs.recording)) {
            vKwhRate.setText(String.format(Locale.US, "%.2f kWh", Math.max(0, cs.kwhPerMin())));
            double kmMin = cs.kmPerMin();
            if (Double.isNaN(kmMin) || Math.abs(kmMin) > 100) vKmRate.setText("—");
            else vKmRate.setText(String.format(Locale.US, "%+.1f km", kmMin));
        } else {
            vKwhRate.setText("—");
            vKmRate.setText("—");
        }

        // 状态卡
        vGun.setText(data.txt[BmsData.I_GUN]);
        vBms.setText(data.txt[BmsData.I_BMS]);
        vType.setText(data.txt[BmsData.I_TYPE]);
        vTemp.setText(fmt0(BmsData.I_TMAX) + " / " + fmt0(BmsData.I_TMIN) + " / " + fmt0(BmsData.I_TAVG) + " ℃");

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

        // 本次统计
        int dur = cs.durationSec();
        vDur.setText(String.format(Locale.US, "%02d:%02d:%02d", dur / 3600, (dur % 3600) / 60, dur % 60));

        float socNow = !cs.recording && cs.hasData() && !Float.isNaN(cs.pts.get(cs.pts.size() - 1).soc)
                ? cs.pts.get(cs.pts.size() - 1).soc
                : (data.ok[BmsData.I_SOC] ? (float) data.val[BmsData.I_SOC] : Float.NaN);
        if (!Float.isNaN(cs.startSoc) && !Float.isNaN(socNow)) {
            vSocChg.setText(String.format(Locale.US, "%.1f%% → %.1f%%  (%+.1f)", cs.startSoc, socNow, socNow - cs.startSoc));
        } else {
            vSocChg.setText("—");
        }

        float rangeNow = data.ok[BmsData.I_RANGE] ? (float) data.val[BmsData.I_RANGE]
                : (!cs.pts.isEmpty() ? cs.pts.get(cs.pts.size() - 1).range : Float.NaN);
        if (!Float.isNaN(cs.startRange) && !Float.isNaN(rangeNow) && !cs.recording) {
            rangeNow = cs.pts.isEmpty() ? rangeNow : cs.pts.get(cs.pts.size() - 1).range;
        }
        if (!Float.isNaN(cs.startRange) && !Float.isNaN(rangeNow)) {
            vRangeChg.setText(String.format(Locale.US, "%.0f → %.0f km  (%+.0f)", cs.startRange, rangeNow, rangeNow - cs.startRange));
        } else {
            vRangeChg.setText("—");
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
            curr[i] = Math.abs(p.curr);
        }
        // SOC 纵轴固定 0–100
        chart1.setAxisRange(0, 0, 100);
        chart1.setData(ts,
                new LineChartView.Series("SOC", C_SOC, 0, soc, "%.1f%%"),
                new LineChartView.Series("功率", C_PWR, 1, pwr, "%.1f kW"));
        chart2.setData(ts,
                new LineChartView.Series("最高温", C_TMAX, 0, tmax, "%.0f℃"),
                new LineChartView.Series("最低温", C_TMIN, 0, tmin, "%.0f℃"),
                new LineChartView.Series("电流", C_CURR, 1, curr, "%.0f A"));
    }
}
