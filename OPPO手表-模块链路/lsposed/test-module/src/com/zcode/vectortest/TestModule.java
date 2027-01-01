package com.zcode.vectortest;

import android.os.Bundle;
import android.util.Log;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public class TestModule implements IXposedHookLoadPackage {
    private static final String TAG = "VectorTest";

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) throws Throwable {
        if (!"com.android.settings".equals(lpparam.packageName) && !"com.zcode.deepchat".equals(lpparam.packageName)) {
            return;
        }
        Log.i(TAG, "HANDLE_LOAD package=" + lpparam.packageName + " process=" + lpparam.processName);
        try {
            XposedHelpers.findAndHookMethod("android.app.Activity", lpparam.classLoader, "onCreate", Bundle.class, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) throws Throwable {
                    Log.i(TAG, "HOOKED_ONCREATE " + (param.thisObject != null ? param.thisObject.getClass().getName() : "null"));
                }
            });
            Log.i(TAG, "HOOK_INSTALLED package=" + lpparam.packageName);
        } catch (Throwable t) {
            Log.e(TAG, "HOOK_FAIL package=" + lpparam.packageName, t);
        }
    }
}
