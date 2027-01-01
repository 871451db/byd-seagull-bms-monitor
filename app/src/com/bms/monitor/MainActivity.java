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

/** 首页：电耗为主卡片（电流/电压/电池温度以小字置于电耗下方），时速为第二张卡片，两张卡片可长按拖拽交换。 */
public class MainActivity extends Activity {

    private static final int C_BG = Color.rgb(14, 17, 22);
    private static final int C_CARD = Color.rgb(26, 34, 48);
    private static final int C_BORDER = Color.rgb(43, 54, 72);
    private static final int C_ACCENT = Color.rgb(51, 214, 200);
    private static final int C_LABEL = Color.rgb(154, 164, 178);
    private static final int C_WHITE = Color.rgb(240, 244, 250);

    private static final int M_KWH = 0, M_SPEED = 1;
    private static final int CARD_COUNT = 2;
    private static final String[] M_LABEL = new String[]{"电耗", "时速"};
    private static final String[] M_UNIT = new String[]{"kWh/100km", "km/h"};
    private static final String PREF = "bms_layout", KEY_ORDER = "card_order";

    private static final class Card {
        View root;
        TextView label, value, unit, sub;
        View smallBox;
        final TextView[] sVal = new TextView[3];
        TextView detail;
    }

    private BmsData data;
    private final Handler handler = new Handler();
    private TextView statusView;
    private final Card[] cards = new Card[CARD_COUNT];
    private final View[] slotViews = new View[CARD_COUNT];
    private final int[] order = new int[]{0, 1};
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

