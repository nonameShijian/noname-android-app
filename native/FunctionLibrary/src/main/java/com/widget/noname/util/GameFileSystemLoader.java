package com.widget.noname.util;

import android.content.Context;

import androidx.annotation.Nullable;

/**
 * 保证当前进程的 WebViewFileSystemLoader 已指向指定游戏目录。
 *
 * <p>它决定游戏 WebView 请求 {@code https://localhost/...} 时从哪个游戏目录读文件。
 * 以前只在 LaunchActivity 启动时初始化一次；而桌面快捷方式/切换版本后会直接进入
 * MainActivity（不经过 LaunchActivity），如果不在 MainActivity 里补一次初始化，
 * WebView 读不到游戏文件就会黑屏。
 *
 * <p>同一个进程里重复调用是安全的：路径没变时直接跳过。
 */
public final class GameFileSystemLoader {

    @Nullable
    private static String initializedPath = null;

    private GameFileSystemLoader() {
    }

    public static synchronized void ensureInitialized(@Nullable Context context,
                                                      @Nullable String gameDir) {
        if (context == null || gameDir == null || gameDir.isEmpty()) {
            return;
        }
        if (gameDir.equals(initializedPath)) {
            return;
        }
        try {
            new com.widget.noname.nativelib.NativeLib()
                    .initializeWebViewFileSystemLoader(context, gameDir);
            initializedPath = gameDir;
        } catch (Throwable t) {
            android.util.Log.e("GameFileSystemLoader",
                    "初始化 WebViewFileSystemLoader 失败: " + gameDir, t);
        }
    }
}
