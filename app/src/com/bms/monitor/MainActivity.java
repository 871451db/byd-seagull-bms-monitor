package com.bms.monitor;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

public class MainActivity extends Activity {

    private static final int C_BG = Color.rgb(14, 17, 22);
    private static final int C_CARD = Color.rgb(26, 34, 48);
    private static final int C_BORDER = Color.rgb(43, 54, 72);
    private static final int C_ACCENT = Color.rgb(51, 214, 200);
    private static final int C_LABEL = Color.rgb(154, 164, 178);
    private static final int C_WHITE = Color.rgb(240, 244, 250);

    private static final int M_TEMP = 0, M_CURR = 1, M_VOLT = 2, M_KWH = 3, M_SPEED = 4;
    private static final String[] M_LABEL = new String[]{"电池温度", "电流", "电压", "电耗", "时速"};
    private static final String[] M_UNIT = new String[]{"℃", "A", "V", "kWh/100km", "km/h"};
    private static final String PREF = "bms_layout", KEY_ORDER = "card_order";

    private static final class Card {
        View root;
        TextView label, value, unit, sub;
    }

    private BmsData data;
    private final Handler handler = new Handler();
    private TextView statusView;
    private final Card[] cards = new Card[5];
    private final View[] slotViews = new View[5];
    private final int[] order = new int[]{0, 1, 2, 3, 4};
    private final int[] loc = new int[2];
    private int dragSlot = -1;
    private boolean hintShown = false;

