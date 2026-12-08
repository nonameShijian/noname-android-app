package com.widget.noname.devtools;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * DevTools 前端资源的定位与读取。
 *
 * <p>资源原本打包在 assets/devtools-frontend 里，体积约 111MB，是 APK 中
 * 占比最大的部分之一。现改为随应用更新附带一个 devtools-frontend.zip，
 * 由用户下载后解压到应用私有目录，从而把 APK 里的这部分去掉。
 *
 * <p>读取顺序：
 * <ol>
 *     <li>本地解压目录（{@code files/devtools-frontend/}）—— 优先级最高，
 *         这样更新版本只需重新下载，不必改动 APK；</li>
 *     <li>assets 里的旧数据 —— 兼容尚未下载过的老用户。</li>
 * </ol>
 */
public final class DevToolsAssets {

    private static final String TAG = "DevToolsAssets";

    /** 解压目录名，位于 files/ 下 */
    public static final String LOCAL_DIR_NAME = "devtools-frontend";

    private DevToolsAssets() {
    }

    /** 本地解压目录 */
    @NonNull
    public static File getLocalDir(@NonNull Context context) {
        return new File(context.getFilesDir(), LOCAL_DIR_NAME);
    }

    /**
     * 本地是否已有一份可用的前端资源。
     *
     * <p>以入口文件 inspector.html 是否存在作为判断依据。
     */
    public static boolean isLocalReady(@NonNull Context context) {
        return new File(getLocalDir(context), "inspector.html").isFile();
    }

    /**
     * 打开一个前端资源。
     *
     * @param path 相对路径，可带或不带 {@code devtools-frontend/} 前缀
     * @return 数据流；本地与 assets 都没有时返回 null
     */
    @Nullable
    public static InputStream open(@NonNull Context context, @NonNull String path) {
        String relative = normalize(path);
        if (relative == null) {
            return null;
        }

        // 1) 本地解压目录
        File local = new File(getLocalDir(context), relative);
        if (local.isFile()) {
            try {
                return new FileInputStream(local);
            } catch (IOException e) {
                Log.w(TAG, "读取本地资源失败: " + relative, e);
            }
        }

        // 2) assets 兜底
        try {
            return context.getAssets().open("devtools-frontend/" + relative);
        } catch (IOException e) {
            Log.w(TAG, "资源不存在: " + relative);
            return null;
        }
    }

    /**
     * 把外部传入的路径规范化为相对 devtools-frontend 的路径。
     *
     * @return 规范化后的路径；非法路径（含 .. 等）返回 null
     */
    @Nullable
    public static String normalize(@Nullable String path) {
        if (path == null) {
            return "inspector.html";
        }
        String p = path;
        if (p.startsWith("/")) {
            p = p.substring(1);
        }
        if (p.startsWith("devtools-frontend/")) {
            p = p.substring("devtools-frontend/".length());
        }
        if (p.isEmpty()) {
            return "inspector.html";
        }
        // 防止目录穿越
        if (p.contains("..")) {
            return null;
        }
        return p;
    }
}
