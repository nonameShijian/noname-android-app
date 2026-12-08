package com.widget.noname.upgrade.catalog;

import android.os.Build;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.norman.webviewup.lib.WebViewUpgrade;

/**
 * 根据更新目录判断系统 WebView 是否有新版。
 *
 * <p>判定规则（与产品约定一致）：
 * <ol>
 *     <li>只看“同包名”的条目：系统用的是 com.google.android.webview.canary，
 *         就不会拿 com.google.android.webview 的版本去比；</li>
 *     <li>只考虑 arch 匹配、min_api 不高于当前系统的包；</li>
 *     <li>目录里的最高版本 <b>严格大于</b> 系统版本才算有更新；
 *         本地版本更高或持平都不提示。</li>
 * </ol>
 */
public final class WebViewUpdateChecker {

    private WebViewUpdateChecker() {
    }

    /** 检测结果 */
    public enum Status {
        /** 有可用新版 */
        HAS_UPDATE,
        /** 已是最新，或目录最高版本不高于本地 */
        UP_TO_DATE,
        /** 目录里没有该包名的任何条目（如 canary / beta / 第三方内核） */
        NO_SOURCE,
        /** 有该包名，但没有能在本机安装的包（arch 或 min_api 都不满足） */
        NO_INSTALLABLE,
        /** 目录加载失败（网络问题） */
        LOAD_FAILED
    }

    /** 一次检测的完整结果 */
    public static final class Result {
        @NonNull
        public final Status status;
        @NonNull
        public final String systemPackageName;
        @NonNull
        public final String systemVersion;
        /** 有更新时为可下载的条目，否则为 null */
        @Nullable
        public final WebViewPackageEntry latest;

        Result(@NonNull Status status,
               @NonNull String systemPackageName,
               @NonNull String systemVersion,
               @Nullable WebViewPackageEntry latest) {
            this.status = status;
            this.systemPackageName = systemPackageName;
            this.systemVersion = systemVersion;
            this.latest = latest;
        }

        public boolean hasUpdate() {
            return status == Status.HAS_UPDATE && latest != null;
        }

        @NonNull
        @Override
        public String toString() {
            return "Result{" + status + ", sys=" + systemPackageName + "@" + systemVersion
                    + ", latest=" + latest + "}";
        }
    }

    /**
     * 执行检测。
     *
     * @param catalog 已加载的目录，可为 null（表示加载失败）
     */
    @NonNull
    public static Result check(@Nullable WebViewCatalog catalog) {
        String pkg = WebViewUpgrade.getSystemWebViewPackageName();
        String ver = WebViewUpgrade.getSystemWebViewPackageVersion();

        if (pkg == null) {
            pkg = "";
        }
        if (ver == null) {
            ver = "";
        }

        if (catalog == null) {
            return new Result(Status.LOAD_FAILED, pkg, ver, null);
        }
        if (!catalog.hasPackage(pkg)) {
            return new Result(Status.NO_SOURCE, pkg, ver, null);
        }

        WebViewPackageEntry latest = catalog.getLatestInstallable(pkg);
        if (latest == null) {
            return new Result(Status.NO_INSTALLABLE, pkg, ver, null);
        }

        // 严格大于才算有更新：本地更高或持平都不提示
        if (WebViewCatalog.compareVersion(latest.version, ver) > 0) {
            return new Result(Status.HAS_UPDATE, pkg, ver, latest);
        }
        return new Result(Status.UP_TO_DATE, pkg, ver, latest);
    }

    /** 当前设备的简要信息，便于在提示里说明 */
    @NonNull
    public static String describeDevice() {
        return "SDK " + Build.VERSION.SDK_INT + " · " + JoinAbis.join(Build.SUPPORTED_ABIS);
    }

    private static final class JoinAbis {
        @NonNull
        static String join(@NonNull String[] abis) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < abis.length && i < 3; i++) {
                if (i > 0) {
                    sb.append('/');
                }
                sb.append(abis[i]);
            }
            return sb.toString();
        }
    }
}
