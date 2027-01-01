package com.bms.monitor;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

/** 开机广播接收器：设置中开启“开机自动打开充电助手”后，车机启动完成时自动进入充电助手监测充电。 */
public class BootReceiver extends BroadcastReceiver {

    private static final String TAG = "BMSPROBE";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || intent.getAction() == null) return;
        String action = intent.getAction();
        if (!Intent.ACTION_BOOT_COMPLETED.equals(action)
                && !"android.intent.action.QUICKBOOT_POWERON".equals(action)) {
            return;
        }
        if (!AppSettings.bootAutoStart(context)) return;
        try {
            // 任务栈：首页在下，充电助手在上，充电助手按返回可回到首页
            Intent main = new Intent(context, MainActivity.class);
            Intent charge = new Intent(context, ChargeActivity.class);
            main.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            charge.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivities(new Intent[]{main, charge});
            Log.i(TAG, "boot autostart: ChargeActivity launched");
        } catch (Throwable t) {
            Log.w(TAG, "boot autostart failed", t);
        }
    }
}
