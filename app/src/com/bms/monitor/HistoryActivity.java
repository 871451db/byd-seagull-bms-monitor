package com.bms.monitor;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

/** 历史充电记录列表：点按查看曲线详情，点按删除按钮或长按删除。 */
public class HistoryActivity extends Activity {

    private BmsData data;
    private LinearLayout listBox;
    private TextView countView;
    private TextView emptyView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        data = BmsData.get(this);
        setContentView(buildUi());
        renderList();
    }

    @Override
    protected void onResume() {
        super.onResume();
        renderList();
    }

    private View buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BG);
        root.setPadding(Ui.dp(this, 18), Ui.dp(this, 10), Ui.dp(this, 18), Ui.dp(this, 10));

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

        TextView title = Ui.text(this, "充电历史", 22, Ui.TEXT, true);
        title.setPadding(Ui.dp(this, 12), 0, 0, 0);
        header.addView(title);

        countView = Ui.text(this, "", 12, Ui.TEXT3, false);
        countView.setGravity(Gravity.END);
        header.addView(countView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(header);

        TextView filterNote = Ui.text(this, "点按查看详情 · 点按「删除」或长按可删除记录 · 自动屏蔽 SOC 增长不足 5% 的碎片记录", 11, Ui.TEXT3, false);
        filterNote.setPadding(Ui.dp(this, 2), Ui.dp(this, 3), 0, 0);
        root.addView(filterNote);

        ScrollView sv = new ScrollView(this);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        slp.topMargin = Ui.dp(this, 10);

        listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        listBox.setPadding(0, 0, 0, Ui.dp(this, 12));

        emptyView = Ui.text(this, "暂无充电历史记录\n完成一次充电后会自动保存到这里", 15, Ui.TEXT3, false);
        emptyView.setGravity(Gravity.CENTER);
        emptyView.setLineSpacing(0, 1.4f);
        emptyView.setPadding(0, Ui.dp(this, 90), 0, 0);

        sv.addView(listBox, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sv, slp);
        return root;
    }

    private void renderList() {
        ArrayList<ChargeStore.Session> list = data.charge.listHistory();
        listBox.removeAllViews();
        countView.setText(list.isEmpty() ? "" : "共 " + list.size() + " 条");
        if (list.isEmpty()) {
            listBox.addView(emptyView);
            return;
        }
        for (int i = 0; i < list.size(); i++) {
            final ChargeStore.Session s = list.get(i);
            View card = buildCard(s);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = Ui.dp(this, 10);
            listBox.addView(card, lp);
        }
    }

    private View buildCard(final ChargeStore.Session s) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.ripple(this, Ui.SURFACE, 20));
        card.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 14));
        card.setClickable(true);

        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        row1.setGravity(Gravity.CENTER_VERTICAL);

        SimpleDateFormat df = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US);
        String range = df.format(new Date(s.startMs)) + "  –  " + new SimpleDateFormat("HH:mm", Locale.US).format(new Date(s.endMs));
        TextView tvTime = Ui.text(this, range, 16, Ui.TEXT, true);
        tvTime.setSingleLine(true);
        row1.addView(tvTime, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView tag = Ui.text(this, s.auto ? "自动记录" : "手动记录", 12, Ui.PRIMARY, true);
        row1.addView(tag);

        TextView del = Ui.button(this, "删除", false, 10);
        del.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12);
        del.setTextColor(Ui.ERROR);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(Ui.dp(this, 56), Ui.dp(this, 30));
        dlp.leftMargin = Ui.dp(this, 10);
        del.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                confirmDelete(s);
            }
        });
        row1.addView(del, dlp);
        card.addView(row1);

        StringBuilder l2 = new StringBuilder();
        l2.append("时长 ").append(fmtDur(s.durationSec()));
        if (!Float.isNaN(s.startSoc) && !Float.isNaN(s.endSoc)) {
            l2.append(" · SOC ").append(String.format(Locale.US, "%.1f%% → %.1f%%", s.startSoc, s.endSoc));
            double diff = s.endSoc - s.startSoc;
            l2.append(String.format(Locale.US, " (%+.1f)", diff));
        }
        l2.append(" · 充入 ").append(String.format(Locale.US, "%.2f kWh", s.energyKwh));
        TextView tv2 = Ui.text(this, l2.toString(), 13, Ui.TEXT2, false);
        tv2.setPadding(0, Ui.dp(this, 6), 0, 0);
        card.addView(tv2);

        StringBuilder l3 = new StringBuilder();
        l3.append(String.format(Locale.US, "速率 +%.2f kWh/分 · +%.1f km/分", s.kwhPerMin(), s.kmPerMin()));
        l3.append(String.format(Locale.US, " · 峰值 %.1f / 平均 %.1f kW", s.maxPwr, s.avgPowerKw()));
        TextView tv3 = Ui.text(this, l3.toString(), 12, Ui.TEXT2, false);
        tv3.setPadding(0, Ui.dp(this, 3), 0, 0);
        card.addView(tv3);

        StringBuilder l4 = new StringBuilder();
        if (!Float.isNaN(s.startTmax) && !Float.isNaN(s.endTmax)) {
            l4.append(String.format(Locale.US, "最高温 %.0f → %.0f ℃", s.startTmax, s.endTmax));
        }
        if (l4.length() > 0) l4.append(" · ");
        l4.append(s.points).append(" 个采样点");
        TextView tv4 = Ui.text(this, l4.toString(), 12, Ui.TEXT3, false);
        tv4.setPadding(0, Ui.dp(this, 3), 0, 0);
        card.addView(tv4);

        if (s.reason != null && !s.reason.isEmpty()) {
            TextView tv5 = Ui.text(this, "结束原因：" + s.reason, 12, Ui.TEXT3, false);
            tv5.setPadding(0, Ui.dp(this, 3), 0, 0);
            card.addView(tv5);
        }

        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent i = new Intent(HistoryActivity.this, HistoryDetailActivity.class);
                i.putExtra("path", s.file.getAbsolutePath());
                startActivity(i);
            }
        });
        card.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                confirmDelete(s);
                return true;
            }
        });
        return card;
    }

    private void confirmDelete(final ChargeStore.Session s) {
        new AlertDialog.Builder(HistoryActivity.this)
                .setTitle("删除这条充电记录？")
                .setMessage("删除后无法恢复。")
                .setNegativeButton("取消", null)
                .setPositiveButton("删除", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        data.charge.deleteHistory(s.file);
                        renderList();
                        Toast.makeText(HistoryActivity.this, "已删除该充电记录", Toast.LENGTH_SHORT).show();
                    }
                }).show();
    }

    static String fmtDur(int sec) {
        if (sec < 60) return sec + " 秒";
        int h = sec / 3600, m = (sec % 3600) / 60;
        if (h > 0) return h + " 小时 " + m + " 分";
        return m + " 分钟";
    }
}