        // 上下两张主卡片：上=电耗（含小字小项），下=时速
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        glp.topMargin = dp(4);
        for (int i = 0; i < CARD_COUNT; i++) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
            if (i > 0) lp.topMargin = dp(8);
            grid.addView(makeSlot(i), lp);
        }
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
        card.setPadding(dp(22), dp(12), dp(22), dp(12));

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
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, 64);
        v.setTypeface(Typeface.DEFAULT_BOLD);
        v.setSingleLine(true);
        vrow.addView(v);

        TextView u = new TextView(this);
        u.setText(M_UNIT[slot]);
        u.setTextColor(C_ACCENT);
        u.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        u.setPadding(dp(8), 0, 0, dp(9));
        vrow.addView(u);

        card.addView(vrow);

        TextView s = new TextView(this);
        s.setText(" ");
        s.setTextColor(C_LABEL);
        s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        s.setSingleLine(true);
        s.setPadding(0, dp(2), 0, 0);
        card.addView(s);

        // 小项区（仅电耗卡片显示）：电流 / 电压 / 电池温度 以小字排在电耗下方
        LinearLayout smallBox = new LinearLayout(this);
        smallBox.setOrientation(LinearLayout.VERTICAL);
        smallBox.setPadding(0, dp(8), 0, 0);

        View divider = new View(this);
        divider.setBackgroundColor(C_BORDER);
        smallBox.addView(divider, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));

        LinearLayout srow = new LinearLayout(this);
        srow.setOrientation(LinearLayout.HORIZONTAL);
        srow.setPadding(0, dp(8), 0, 0);
        String[] labels = new String[]{"电流", "电压", "电池温度"};
        TextView[] svs = new TextView[3];
        for (int i = 0; i < labels.length; i++) {
            LinearLayout cell = new LinearLayout(this);
            cell.setOrientation(LinearLayout.HORIZONTAL);
            cell.setGravity(Gravity.CENTER_VERTICAL);

            TextView sl = new TextView(this);
            sl.setText(labels[i]);
            sl.setTextColor(C_LABEL);
            sl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            cell.addView(sl);

            TextView sv = new TextView(this);
            sv.setText("—");
            sv.setTextColor(C_WHITE);
            sv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
            sv.setTypeface(Typeface.DEFAULT_BOLD);
            sv.setSingleLine(true);
            sv.setPadding(dp(6), 0, 0, 0);
            cell.addView(sv);

            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            srow.addView(cell, clp);
            svs[i] = sv;
        }
        smallBox.addView(srow);

        TextView detail = new TextView(this);
        detail.setText(" ");
        detail.setTextColor(C_LABEL);
        detail.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        detail.setSingleLine(true);
        detail.setPadding(0, dp(4), 0, 0);
        smallBox.addView(detail);

        card.addView(smallBox);

        Card c = new Card();
        c.root = card;
        c.label = l;
        c.value = v;
        c.unit = u;
        c.sub = s;
        c.smallBox = smallBox;
        for (int i = 0; i < 3; i++) c.sVal[i] = svs[i];
        c.detail = detail;
        cards[slot] = c;
        slotViews[slot] = card;

        // 长按进入拖拽，移动到另一张卡片上松手即交换位置并保存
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
            Toast.makeText(this, "拖到另一张卡片上松手即可交换位置", Toast.LENGTH_SHORT).show();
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
        if (a.length != CARD_COUNT) return;
        try {
            int x = Integer.parseInt(a[0].trim());
            int y = Integer.parseInt(a[1].trim());
            if (x == y || x < 0 || y < 0 || x >= CARD_COUNT || y >= CARD_COUNT) return;
            order[0] = x;
            order[1] = y;
        } catch (Throwable t) {
            // 保留默认顺序
        }
    }

    private void saveOrder() {
        SharedPreferences.Editor ed = getSharedPreferences(PREF, MODE_PRIVATE).edit();
        ed.putString(KEY_ORDER, order[0] + "," + order[1]);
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
        if (m == M_KWH) {
            c.smallBox.setVisibility(View.VISIBLE);
            if (data.derivedOk[BmsData.D_KWH100]) {
                c.value.setText(data.derivedTxt[BmsData.D_KWH100]);
                c.sub.setText("累计 " + data.txt[BmsData.I_KWH]);
            } else {
                c.value.setText("—");
                c.sub.setText(data.ok[BmsData.I_KWH] ? "累计 " + data.txt[BmsData.I_KWH] : "—");
            }
            // 小项：电流 / 电压 / 电池温度
            c.sVal[0].setText(data.ok[BmsData.I_CURR] ? String.format(Locale.US, "%.2f A", data.val[BmsData.I_CURR]) : "—");
            c.sVal[1].setText(data.ok[BmsData.I_PACK_V] ? String.format(Locale.US, "%.0f V", data.val[BmsData.I_PACK_V]) : "—");
            c.sVal[2].setText(data.ok[BmsData.I_TMAX] ? String.format(Locale.US, "%.0f ℃", data.val[BmsData.I_TMAX]) : "—");
            String detail = "瞬时 " + (data.ok[BmsData.I_INST_CURR] ? String.format(Locale.US, "%.2f A", data.val[BmsData.I_INST_CURR]) : "—")
                    + " · 单体 " + (data.ok[BmsData.I_VMAX] ? String.format(Locale.US, "%.3f", data.val[BmsData.I_VMAX]) : "—")
                    + " / " + (data.ok[BmsData.I_VMIN] ? String.format(Locale.US, "%.3f", data.val[BmsData.I_VMIN]) : "—") + " V"
                    + " · 最低 " + fmtInt(BmsData.I_TMIN, "℃")
                    + " · 平均 " + fmtInt(BmsData.I_TAVG, "℃");
            c.detail.setText(detail);
        } else if (m == M_SPEED) {
            c.smallBox.setVisibility(View.GONE);
            if (data.ok[BmsData.I_SPEED]) {
                c.value.setText(String.format(Locale.US, "%.0f", data.val[BmsData.I_SPEED]));
                c.sub.setText("实时车速");
            } else {
                c.value.setText("—");
                c.sub.setText("本车固件未提供");
            }
        }
    }

    private String fmtInt(int idx, String unit) {
        if (!data.ok[idx]) return "—";
        return String.format(Locale.US, "%.0f", data.val[idx]) + " " + unit;
    }
}
