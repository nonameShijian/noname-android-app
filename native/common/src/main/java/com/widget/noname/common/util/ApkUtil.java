package com.widget.noname.common.util;

import android.content.Context;
import android.content.pm.PackageManager;

/**
 * APK / 应用安装状态相关的工具。
 *
 * <p>放在 :Common 里是因为 FunctionImport、FunctionVersion 等多个模块都要用，
 * 而 :Common 不依赖任何自有模块，其它模块可以直接引用而不必依赖 FunctionLibrary。
 */
public final class ApkUtil {

    private ApkUtil() {
    }

    /**
     * 判断指定包名的应用是否已安装。
     *
     * <p>注意：调用方需自行保证 context 非空。传入 {@code null} 时返回 false，
     * 与「未安装」的行为一致，便于调用方统一处理（例如「未安装就提示去下载」）。
     */
    public static boolean isAppInstalled(Context context, String packageName) {
        if (context == null || packageName == null || packageName.isEmpty()) {
            return false;
        }

        try {
            PackageManager pm = context.getPackageManager();
            pm.getPackageInfo(packageName, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }
}
