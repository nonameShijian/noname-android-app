package com.widget.noname.common.util;

import android.content.Context;

import java.io.File;

/**
 * 应用外部存储目录相关的路径工具。
 *
 * <p>几个容易混淆的概念，先理清（以 com.widget.noname 为例）：
 * <pre>
 *   getExternalFilesDir(null)     = /storage/emulated/0/Android/data/com.widget.noname/files
 *   getAppRootFiles(ctx)          = 上面这个（files 目录本身）
 *   getAppRoot(ctx)               = 同上，也是 files 目录
 *   getExternalCacheDir()         = /storage/emulated/0/Android/data/com.widget.noname/cache
 * </pre>
 *
 * <p><b>游戏主体放在 files/ 下</b>，例如
 * {@code /storage/emulated/0/Android/data/com.widget.noname/files/<项目名>/}。
 * 因此 {@link #getAppRoot(Context)} 返回的是 files 目录本身，
 * 而不是它的父级 —— 早期某份副本返回父级，会导致扫描范围错位、找不到已导入的项目。
 *
 * <p>放在 :Common 是因为 FunctionVersion 等模块需要遍历游戏目录，
 * 而 :Common 不依赖任何自有模块。
 */
public final class JavaPathUtil {
    private static final String PATH_EMPTY = "";

    private JavaPathUtil() {
    }

    /**
     * 应用外部存储的 files 目录，即 {@code Android/data/<包名>/files/}。
     *
     * <p>游戏主体就在这个目录下。返回前会确保目录存在：部分设备首次启动时
     * 尚未创建，直接返回可能导致后续遍历出错。取不到时返回 null。
     */
    public static File getAppRoot(Context context) {
        if (null != context) {
            File filesDir = context.getExternalFilesDir(null);

            if (null != filesDir) {
                // 外部存储可能刚被挂载或用户清理过，这里确保目录存在，
                // 否则后续遍历会拿到空结果。
                if (!filesDir.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    filesDir.mkdirs();
                }
                return filesDir;
            }
        }

        return null;
    }

    /**
     * 同 {@link #getAppRoot(Context)}，但返回绝对路径字符串；取不到时返回空串。
     */
    public static String getAppRootPath(Context context) {
        if (null != context) {
            File rootFile = getAppRoot(context);

            if (null != rootFile) {
                return rootFile.getAbsolutePath();
            }
        }

        return PATH_EMPTY;
    }

    /**
     * 应用外部存储的 files 目录，即 {@code Android/data/<包名>/files}。
     *
     * <p>这是 {@code WebViewFileSystemLoader} 拼接游戏路径时用的基准目录，
     * {@link JsPathUtil} 也用它。
     */
    public static File getAppRootFiles(Context context) {
        if (null != context) {
            return context.getExternalFilesDir(null);
        }

        return null;
    }

    /**
     * 同 {@link #getAppRootFiles(Context)}，但返回路径字符串；取不到时返回空串。
     */
    public static String getAppRootFilesPath(Context context) {
        if (null != context) {
            File rootFiles = getAppRootFiles(context);

            if (null != rootFiles) {
                return rootFiles.getPath();
            }
        }

        return PATH_EMPTY;
    }

    /**
     * 应用外部缓存目录，即 {@code Android/data/<包名>/cache}。
     */
    public static File getAppRootCache(Context context) {
        if (null != context) {
            return context.getExternalCacheDir();
        }

        return null;
    }

    /**
     * 同 {@link #getAppRootCache(Context)}，但返回路径字符串；取不到时返回空串。
     */
    public static String getAppRootCachePath(Context context) {
        if (null != context) {
            File rootCacheFile = getAppRootCache(context);

            if (null != rootCacheFile) {
                return rootCacheFile.getPath();
            }
        }

        return PATH_EMPTY;
    }
}
