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

import java.util.ArrayList;

/** 更多信息页：三电明细 + 空调面板状态。 */
public class MoreActivity extends Activity {

    private static final int C_BG = Color.rgb(14, 17, 22);
    private static final int C_CARD = Color.rgb(26, 34, 48);
    private static final int C_BORDER = Color.rgb(43, 54, 72);
    private static final int C_ACCENT = Color.rgb(51, 214, 200);
    private static final int C_LABEL = Color.rgb(154, 164, 178);
    private static final int C_WHITE = Color.rgb(240, 244, 250);

    private static final class Row {
        int fieldIdx = -1;
        int derivedIdx = -1;
        int acIdx = -1;
        TextView value;
    }

    private BmsData data;
    private final Handler handler = new Handler();
    private final ArrayList<Row> rows = new ArrayList<Row>();
    private TextView statusView;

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
        setContentView(buildUi());
    }

    private View buildUi() {
        int pad = dp(14);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(C_BG);
        root.setPadding(pad, dp(10), pad, dp(10));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        Button back = new Button(this);
        back.setText("‹ 返回");
        back.setAllCaps(false);
        back.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        back.setTypeface(Typeface.DEFAULT_BOLD);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(C_CARD);
        bg.setCornerRadius(dp(10));
        bg.setStroke(dp(1), C_BORDER);
        back.setBackground(bg);
        back.setTextColor(C_ACCENT);
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        header.addView(back, new LinearLayout.LayoutParams(dp(96), dp(42)));

        TextView title = new TextView(this);
        title.setText("  更多信息");
        title.setTextColor(C_ACCENT);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        header.addView(title);

        statusView = new TextView(this);
        statusView.setTextColor(C_LABEL);
        statusView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        statusView.setGravity(Gravity.END);
        header.addView(statusView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        root.addView(header);

        ScrollView sv = new ScrollView(this);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        slp.topMargin = dp(8);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);

        // 主界面已展示的字段不在此重复：电池温度(8/9/10)、电流(4/5)、电压(3/6/7)、电耗(23)、时速(25)、电机转速(29/30)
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

        TextView acHeader = new TextView(this);
        acHeader.setText("空调状态（车机面板）");
        acHeader.setTextColor(C_ACCENT);
        acHeader.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        acHeader.setTypeface(Typeface.DEFAULT_BOLD);
        acHeader.setPadding(0, dp(12), 0, dp(4));
        content.addView(acHeader);

        content.addView(buildAcSection());

        sv.addView(content, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sv, slp);
        return root;
    }

    private View buildSection(int[] fieldOrder, int[] derivedOrder) {
        LinearLayout cols = new LinearLayout(this);
        cols.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        cols.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        cols.addView(right, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        int total = fieldOrder.length + derivedOrder.length;
        int half = (total + 1) / 2;
        int idx = 0;
        for (int fi : fieldOrder) {
            View r = makeRow(BmsData.FIELDS[fi].label, fi, -1, -1);
            if (idx < half) left.addView(r);
            else {
                r.setPadding(dp(20), 0, 0, 0);
                right.addView(r);
            }
            idx++;
        }
        for (int di : derivedOrder) {
            View r = makeRow(BmsData.DERIVED[di], -1, di, -1);
            if (idx < half) left.addView(r);
            else {
                r.setPadding(dp(20), 0, 0, 0);
                right.addView(r);
            }
            idx++;
        }
        return cols;
    }

    private View buildAcSection() {
        LinearLayout cols = new LinearLayout(this);
        cols.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        cols.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        cols.addView(right, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        int n = BmsData.AC_KEYS.length;
        int half = (n + 1) / 2;
        for (int i = 0; i < n; i++) {
            View r = makeRow(BmsData.AC_KEYS[i], -1, -1, i);
            if (i < half) left.addView(r);
            else {
                r.setPadding(dp(20), 0, 0, 0);
                right.addView(r);
            }
        }
        return cols;
    }

    private View makeRow(String label, int fieldIdx, int derivedIdx, int acIdx) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(2), 0, dp(2));

        TextView l = new TextView(this);
        l.setText(label);
        l.setTextColor(C_LABEL);
        l.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19);
        l.setSingleLine(true);
        row.addView(l, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.15f));

        TextView v = new TextView(this);
        v.setText("—");
        v.setTextColor(C_WHITE);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19);
        v.setTypeface(Typeface.DEFAULT_BOLD);
        v.setGravity(Gravity.END);
        v.setSingleLine(true);
        row.addView(v, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.25f));

        Row r = new Row();
        r.fieldIdx = fieldIdx;
        r.derivedIdx = derivedIdx;
        r.acIdx = acIdx;
        r.value = v;
        rows.add(r);
        return row;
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

    private void update() {
        statusView.setText(data.statusText);
        for (Row r : rows) {
            if (r.fieldIdx >= 0) r.value.setText(data.txt[r.fieldIdx]);
            else if (r.derivedIdx >= 0) r.value.setText(data.derivedTxt[r.derivedIdx]);
            else r.value.setText(data.acTxt[r.acIdx]);
        }
    }
}
