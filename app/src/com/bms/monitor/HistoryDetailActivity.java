package com.bms.monitor;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.res.Configuration;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.Locale;

/** 单条历史充电记录详情：摘要 + 两幅曲线（SOC 纵轴固定 0–100）。 */
public class HistoryDetailActivity extends Activity {

    private static final int C_SOC = Ui.PRIMARY;
    private static final int C_PWR = Color.rgb(245, 181, 107);
    private static final int C_TMAX = Color.rgb(242, 139, 130);
    private static final int C_TMIN = Color.rgb(138, 180, 248);
    private static final int C_CURR = Color.rgb(197, 138, 249);

    private boolean landscape = true;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        landscape = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        String path = getIntent() == null ? null : getIntent().getStringExtra("path");
        if (path == null) {
            java.util.ArrayList<ChargeStore.Session> list = BmsData.get(this).charge.listHistory();
            if (!list.isEmpty()) path = list.get(0).file.getAbsolutePath();
        }
        if (path == null) {
            finish();
            return;
        }
        ChargeStore.Session s = ChargeStore.parseSession(new File(path));
        if (s == null) {
            finish();
            return;
        }
        final File file = new File(path);
        ArrayList<ChargeStore.Pt> pts = ChargeStore.readPoints(file);
        setContentView(buildUi(s, pts, file));
    }

    private View buildUi(final ChargeStore.Session s, ArrayList<ChargeStore.Pt> pts, final File file) {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BG);
        root.setPadding(Ui.dp(this, landscape ? 16 : 18), Ui.dp(this, 10), Ui.dp(this, landscape ? 16 : 18), Ui.dp(this, 10));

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

        TextView title = Ui.text(this, "充电记录", 22, Ui.TEXT, true);
        title.setPadding(Ui.dp(this, 12), 0, 0, 0);
        header.addView(title);

        TextView tag = Ui.text(this, s.auto ? "自动记录" : "手动记录", 12, Ui.PRIMARY, true);
        tag.setGravity(Gravity.END);
        header.addView(tag, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView delete = Ui.button(this, "删除", false, 12);
        delete.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13);
        delete.setTextColor(Ui.ERROR);
        delete.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                confirmDelete(file);
            }
        });
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(Ui.dp(this, 64), Ui.dp(this, 34));
        dlp.leftMargin = Ui.dp(this, 10);
        header.addView(delete, dlp);
        root.addView(header);

        // 时间范围
        java.text.SimpleDateFormat df = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US);
        TextView time = Ui.text(this, df.format(new java.util.Date(s.startMs)) + "  –  "
                + new java.text.SimpleDateFormat("HH:mm", Locale.US).format(new java.util.Date(s.endMs)), 13, Ui.TEXT2, false);
        time.setPadding(Ui.dp(this, 4), Ui.dp(this, 8), 0, Ui.dp(this, 6));
        root.addView(time);

        // 摘要卡片
        String[][] metrics = new String[][]{
                {"时长", HistoryActivity.fmtDur(s.durationSec())},
                {"SOC 变化", Float.isNaN(s.startSoc) || Float.isNaN(s.endSoc) ? "—"
                        : String.format(Locale.US, "%.1f%% → %.1f%%", s.startSoc, s.endSoc)},
                {"充入电量", String.format(Locale.US, "%.2f kWh", s.energyKwh)},
                {"每分钟充入电量", String.format(Locale.US, "%.2f kWh", s.kwhPerMin())},
                {"每分钟充入续航", String.format(Locale.US, "%.1f km", s.kmPerMin())},
                {"续航增加", Float.isNaN(s.rangeDelta()) ? "—" : String.format(Locale.US, "+%.0f km", s.rangeDelta())},
                {"平均功率", String.format(Locale.US, "%.2f kW", s.avgPowerKw())},
                {"峰值功率", String.format(Locale.US, "%.2f kW", s.maxPwr)},
                {"最高温度", Float.isNaN(s.startTmax) || Float.isNaN(s.endTmax) ? "—"
                        : String.format(Locale.US, "%.0f → %.0f ℃", s.startTmax, s.endTmax)},
        };
        LinearLayout sumCard = Ui.card(this, 20, 14, 12);
        int gcols = landscape ? 3 : 2;
        int rowCount = (metrics.length + gcols - 1) / gcols;
        for (int r = 0; r < rowCount; r++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            if (r > 0) row.setPadding(0, Ui.dp(this, 10), 0, 0);
            for (int c = 0; c < gcols; c++) {
                int idx = r * gcols + c;
                if (idx >= metrics.length) {
                    row.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
                    continue;
                }
                String[] m = metrics[idx];
                row.addView(metricCell(m[1], m[0]), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            }
            sumCard.addView(row);
        }
        root.addView(sumCard);

        if (pts.isEmpty()) {
            TextView empty = Ui.text(this, "这条记录没有采样点", 15, Ui.TEXT3, false);
            empty.setGravity(Gravity.CENTER);
            root.addView(empty, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
            return root;
        }

        int n = pts.size();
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

        if (landscape) {
            LinearLayout cols = new LinearLayout(this);
            cols.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
            clp.topMargin = Ui.dp(this, 12);

            LinearLayout c1 = new LinearLayout(this);
            c1.setOrientation(LinearLayout.VERTICAL);
            LineChartView chart1 = makeChart();
            chart1.setAxisRange(0, 0, 100);
            chart1.setData(ts,
                    new LineChartView.Series("SOC", C_SOC, 0, soc, "%.1f%%", 31),
                    new LineChartView.Series("功率", C_PWR, 1, pwr, "%.1f kW", 9),
                    new LineChartView.Series("最高温", C_TMAX, 0, tmax, "%.0f℃", 25),
                    new LineChartView.Series("最低温", C_TMIN, 0, tmin, "%.0f℃", 25));
            c1.addView(chart1, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
            cols.addView(c1, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.15f));

            LinearLayout c2 = new LinearLayout(this);
            c2.setOrientation(LinearLayout.VERTICAL);
            c2.setPadding(Ui.dp(this, 12), 0, 0, 0);
            LineChartView chart2 = makeChart();
            chart2.setData(ts,
                    new LineChartView.Series("电流", C_CURR, 0, curr, "%.0f A", 9));
            c2.addView(chart2, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
            cols.addView(c2, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.85f));

            root.addView(cols, clp);
        } else {
            ScrollView sv = new ScrollView(this);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
            slp.topMargin = Ui.dp(this, 4);
            LinearLayout content = new LinearLayout(this);
            content.setOrientation(LinearLayout.VERTICAL);

            content.addView(sectionTitle("电量 SOC（%）· 充电功率（kW）· 电池温度（℃）· 可触摸查看", true));
            LineChartView chart1 = makeChart();
            chart1.setAxisRange(0, 0, 100);
            chart1.setData(ts,
                    new LineChartView.Series("SOC", C_SOC, 0, soc, "%.1f%%", 31),
                    new LineChartView.Series("功率", C_PWR, 1, pwr, "%.1f kW", 9),
                    new LineChartView.Series("最高温", C_TMAX, 0, tmax, "%.0f℃", 25),
                    new LineChartView.Series("最低温", C_TMIN, 0, tmin, "%.0f℃", 25));
            content.addView(chart1, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 280)));

            content.addView(sectionTitle("充电电流（A）", true));
            LineChartView chart2 = makeChart();
            chart2.setData(ts,
                    new LineChartView.Series("电流", C_CURR, 0, curr, "%.0f A", 9));
            content.addView(chart2, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 170)));

            sv.addView(content, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            root.addView(sv, slp);
        }
        return root;
    }

    private void confirmDelete(final File file) {
        new AlertDialog.Builder(this)
                .setTitle("删除这条充电记录？")
                .setMessage("删除后无法恢复。")
                .setNegativeButton("取消", null)
                .setPositiveButton("删除", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        BmsData.get(HistoryDetailActivity.this).charge.deleteHistory(file);
                        Toast.makeText(HistoryDetailActivity.this, "已删除该充电记录", Toast.LENGTH_SHORT).show();
                        finish();
                    }
                }).show();
    }

    private View metricCell(String value, String label) {
        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        TextView l = Ui.text(this, label, 11, Ui.TEXT3, false);
        cell.addView(l);
        TextView v = Ui.text(this, value, landscape ? 16 : 15, Ui.TEXT, true);
        v.setSingleLine(true);
        v.setPadding(0, Ui.dp(this, 2), 0, 0);
        cell.addView(v);
        return cell;
    }

    private TextView sectionTitle(String text, boolean topMargin) {
        TextView t = Ui.text(this, text, 13, Ui.PRIMARY, true);
        if (topMargin) t.setPadding(Ui.dp(this, 2), Ui.dp(this, 14), 0, Ui.dp(this, 6));
        else t.setPadding(Ui.dp(this, 2), 0, 0, Ui.dp(this, 6));
        return t;
    }

    private LineChartView makeChart() {
        LineChartView c = new LineChartView(this);
        c.setBackground(Ui.round(this, Ui.SURFACE, 20));
        c.setEmptyText("无曲线数据");
        return c;
    }
}