    private final Runnable loop = new Runnable() {
        @Override
        public void run() {
            tick();
            handler.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        data = BmsData.get(this);
        loadOrder();
        setContentView(buildUi());
    }

    private View buildUi() {
        int pad = dp(14);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(C_BG);
        root.setPadding(pad, dp(8), pad, dp(10));

        // 仅保留右上角更新时间，不显示标题与只读标识
        statusView = new TextView(this);
        statusView.setTextColor(C_LABEL);
        statusView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        statusView.setGravity(Gravity.END);
        root.addView(statusView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 卡片网格：上排 3 张，下排 2 张
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        glp.topMargin = dp(4);

        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < 3; i++) row1.addView(makeSlot(i), slotLp(i));
        grid.addView(row1, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams r2 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        r2.topMargin = dp(8);
        for (int i = 3; i < 5; i++) row2.addView(makeSlot(i), slotLp(i));
        grid.addView(row2, r2);

        root.addView(grid, glp);

        // 底部按钮：更多信息 / 充电助手
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setPadding(0, dp(8), 0, 0);

        Button more = makeBtn("更多信息  ›", false);
        more.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, MoreActivity.class));
            }
        });
        bar.addView(more, btnLp(0));

        Button charge = makeBtn("充电助手  ⚡", true);
        charge.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, ChargeActivity.class));
            }
        });
        bar.addView(charge, btnLp(8));

        root.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return root;
    }

    private LinearLayout.LayoutParams slotLp(int slot) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        lp.leftMargin = (slot % 3 == 0) ? 0 : dp(8);
        return lp;
    }

    private LinearLayout.LayoutParams btnLp(int leftMargin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(46), 1f);
        lp.leftMargin = dp(leftMargin);
        return lp;
    }

    private View makeSlot(final int slot) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBackground(roundRect(C_CARD, C_BORDER, 14, 1));
        card.setPadding(dp(16), dp(8), dp(16), dp(8));

        TextView l = new TextView(this);
        l.setText(M_LABEL[slot]);
        l.setTextColor(C_LABEL);
        l.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        card.addView(l);

        LinearLayout vrow = new LinearLayout(this);
        vrow.setOrientation(LinearLayout.HORIZONTAL);
        vrow.setGravity(Gravity.BOTTOM);
        vrow.setPadding(0, dp(2), 0, 0);

        TextView v = new TextView(this);
        v.setText("—");
        v.setTextColor(C_WHITE);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, 42);
        v.setTypeface(Typeface.DEFAULT_BOLD);
        v.setSingleLine(true);
        vrow.addView(v);

        TextView u = new TextView(this);
        u.setText(M_UNIT[slot]);
        u.setTextColor(C_ACCENT);
        u.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        u.setPadding(dp(6), 0, 0, dp(6));
        vrow.addView(u);

        card.addView(vrow);

        TextView s = new TextView(this);
        s.setText(" ");
        s.setTextColor(C_LABEL);
        s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        s.setSingleLine(true);
        s.setPadding(0, dp(2), 0, 0);
        card.addView(s);

        Card c = new Card();
        c.root = card;
        c.label = l;
        c.value = v;
        c.unit = u;
        c.sub = s;
        cards[slot] = c;
        slotViews[slot] = card;

        // 长按进入拖拽，移动到其他卡片上松手即交换位置并保存
        card.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View view) {
                startDrag(slot);
                return true;
            }
        });
        card.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View view, MotionEvent e) {
                int a = e.getActionMasked();
                if (dragSlot >= 0) {
                    if (a == MotionEvent.ACTION_MOVE) {
                        handleDrag(e.getRawX(), e.getRawY());
                        return true;
                    }
                    if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
                        endDrag();
                        return true;
                    }
                }
                return false;
            }
        });
        return card;
    }

    private void startDrag(int slot) {
        dragSlot = slot;
        applyHighlight();
        if (!hintShown) {
            hintShown = true;
            Toast.makeText(this, "拖到目标卡片上松手即可交换位置", Toast.LENGTH_SHORT).show();
        }
    }

    private void handleDrag(float rx, float ry) {
        for (int i = 0; i < slotViews.length; i++) {
            View v = slotViews[i];
            v.getLocationOnScreen(loc);
            if (rx >= loc[0] && rx <= loc[0] + v.getWidth() && ry >= loc[1] && ry <= loc[1] + v.getHeight()) {
                if (i != dragSlot) {
                    int tmp = order[dragSlot];
                    order[dragSlot] = order[i];
                    order[i] = tmp;
                    dragSlot = i;
                    applyHighlight();
                    update();
                }
                return;
            }
        }
    }

    private void endDrag() {
        if (dragSlot < 0) return;
        saveOrder();
        dragSlot = -1;
        applyHighlight();
        update();
    }

    private void applyHighlight() {
        for (int i = 0; i < cards.length; i++) {
            if (i == dragSlot) cards[i].root.setBackground(roundRect(C_CARD, C_ACCENT, 14, 2));
            else cards[i].root.setBackground(roundRect(C_CARD, C_BORDER, 14, 1));
        }
    }

    private void loadOrder() {
        SharedPreferences sp = getSharedPreferences(PREF, MODE_PRIVATE);
        String s = sp.getString(KEY_ORDER, "");
        if (s.isEmpty()) return;
        String[] a = s.split(",");
        if (a.length != 5) return;
        boolean[] seen = new boolean[5];
        int[] tmp = new int[5];
        for (int i = 0; i < 5; i++) {
            try {
                int m = Integer.parseInt(a[i].trim());
                if (m < 0 || m > 4 || seen[m]) return;
                seen[m] = true;
                tmp[i] = m;
            } catch (Throwable t) {
                return;
            }
        }
        System.arraycopy(tmp, 0, order, 0, 5);
    }

    private void saveOrder() {
        SharedPreferences.Editor ed = getSharedPreferences(PREF, MODE_PRIVATE).edit();
        ed.putString(KEY_ORDER, order[0] + "," + order[1] + "," + order[2] + "," + order[3] + "," + order[4]);
        ed.apply();
    }

    private Button makeBtn(String text, boolean primary) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        if (primary) {
            b.setBackground(roundRect(C_ACCENT, C_ACCENT, 10, 1));
            b.setTextColor(C_BG);
        } else {
            b.setBackground(roundRect(C_CARD, C_BORDER, 10, 1));
            b.setTextColor(C_ACCENT);
        }
        return b;
    }

    private GradientDrawable roundRect(int fill, int stroke, int radiusDp, int strokeDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(radiusDp));
        g.setStroke(dp(strokeDp), stroke);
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

    private void tick() {
        data.refresh();
        update();
    }

    private void update() {
        statusView.setText(data.statusText);
        for (int slot = 0; slot < cards.length; slot++) {
            fillCard(cards[slot], order[slot]);
        }
    }

    private void fillCard(Card c, int m) {
        c.label.setText(M_LABEL[m]);
        c.unit.setText(M_UNIT[m]);
        switch (m) {
            case M_TEMP:
                if (data.ok[BmsData.I_TMAX]) {
                    c.value.setText(String.format(Locale.US, "%.0f", data.val[BmsData.I_TMAX]));
                    c.sub.setText("最低 " + fmtInt(BmsData.I_TMIN, "℃") + " · 平均 " + fmtInt(BmsData.I_TAVG, "℃"));
                } else {
                    c.value.setText("—");
                    c.sub.setText("未读取到温度");
                }
                break;
            case M_CURR:
                if (data.ok[BmsData.I_CURR]) {
                    c.value.setText(String.format(Locale.US, "%.2f", data.val[BmsData.I_CURR]));
                    c.sub.setText("瞬时 " + data.txt[BmsData.I_INST_CURR]);
                } else {
                    c.value.setText("—");
                    c.sub.setText("—");
                }
                break;
            case M_VOLT:
                if (data.ok[BmsData.I_PACK_V]) {
                    c.value.setText(String.format(Locale.US, "%.0f", data.val[BmsData.I_PACK_V]));
                    String vmax = data.ok[BmsData.I_VMAX] ? String.format(Locale.US, "%.3f", data.val[BmsData.I_VMAX]) : "—";
                    String vmin = data.ok[BmsData.I_VMIN] ? String.format(Locale.US, "%.3f", data.val[BmsData.I_VMIN]) : "—";
                    c.sub.setText("单体 " + vmax + " / " + vmin + " V");
                } else {
                    c.value.setText("—");
                    c.sub.setText("—");
                }
                break;
            case M_KWH:
                if (data.derivedOk[BmsData.D_KWH100]) {
                    c.value.setText(data.derivedTxt[BmsData.D_KWH100]);
                    c.sub.setText("累计 " + data.txt[BmsData.I_KWH]);
                } else {
                    c.value.setText("—");
                    c.sub.setText(data.ok[BmsData.I_KWH] ? "累计 " + data.txt[BmsData.I_KWH] : "—");
                }
                break;
            case M_SPEED:
                if (data.ok[BmsData.I_SPEED]) {
                    c.value.setText(String.format(Locale.US, "%.0f", data.val[BmsData.I_SPEED]));
                    c.sub.setText("实时车速");
                } else {
                    c.value.setText("—");
                    c.sub.setText("本车固件未提供");
                }
                break;
            default:
                break;
        }
    }

    private String fmtInt(int idx, String unit) {
        if (!data.ok[idx]) return "—";
        return String.format(Locale.US, "%.0f", data.val[idx]) + " " + unit;
    }
}
