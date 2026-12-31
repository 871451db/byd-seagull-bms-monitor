package com.bms.monitor;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.pm.PackageManager;
import android.util.Log;

import java.lang.reflect.Method;

/**
 * 只读客户端。
 * 通过 ContextWrapper 拦截 BYDAUTO_* 权限检查（客户端校验），
 * 再反射调用系统自带 SDK android.hardware.bydauto.* 读取 (dev, fid)。
 * 只读：只用 get(int,int) / getDouble(int,int)。
 */
public final class BmsReader {

    private static final String TAG = "BMSPROBE";

    public static final class Res {
        public final boolean ok;
        public final int value;
        public final String err;

        Res(boolean ok, int value, String err) {
            this.ok = ok;
            this.value = value;
            this.err = err;
        }
    }

    /** 对 android.permission.BYDAUTO_ 前缀的权限直接返回已授予 */
    public static final class BydPermissionContext extends ContextWrapper {
        public BydPermissionContext(Context base) {
            super(base);
        }

        private static boolean isByd(String perm) {
            return perm != null && perm.startsWith("android.permission.BYDAUTO_");
        }

        @Override
        public int checkPermission(String perm, int pid, int uid) {
            if (isByd(perm)) return PackageManager.PERMISSION_GRANTED;
            return super.checkPermission(perm, pid, uid);
        }

        @Override
        public int checkCallingPermission(String perm) {
            if (isByd(perm)) return PackageManager.PERMISSION_GRANTED;
            return super.checkCallingPermission(perm);
        }

        @Override
        public int checkCallingOrSelfPermission(String perm) {
            if (isByd(perm)) return PackageManager.PERMISSION_GRANTED;
            return super.checkCallingOrSelfPermission(perm);
        }

        @Override
        public int checkSelfPermission(String perm) {
            if (isByd(perm)) return PackageManager.PERMISSION_GRANTED;
            return super.checkSelfPermission(perm);
        }

        @Override
        public void enforceCallingOrSelfPermission(String perm, String message) {
            if (isByd(perm)) return;
            super.enforceCallingOrSelfPermission(perm, message);
        }

        @Override
        public void enforceCallingPermission(String perm, String message) {
            if (isByd(perm)) return;
            super.enforceCallingPermission(perm, message);
        }

        @Override
        public void enforcePermission(String perm, int pid, int uid, String message) {
            if (isByd(perm)) return;
            super.enforcePermission(perm, pid, uid, message);
        }
    }

    private final Context appCtx;
    private Object device;
    private Method mGet;
    private Method mGetDouble;
    private String error;

    public BmsReader(Context ctx) {
        appCtx = ctx.getApplicationContext();
        init();
    }

    public void init() {
        device = null;
        error = null;
        mGet = null;
        mGetDouble = null;
        try {
            Context wrapped = new BydPermissionContext(appCtx);
            Class<?> cls = Class.forName("android.hardware.bydauto.statistic.BYDAutoStatisticDevice");
            Method gi = cls.getMethod("getInstance", Context.class);
            Object dev = gi.invoke(null, wrapped);
            if (dev == null) {
                error = "getInstance returned null";
                return;
            }
            device = dev;
            Class<?> abs = Class.forName("android.hardware.bydauto.AbsBYDAutoDevice");
            Method g = abs.getDeclaredMethod("get", int.class, int.class);
            g.setAccessible(true);
            mGet = g;
            try {
                Method gd = abs.getDeclaredMethod("getDouble", int.class, int.class);
                gd.setAccessible(true);
                mGetDouble = gd;
            } catch (Throwable ignore) {
            }
        } catch (Throwable t) {
            error = t.toString();
            Log.e(TAG, "init fail", t);
        }
    }

    public boolean ready() {
        return device != null && mGet != null;
    }

    public String errorText() {
        return error == null ? "" : error;
    }

    public Res getInt(int dev, int fid) {
        if (!ready()) {
            return new Res(false, 0, "not ready: " + error);
        }
        try {
            Object r = mGet.invoke(device, dev, fid);
            return new Res(true, ((Integer) r).intValue(), null);
        } catch (Throwable t) {
            Throwable c = t.getCause() != null ? t.getCause() : t;
            return new Res(false, 0, c.toString());
        }
    }

    public float getFloat(int dev, int fid) {
        if (!ready()) {
            return Float.NaN;
        }
        if (mGetDouble != null) {
            try {
                Object r = mGetDouble.invoke(device, dev, fid);
                return ((Double) r).floatValue();
            } catch (Throwable t) {
                Throwable c = t.getCause() != null ? t.getCause() : t;
                Log.w(TAG, "getDouble fail " + fid + ": " + c);
            }
        }
        // 回退：把整数读数的位模式当 float 解释
        Res r = getInt(dev, fid);
        if (r.ok) {
            return Float.intBitsToFloat(r.value);
        }
        return Float.NaN;
    }
}
