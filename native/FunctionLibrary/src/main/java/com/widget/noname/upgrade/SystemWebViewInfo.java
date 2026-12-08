package com.widget.noname.upgrade;

import com.widget.noname.common.util.FileConstant;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * 查询「系统本机」WebView 的真实信息（不受库的 hook 影响）。
 *
 * <p><b>为什么需要这个类：</b>
 * 库在替换 WebView 成功后会<b>保留</b>持久的 {@code PackageManagerServiceHook} 与
 * {@code ActivityManagerHook}，并且缓存了 {@code SYSTEM_WEB_VIEW_PACKAGE_INFO}。
 * 因此下面这些常规读法在替换生效后都会返回「应用内正在使用的」那个 WebView，
 * 而不是系统原本的：
 * <ul>
 *     <li>{@code WebViewUpgrade.getSystemWebViewPackageName()/Version()}</li>
 *     <li>{@code PackageManager.getPackageInfo(...)} —— 被 PMS hook 拦截，
 *         连 {@code applicationInfo.sourceDir} 都被改写</li>
 * </ul>
 *
 * <p><b>所以这里只信任两处来源：</b>
 * <ol>
 *     <li>{@link #recordSystemBaseline} 在替换发生前记录下来的真实值；</li>
 *     <li>{@code /proc} 与系统属性等完全不经过 PackageManager 的信息。</li>
 * </ol>
 */
public final class SystemWebViewInfo {

    private static final String TAG = "SystemWebViewInfo";

    private static final String PREF = FileConstant.PREFS_NAME;
    private static final String KEY_BASELINE_NAME = "webview_system_baseline_name";
    private static final String KEY_BASELINE_VERSION = "webview_system_baseline_version";

    private SystemWebViewInfo() {
    }

    /**
     * 刷新系统 WebView 的真实信息，**必须在替换发生之前调用**。
     *
     * <p>替换一旦生效，PackageManager 返回的就是被改写的值，届时再也拿不到真实值，
     * 所以要在应用启动早期（hook 尚未安装时）存一份。
     *
     * <p>注意：不能「记录一次就永不更新」——用户在系统设置里换掉 WebView 之后，
     * 旧基线会一直残留，导致界面显示错误的系统实现。因此每次启动都刷新，
     * 只有当本次读取明显已被 hook 污染时才跳过（见 {@link #looksHooked}）。
     */
    public static void recordSystemBaseline(@Nullable Context context) {
        if (context == null) {
            return;
        }
        android.content.SharedPreferences sp =
                context.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        try {
            String name = com.norman.webviewup.lib.WebViewUpgrade.getSystemWebViewPackageName();
            String version = com.norman.webviewup.lib.WebViewUpgrade.getSystemWebViewPackageVersion();
            if (name == null) {
                return;
            }
            if (looksHooked(context, name, version)) {
                Log.e(TAG, "本次读取疑似已被 hook 污染，保留旧基线: " + name + " " + version);
                return;
            }
            String oldName = sp.getString(KEY_BASELINE_NAME, null);
            String oldVersion = sp.getString(KEY_BASELINE_VERSION, null);
            sp.edit()
                    .putString(KEY_BASELINE_NAME, name)
                    .putString(KEY_BASELINE_VERSION, version)
                    .apply();
            if (!name.equals(oldName) || !version.equals(oldVersion)) {
                Log.e(TAG, "更新系统 WebView 基线: " + oldName + " " + oldVersion
                        + " -> " + name + " " + version);
            }
        } catch (Throwable e) {
            Log.w(TAG, "记录基线失败", e);
        }
    }

    /**
     * 判断这次读到的系统 WebView 信息是否其实已被 hook 改写。
     *
     * <p>库内部把 {@code WebView.getCurrentWebViewPackage()} 的结果缓存在静态字段
     * {@code SYSTEM_WEB_VIEW_PACKAGE_INFO} 里，只取一次、永不刷新；而
     * {@code WebViewUpdateServiceHook} 又会把 ServiceManager 里 {@code webviewupdate}
     * 的 binder 换成代理。两条读取路径都会命中被替换后的服务，所以这个缓存里装的
     * 很可能是「应用内正在使用」的包，而不是系统原本的。
     *
     * <p>判断依据按可靠性排序，命中任意一条即认为不可信：
     * <ol>
     *     <li><b>读到的包名在系统上根本不存在</b> —— 最可靠的依据，
     *         只查「包装没装」，不碰任何会被 hook 的「当前用的是谁」查询；</li>
     *     <li>读到的包名就是我们自己下载的那个包 —— 说明读到的是应用内替换后的值。</li>
     * </ol>
     *
     * <p>不再用「版本等于待安装版本」或「包名变但版本未变」这类近似判断：
     * 前者会误伤，后者会把用户真实切换系统 WebView 的情况当成污染，
     * 导致基线永远停在旧值。有了第 1 条，这些近似判断已经没有必要。
     */
    private static boolean looksHooked(@NonNull Context context,
                                       @NonNull String name, @Nullable String version) {
        // 1) 该包名在系统上不存在
        if (!isInstalledWebViewPackage(context, name)) {
            Log.e(TAG, "读到未安装的包名，判定为污染: " + name);
            return true;
        }

        // 2) 读到的就是我们自己下载的包
        if (WebViewUpgradeUtils.isDownloadedPackage(context, name)) {
            Log.e(TAG, "读到的是已下载的 WebView 包，判定为污染: " + name);
            return true;
        }

        return false;
    }

    /**
     * 该包名是否作为 WebView 安装在系统上。
     *
     * <p>只查「包装没装」，不查「当前用的是谁」，因此不受
     * {@code WebViewUpdateServiceHook} 影响；包名本身也不是它改写的对象。
     *
     * <p>这里刻意<b>不</b>校验 {@code com.android.webview.WebViewLibrary} 元数据：
     * 部分正式发布的 WebView（如 canary 渠道）并不带该字段，用它判断会把正常包
     * 误判为「未安装」。本方法只需要确认包存在。
     *
     * <p>依赖 AndroidManifest 里已声明的 {@code <queries>}，否则在 Android 11+
     * 上会被包可见性限制挡住。
     */
    private static boolean isInstalledWebViewPackage(@NonNull Context context,
                                                     @NonNull String packageName) {
        try {
            android.content.pm.ApplicationInfo ai =
                    context.getPackageManager().getApplicationInfo(packageName, 0);
            return ai != null;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        } catch (Throwable e) {
            // 查询本身出错时不做否定判断，避免把正常情况误判为污染
            Log.w(TAG, "查询包信息失败: " + packageName, e);
            return true;
        }
    }

    /** 系统 WebView 的包名；优先用基线 */
    @Nullable
    public static String getPackageName(@Nullable Context context) {
        if (context == null) {
            return null;
        }
        String baseline = context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .getString(KEY_BASELINE_NAME, null);
        if (baseline != null) {
            return baseline;
        }
        // 基线还没建立（首次运行且尚未替换），此时读到的就是真实值
        return com.norman.webviewup.lib.WebViewUpgrade.getSystemWebViewPackageName();
    }

    /** 系统 WebView 的真实版本名；优先用基线 */
    @Nullable
    public static String getVersionName(@Nullable Context context) {
        if (context == null) {
            return null;
        }
        android.content.SharedPreferences sp =
                context.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        String baseline = sp.getString(KEY_BASELINE_VERSION, null);
        if (baseline != null) {
            return baseline;
        }
        return com.norman.webviewup.lib.WebViewUpgrade.getSystemWebViewPackageVersion();
    }

    /**
     * 读取指定包的版本名。
     *
     * <p>如果查询的是系统 WebView 本身，直接用基线；
     * 其它包（如 chrome、beta）不受 hook 影响，可按常规方式读。
     */
    @Nullable
    public static String getVersionNameOf(@Nullable Context context, @Nullable String packageName) {
        if (context == null || packageName == null) {
            return null;
        }
        String systemName = getPackageName(context);
        if (packageName.equals(systemName)) {
            return getVersionName(context);
        }
        try {
            PackageInfo pi = context.getPackageManager().getPackageInfo(packageName, 0);
            return pi != null ? pi.versionName : null;
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    /** 清除基线（换回系统 WebView 或需要重新采集时调用） */
    public static void clearBaseline(@Nullable Context context) {
        if (context == null) {
            return;
        }
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
                .remove(KEY_BASELINE_NAME)
                .remove(KEY_BASELINE_VERSION)
                .apply();
    }
}
