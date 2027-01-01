package com.bms.monitor;

import android.content.Context;

/** 应用设置持久化：开机自启动开关。 */
public final class AppSettings {

    private static final String PREF = "bms_settings";
    private static final String KEY_BOOT = "boot_autostart";

    private AppSettings() {
    }

    public static boolean bootAutoStart(Context ctx) {
        return ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).getBoolean(KEY_BOOT, false);
    }

    public static void setBootAutoStart(Context ctx, boolean enabled) {
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putBoolean(KEY_BOOT, enabled).apply();
    }
}
