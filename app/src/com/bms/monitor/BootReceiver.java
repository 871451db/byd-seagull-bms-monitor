package com.bms.monitor;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

/** 开机广播接收器：设置中开启“开机自动启动”后，车机启动完成时自动打开主界面。 */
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
            Intent i = new Intent(context, MainActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            context.startActivity(i);
            Log.i(TAG, "boot autostart: MainActivity launched");
        } catch (Throwable t) {
            Log.w(TAG, "boot autostart failed", t);
        }
    }
}
