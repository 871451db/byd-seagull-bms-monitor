package com.bms.monitor;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.os.Bundle;
import android.os.Handler;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;

/** 更多信息页：设置菜单（开机自启打开充电助手）+ 三电明细，横竖屏自适应。 */
public class MoreActivity extends Activity {

    private static final class Row {
        int fieldIdx = -1;
        int derivedIdx = -1;
        TextView value;
    }

    private BmsData data;
    private final Handler handler = new Handler();
    private final ArrayList<Row> rows = new ArrayList<Row>();
    private TextView statusView;
    private boolean landscape = true;

    private final Runnable loop = new Runnable() {
        @Override
        public void run() {
            data.refresh();
            update();
            handler.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        data = BmsData.get(this);
        landscape = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        setContentView(buildUi());
    }

    private View buildUi() {
        int pad = Ui.dp(this, landscape ? 16 : 18);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BG);
        root.setPadding(pad, Ui.dp(this, 10), pad, Ui.dp(this, 10));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView back = Ui.button(this, "‹ 返回", false, 12);
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        header.addView(back, new LinearLayout.LayoutParams(Ui.dp(this, 88), Ui.dp(this, 40)));

        TextView title = Ui.text(this, "更多信息", 22, Ui.TEXT, true);
        title.setPadding(Ui.dp(this, 14), 0, 0, 0);
        header.addView(title);

        statusView = Ui.text(this, "", 12, Ui.TEXT3, false);
        statusView.setGravity(Gravity.END);
        statusView.setSingleLine(true);
        header.addView(statusView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        root.addView(header);

        ScrollView sv = new ScrollView(this);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        slp.topMargin = Ui.dp(this, 10);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(0, 0, 0, Ui.dp(this, 12));

        content.addView(buildSettings());

        TextView sec = Ui.text(this, "三电明细", 13, Ui.PRIMARY, true);
        sec.setPadding(Ui.dp(this, 4), Ui.dp(this, 18), 0, Ui.dp(this, 6));
        content.addView(sec);

        int[] fieldOrder = new int[]{
                BmsData.I_SOC, BmsData.I_RANGE, BmsData.I_SOH,
                BmsData.I_VMAX, BmsData.I_VMIN,
                BmsData.I_CELLS, BmsData.I_PROBES,
                BmsData.I_ISO, BmsData.I_ISO2, BmsData.I_CAP,
                BmsData.I_FMOT_T, BmsData.I_FINV_T, BmsData.I_FMOT_I,
                BmsData.I_RMOT_T, BmsData.I_RINV_T,
                BmsData.I_V12, BmsData.I_MILE,
                BmsData.I_GEAR, BmsData.I_GUN, BmsData.I_BMS, BmsData.I_TYPE,
        };
        int[] derivedOrder = new int[]{BmsData.D_DIFF, BmsData.D_AVGV};

        content.addView(buildSection(fieldOrder, derivedOrder));

        TextView acNote = Ui.text(this, "空调状态需系统签名权限（electric_airconditioning 服务仅系统应用可访问），第三方应用无法读取，故本页不显示该项。", 12, Ui.TEXT3, false);
        acNote.setPadding(Ui.dp(this, 4), Ui.dp(this, 14), Ui.dp(this, 4), 0);
        acNote.setLineSpacing(0, 1.25f);
        content.addView(acNote);

        sv.addView(content, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sv, slp);
        return root;
    }

    /** 设置卡片：开机自动启动充电助手。 */
    private View buildSettings() {
        LinearLayout box = Ui.card(this, 20, 18, 16);

        TextView st = Ui.text(this, "设置", 13, Ui.PRIMARY, true);
        box.addView(st);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, Ui.dp(this, 8), 0, 0);

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView lb = Ui.text(this, "开机自动打开充电助手", 17, Ui.TEXT, true);
        texts.addView(lb);
        TextView lb2 = Ui.text(this, "车机启动完成后自动进入充电助手，监测充电状态", 12, Ui.TEXT3, false);
        lb2.setPadding(0, Ui.dp(this, 2), 0, 0);
        texts.addView(lb2);
        row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final Switch sw = new Switch(this);
        sw.setChecked(AppSettings.bootAutoStart(this));
        sw.setThumbTintList(ColorStateList.valueOf(Ui.PRIMARY));
        int[][] states = new int[][]{
                new int[]{android.R.attr.state_checked},
                new int[]{}
        };
        sw.setTrackTintList(new ColorStateList(states, new int[]{
                android.graphics.Color.argb(0x66, 0x7E, 0xD8, 0xCC),
                Ui.SURFACE_2
        }));
        sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                AppSettings.setBootAutoStart(MoreActivity.this, isChecked);
                Toast.makeText(MoreActivity.this,
                        isChecked ? "已开启：开机后自动打开充电助手" : "已关闭开机自动启动",
                        Toast.LENGTH_SHORT).show();
            }
        });
        row.addView(sw, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        box.addView(row);

        TextView note = Ui.text(this, "提示：若车机开启了「极速模式」，请同时在极速模式白名单中勾选本应用，否则系统可能拦截开机自启。", 12, Ui.TEXT3, false);
        note.setPadding(0, Ui.dp(this, 6), 0, 0);
        note.setLineSpacing(0, 1.25f);
        box.addView(note);

        return box;
    }

    private View buildSection(int[] fieldOrder, int[] derivedOrder) {
        LinearLayout card = Ui.card(this, 20, 16, 8);
        if (!landscape) {
            for (int fi : fieldOrder) card.addView(makeRow(BmsData.FIELDS[fi].label, fi, -1));
            for (int di : derivedOrder) card.addView(makeRow(BmsData.DERIVED[di], -1, di));
            return card;
        }
        LinearLayout cols = new LinearLayout(this);
        cols.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setPadding(Ui.dp(this, 24), 0, 0, 0);
        cols.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        cols.addView(right, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        int total = fieldOrder.length + derivedOrder.length;
        int half = (total + 1) / 2;
        int idx = 0;
        for (int fi : fieldOrder) {
            View r = makeRow(BmsData.FIELDS[fi].label, fi, -1);
            if (idx < half) left.addView(r); else right.addView(r);
            idx++;
        }
        for (int di : derivedOrder) {
            View r = makeRow(BmsData.DERIVED[di], -1, di);
            if (idx < half) left.addView(r); else right.addView(r);
            idx++;
        }
        card.addView(cols);
        return card;
    }

    private View makeRow(String label, int fieldIdx, int derivedIdx) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, Ui.dp(this, 5), 0, Ui.dp(this, 5));

        TextView l = Ui.text(this, label, landscape ? 15 : 16, Ui.TEXT2, false);
        l.setSingleLine(true);
        row.addView(l, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.15f));

        TextView v = Ui.text(this, "—", landscape ? 15 : 16, Ui.TEXT, true);
        v.setGravity(Gravity.END);
        v.setSingleLine(true);
        row.addView(v, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.1f));

        Row r = new Row();
        r.fieldIdx = fieldIdx;
        r.derivedIdx = derivedIdx;
        r.value = v;
        rows.add(r);
        return row;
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

    private void update() {
        statusView.setText(data.statusText);
        for (Row r : rows) {
            if (r.fieldIdx >= 0) r.value.setText(data.txt[r.fieldIdx]);
            else if (r.derivedIdx >= 0) r.value.setText(data.derivedTxt[r.derivedIdx]);
        }
    }
}
