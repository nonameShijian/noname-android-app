package com.widget.noname.util;

import android.os.Build;
import android.webkit.WebView;

import androidx.annotation.Nullable;

/**
 * 每个游戏主体独立的 WebView 数据目录（{@code app_webview_<目录名>}）。
 *
 * <p>{@link WebView#setDataDirectorySuffix(String)} 每个进程只能生效一次，而且必须在
 * 本进程创建第一个 WebView 之前调用。之前在 Application.onCreate 里用当时 MMKV 中的
 * 当前主体来设 —— 通过桌面快捷方式直接进入另一个版本时，这个值还是上一次的主体，
 * 于是新版本会读写到旧版本的数据目录（看起来就像数据被清了 / 串了）。
 *
 * <p>所以改为：由真正知道“这次要开哪个版本”的 Activity 在创建 WebView 之前调用
 * {@link #ensureApplied(String)}；若当前进程已经锁定到别的后缀，返回 false，
 * 调用方应换一个新进程重新进入。
 */
public final class WebViewDataDir {

    private static final String INVALID = "\u0000invalid";

    /** 本进程已经设置好的后缀；null 表示还没设置过 */
    @Nullable
    private static String appliedSuffix = null;

    private WebViewDataDir() {
    }

    /**
     * 确保本进程的 WebView 数据目录后缀为 {@code suffix}（游戏目录名）。
     *
     * @param suffix 游戏目录名；null / 空表示还没有当前游戏（不设置后缀，使用默认目录）
     * @return true 表示本进程已是这个后缀（或无需设置）；false 表示本进程已经锁定到
     *         别的后缀 / WebView 已创建，无法在本进程内切换，需要重启进程
     */
    public static synchronized boolean ensureApplied(@Nullable String suffix) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return true;
        }
        if (suffix == null || suffix.isEmpty()) {
            return appliedSuffix == null || appliedSuffix.isEmpty();
        }
        if (appliedSuffix != null) {
            return appliedSuffix.equals(suffix);
        }
        try {
            WebView.setDataDirectorySuffix(suffix);
            appliedSuffix = suffix;
            android.util.Log.i("WebViewDataDir", "WebView 数据目录后缀 -> " + suffix
                    + " (pid " + android.os.Process.myPid() + ")");
            return true;
        } catch (Throwable t) {
            // WebView 已经被创建过（或 setDataDirectorySuffix 被调用过），本进程无法再改
            android.util.Log.w("WebViewDataDir", "无法在本进程切换 WebView 数据目录后缀到 "
                    + suffix + " (pid " + android.os.Process.myPid() + ")", t);
            appliedSuffix = INVALID;
            return false;
        }
    }

    /** 当前进程实际设置的后缀（调试 / 日志用） */
    @Nullable
    public static synchronized String getAppliedSuffix() {
        return appliedSuffix;
    }
}
