package com.bms.monitor;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

/** 首页（扁平 Material 风格）：电耗主卡片（电流/电压/电池温度小字置于下方）+ 时速卡片，横竖屏自适应，长按拖拽交换。 */
public class MainActivity extends Activity {

    private static final int M_KWH = 0, M_SPEED = 1;
    private static final int CARD_COUNT = 2;
    private static final String[] M_LABEL = new String[]{"电耗", "时速"};
    private static final String[] M_UNIT = new String[]{"kWh/100km", "km/h"};
    private static final String PREF = "bms_layout", KEY_ORDER = "card_order";

    private static final class Card {
        View root;
        TextView label, value, unit, sub;
        View smallBox;
        final TextView[] sLabel = new TextView[3];
        final TextView[] sVal = new TextView[3];
        TextView detail;
    }

    private BmsData data;
    private final Handler handler = new Handler();
    private TextView statusView;
    private final Card[] cards = new Card[CARD_COUNT];
    private final View[] slotViews = new View[CARD_COUNT];
    private final LinearLayout.LayoutParams[] slotLp = new LinearLayout.LayoutParams[CARD_COUNT];
    private final int[] order = new int[]{0, 1};
    private final int[] loc = new int[2];
    private int dragSlot = -1;
    private boolean hintShown = false;
    private boolean landscape = true;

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
        landscape = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        loadOrder();
        setContentView(buildUi());
    }

    private View buildUi() {
        int pad = Ui.dp(this, landscape ? 16 : 18);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BG);
        root.setPadding(pad, Ui.dp(this, 8), pad, Ui.dp(this, 10));

        statusView = Ui.text(this, "", 12, Ui.TEXT3, false);
        statusView.setGravity(Gravity.END);
        root.addView(statusView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams glp = landscape
                ? new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
                : new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        glp.topMargin = Ui.dp(this, 2);
        for (int i = 0; i < CARD_COUNT; i++) {
            LinearLayout.LayoutParams lp = landscape
                    ? new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
                    : new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = i > 0 ? Ui.dp(this, landscape ? 10 : 14) : 0;
            slotLp[i] = lp;
            grid.addView(makeSlot(i), lp);
        }
        root.addView(grid, glp);

        if (!landscape) {
            View spacer = new View(this);
            root.addView(spacer, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        }

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setPadding(0, Ui.dp(this, 10), 0, 0);

        TextView more = Ui.button(this, "更多信息", false, 16);
        more.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, MoreActivity.class));
            }
        });
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, Ui.dp(this, 48), 1f);
        bar.addView(more, blp);

        TextView charge = Ui.button(this, "充电助手", true, 16);
        charge.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, ChargeActivity.class));
            }
        });
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, Ui.dp(this, 48), 1f);
        clp.leftMargin = Ui.dp(this, 10);
        bar.addView(charge, clp);

        root.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return root;
    }

    private View makeSlot(final int slot) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBackground(Ui.round(this, Ui.SURFACE, 24));
        card.setPadding(Ui.dp(this, 24), Ui.dp(this, landscape ? 14 : 20), Ui.dp(this, 24), Ui.dp(this, landscape ? 14 : 20));
        card.setClickable(true);

        TextView l = Ui.text(this, M_LABEL[slot], 15, Ui.TEXT2, true);
        card.addView(l);

        LinearLayout vrow = new LinearLayout(this);
        vrow.setOrientation(LinearLayout.HORIZONTAL);
        vrow.setGravity(Gravity.BOTTOM);
        vrow.setPadding(0, Ui.dp(this, 2), 0, 0);

        TextView v = Ui.text(this, "—", landscape ? 68 : 64, Ui.TEXT, true);
        v.setSingleLine(true);
        vrow.addView(v);

        TextView u = Ui.text(this, M_UNIT[slot], 18, Ui.PRIMARY, true);
        u.setPadding(Ui.dp(this, 8), 0, 0, Ui.dp(this, 12));
        vrow.addView(u);

        card.addView(vrow);

        TextView s = Ui.text(this, " ", 14, Ui.TEXT3, false);
        s.setSingleLine(true);
        s.setPadding(0, Ui.dp(this, 2), 0, 0);
        card.addView(s);

        // 小项区：电耗卡片为 电流/电压/电池温度；时速卡片为 行程里程/行程电耗/估算续航
        LinearLayout smallBox = new LinearLayout(this);
        smallBox.setOrientation(LinearLayout.VERTICAL);
        smallBox.setPadding(0, Ui.dp(this, 8), 0, 0);

        View divider = new View(this);
        divider.setBackgroundColor(Ui.DIVIDER);
        smallBox.addView(divider, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 1)));

        LinearLayout srow = new LinearLayout(this);
        srow.setOrientation(LinearLayout.HORIZONTAL);
        srow.setPadding(0, Ui.dp(this, 8), 0, 0);
        String[] labels = new String[]{"电流", "电压", "电池温度"};
        TextView[] sls = new TextView[3];
        TextView[] svs = new TextView[3];
        for (int i = 0; i < labels.length; i++) {
            LinearLayout cell = new LinearLayout(this);
            cell.setOrientation(LinearLayout.HORIZONTAL);
            cell.setGravity(Gravity.CENTER_VERTICAL);

            TextView sl = Ui.text(this, labels[i], 13, Ui.TEXT3, false);
            sl.setSingleLine(true);
            cell.addView(sl);
            sls[i] = sl;

            TextView sv = Ui.text(this, "—", 15, Ui.TEXT, true);
            sv.setSingleLine(true);
            sv.setPadding(Ui.dp(this, 5), 0, 0, 0);
            cell.addView(sv);

            srow.addView(cell, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            svs[i] = sv;
        }
        smallBox.addView(srow);

        TextView detail = Ui.text(this, " ", 12, Ui.TEXT3, false);
        detail.setSingleLine(true);
        detail.setPadding(0, Ui.dp(this, 4), 0, 0);
        smallBox.addView(detail);

        card.addView(smallBox);

        Card c = new Card();
        c.root = card;
        c.label = l;
        c.value = v;
        c.unit = u;
        c.sub = s;
        c.smallBox = smallBox;
        for (int i = 0; i < 3; i++) {
            c.sLabel[i] = sls[i];
            c.sVal[i] = svs[i];
        }
        c.detail = detail;
        cards[slot] = c;
        slotViews[slot] = card;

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

    /** 电耗主卡片分得更大高度，时速卡片更紧凑；交换顺序后同步调整。 */
    private void layoutWeights() {
        if (!landscape) return;
        for (int slot = 0; slot < CARD_COUNT; slot++) {
            float w = order[slot] == M_KWH ? 1.15f : 0.85f;
            if (slotLp[slot] != null && slotLp[slot].weight != w) {
                slotLp[slot].weight = w;
                slotViews[slot].setLayoutParams(slotLp[slot]);
            }
        }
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
            if (i == dragSlot) cards[i].root.setBackground(Ui.roundStroke(this, Ui.SURFACE, Ui.PRIMARY, 24, 2));
            else cards[i].root.setBackground(Ui.round(this, Ui.SURFACE, 24));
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
        layoutWeights();
        for (int slot = 0; slot < cards.length; slot++) {
            fillCard(cards[slot], order[slot]);
        }
    }

    private void fillCard(Card c, int m) {
        c.label.setText(M_LABEL[m]);
        c.unit.setText(M_UNIT[m]);
        if (m == M_KWH) {
            c.smallBox.setVisibility(View.VISIBLE);
            setSmallLabels(c, "电流", "电压", "电池温度");
            if (data.derivedOk[BmsData.D_KWH100]) {
                c.value.setText(data.derivedTxt[BmsData.D_KWH100]);
                c.sub.setText("累计 " + data.txt[BmsData.I_KWH]);
            } else {
                c.value.setText("—");
                c.sub.setText(data.ok[BmsData.I_KWH] ? "累计 " + data.txt[BmsData.I_KWH] : "—");
            }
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
            c.smallBox.setVisibility(View.VISIBLE);
            setSmallLabels(c, "行程里程", "行程电耗", "估算续航");
            boolean hasSpeed = data.ok[BmsData.I_SPEED];
            if (hasSpeed) {
                c.value.setText(String.format(Locale.US, "%.0f", data.val[BmsData.I_SPEED]));
                c.sub.setText(data.tripActive ? "实时车速 · 行程中" : "实时车速");
            } else {
                c.value.setText("—");
                c.sub.setText("本车固件未提供");
            }
            boolean hasTrip = data.hasTripData();
            c.sVal[0].setText(hasTrip ? String.format(Locale.US, "%.1f km", data.tripKm) : "—");
            c.sVal[1].setText(hasTrip && data.tripKwh > 0 ? String.format(Locale.US, "%.2f kWh", data.tripKwh) : "—");
            boolean estOk = !Double.isNaN(data.estRangeKm) && data.estRangeKm > 0;
            if (estOk) c.sVal[2].setText(String.format(Locale.US, "≈%.0f km", data.estRangeKm));
            else if (data.ok[BmsData.I_RANGE]) c.sVal[2].setText(String.format(Locale.US, "%.0f km", data.val[BmsData.I_RANGE]));
            else c.sVal[2].setText("—");

            StringBuilder det = new StringBuilder();
            if (!Double.isNaN(data.remainKwh)) det.append("可用 ").append(String.format(Locale.US, "%.1f kWh", data.remainKwh));
            if (!Double.isNaN(data.avgKwh100)) {
                if (det.length() > 0) det.append(" · ");
                det.append("按 ").append(String.format(Locale.US, "%.1f kWh/100km", data.avgKwh100)).append(" 估算");
            }
            if (data.ok[BmsData.I_RANGE]) {
                if (det.length() > 0) det.append(" · ");
                det.append("BMS 续航 ").append(String.format(Locale.US, "%.0f km", data.val[BmsData.I_RANGE]));
            }
            c.detail.setText(det.length() == 0 ? "等待行驶数据后估算" : det.toString());
        }
    }

    private void setSmallLabels(Card c, String a, String b, String d) {
        if (!a.contentEquals(c.sLabel[0].getText())) c.sLabel[0].setText(a);
        if (!b.contentEquals(c.sLabel[1].getText())) c.sLabel[1].setText(b);
        if (!d.contentEquals(c.sLabel[2].getText())) c.sLabel[2].setText(d);
    }

    private String fmtInt(int idx, String unit) {
        if (!data.ok[idx]) return "—";
        return String.format(Locale.US, "%.0f", data.val[idx]) + " " + unit;
    }
}
