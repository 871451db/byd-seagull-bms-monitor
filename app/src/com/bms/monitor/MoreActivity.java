package com.bms.monitor;

import android.app.Activity;
import android.content.res.ColorStateList;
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
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;

/** 更多信息页：设置菜单 + 三电明细。 */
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

        content.addView(buildSettings());

        content.addView(buildSection(fieldOrder, derivedOrder));

        TextView acNote = new TextView(this);
        acNote.setText("空调状态需系统签名权限（electric_airconditioning 服务仅系统应用可访问），第三方应用无法读取，故本页不显示该项。");
        acNote.setTextColor(C_LABEL);
        acNote.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        acNote.setPadding(0, dp(12), 0, 0);
        content.addView(acNote);

        sv.addView(content, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sv, slp);
        return root;
    }

    /** 设置菜单：开机自动启动开关。 */
    private View buildSettings() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(C_CARD);
        bg.setCornerRadius(dp(12));
        bg.setStroke(dp(1), C_BORDER);
        box.setBackground(bg);
        box.setPadding(dp(16), dp(10), dp(16), dp(10));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.bottomMargin = dp(10);
        box.setLayoutParams(blp);

        TextView st = new TextView(this);
        st.setText("设置");
        st.setTextColor(C_ACCENT);
        st.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        st.setTypeface(Typeface.DEFAULT_BOLD);
        box.addView(st);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(4), 0, 0);

        TextView lb = new TextView(this);
        lb.setText("开机自动启动");
        lb.setTextColor(C_WHITE);
        lb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19);
        row.addView(lb, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final Switch sw = new Switch(this);
        sw.setChecked(AppSettings.bootAutoStart(this));
        sw.setThumbTintList(ColorStateList.valueOf(C_ACCENT));
        sw.setTrackTintList(ColorStateList.valueOf(C_BORDER));
        sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                AppSettings.setBootAutoStart(MoreActivity.this, isChecked);
                Toast.makeText(MoreActivity.this,
                        isChecked ? "已开启：车机开机后自动打开三电监视器" : "已关闭开机自动启动",
                        Toast.LENGTH_SHORT).show();
            }
        });
        row.addView(sw, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        box.addView(row);

        TextView note = new TextView(this);
        note.setText("开启后，车机每次启动完成会自动打开首页。若车机开启了「极速模式」，请同时在本应用加入其白名单，否则系统可能拦截自启。");
        note.setTextColor(C_LABEL);
        note.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        note.setPadding(0, dp(2), 0, 0);
        box.addView(note);

        return box;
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
        }
    }
}
