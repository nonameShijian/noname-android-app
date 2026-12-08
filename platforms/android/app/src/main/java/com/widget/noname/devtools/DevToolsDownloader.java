package com.widget.noname.devtools;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.widget.noname.common.util.FileConstant;
import com.widget.noname.Settings;
import com.widget.noname.okhttp.HostsDns;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * DevTools 前端资源的下载与解压。
 *
 * <p>前端资源约 111MB，原先整个打包在 APK 的 assets 里，是 APK 体积的大头。
 * 现改为随应用更新发布一个 {@code devtools-frontend.zip}，由应用按需下载
 * 并解压到私有目录，从而把这块从 APK 里去掉。
 *
 * <p>zip 内的文件直接位于根目录（没有外层文件夹）。
 */
public final class DevToolsDownloader {

    private static final String TAG = "DevToolsDownloader";

    /** 发布地址：与应用安装包同仓库的 Releases */
    private static final String DOWNLOAD_URL =
            "https://github.com/nonameShijian/noname-android-app/releases/latest/download/devtools-frontend.zip";

    /** 下载完成标记，记录 zip 大小，便于判断是否需要重新下载 */
    private static final String KEY_INSTALLED_SIZE = "devtools_frontend_size";

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static volatile boolean sDownloading;

    /**
     * 下载进行中又收到的新请求。
     *
     * <p>后台静默下载（ensureAvailable）与打开调试页时的显式下载可能同时发生，
     * 后者不应直接失败，而应等待正在进行的那次下载结束后一并回调。
     */
    private static final java.util.List<Callback> sWaiters =
            new java.util.concurrent.CopyOnWriteArrayList<>();

    /** 下载进度回调，均在主线程触发 */
    public interface Callback {
        void onStart();

        void onProgress(int percent);

        void onSuccess();

        void onFailure(String reason);
    }

    private DevToolsDownloader() {
    }

    /** 是否正在下载 */
    public static boolean isDownloading() {
        return sDownloading;
    }


    /** 下载并解压 */
    public static void download(@NonNull Context context, @NonNull Callback callback) {
        if (sDownloading) {
            // 已有下载在进行：等它结束后统一回调，避免报「正在下载中」这种无意义错误
            sWaiters.add(callback);
            return;
        }
        sDownloading = true;
        final Context appCtx = context.getApplicationContext();
        MAIN.post(callback::onStart);

        new Thread(() -> {
            File zip = null;
            try {
                String url = DOWNLOAD_URL;
                if (Settings.getGithubAcceleration()) {
                    String prefix = Settings.getGithubDownloadAcceleration();
                    if (prefix != null && !prefix.isEmpty()) {
                        url = prefix + url;
                    }
                }
                Log.e(TAG, "下载地址: " + url);

                zip = new File(appCtx.getCacheDir(), "devtools-frontend.zip");
                if (!downloadFile(appCtx, url, zip, callback)) {
                    MAIN.post(() -> callback.onFailure("下载失败"));
                    notifyWaiters(false, "下载失败");
                    return;
                }

                File dir = DevToolsAssets.getLocalDir(appCtx);
                Log.e(TAG, "开始解压到 " + dir.getAbsolutePath());
                unzip(zip, dir);

                if (!new File(dir, "inspector.html").isFile()) {
                    MAIN.post(() -> callback.onFailure("压缩包内容不完整"));
                    notifyWaiters(false, "压缩包内容不完整");
                    return;
                }

                appCtx.getSharedPreferences(FileConstant.PREFS_NAME, Context.MODE_PRIVATE)
                        .edit().putLong(KEY_INSTALLED_SIZE, zip.length()).apply();
                MAIN.post(callback::onSuccess);
                notifyWaiters(true, null);
            } catch (Throwable e) {
                Log.e(TAG, "下载解压异常", e);
                String msg = e.getMessage() != null ? e.getMessage() : "unknown";
                MAIN.post(() -> callback.onFailure(msg));
                notifyWaiters(false, msg);
            } finally {
                if (zip != null && zip.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    zip.delete();
                }
                sDownloading = false;
            }
        }, "devtools-download").start();
    }

    /** 通知所有等待中的请求 */
    private static void notifyWaiters(boolean success, @Nullable String reason) {
        if (sWaiters.isEmpty()) {
            return;
        }
        java.util.List<Callback> copy = new java.util.ArrayList<>(sWaiters);
        sWaiters.clear();
        for (Callback cb : copy) {
            MAIN.post(() -> {
                if (success) {
                    cb.onSuccess();
                }
                else {
                    cb.onFailure(reason != null ? reason : "unknown");
                }
            });
        }
    }

    /** 删除已下载的资源（回到 assets 兜底） */
    public static void removeLocal(@NonNull Context context) {
        File dir = DevToolsAssets.getLocalDir(context);
        deleteRecursively(dir);
        context.getSharedPreferences(FileConstant.PREFS_NAME, Context.MODE_PRIVATE)
                .edit().remove(KEY_INSTALLED_SIZE).apply();
    }

    // ---------------- 内部实现 ----------------

    private static boolean downloadFile(@NonNull Context context,
                                        @NonNull String url,
                                        @NonNull File target,
                                        @NonNull Callback callback) {
        File temp = new File(target.getPath() + ".tmp");
        long existing = temp.exists() ? temp.length() : 0;

        OkHttpClient.Builder builder = new OkHttpClient.Builder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .writeTimeout(60, TimeUnit.SECONDS);
        if (!HostsDns.hostMap.isEmpty()) {
            builder.dns(new HostsDns());
        }

        Request.Builder rb = new Request.Builder().url(url);
        if (existing > 0) {
            rb.header("Range", "bytes=" + existing + "-");
        }

        try (Response response = builder.build().newCall(rb.build()).execute()) {
            if (!response.isSuccessful() || response.body() == null) {
                Log.e(TAG, "HTTP " + response.code());
                return false;
            }
            boolean append = response.code() == 206 && existing > 0;
            long total = response.body().contentLength();

            try (InputStream in = response.body().byteStream();
                 FileOutputStream out = new FileOutputStream(temp, append)) {
                if (!append) {
                    existing = 0;
                }
                byte[] buf = new byte[64 * 1024];
                long written = existing;
                int lastPercent = -1;
                int n;
                while ((n = in.read(buf)) != -1) {
                    out.write(buf, 0, n);
                    written += n;
                    if (total > 0) {
                        int percent = (int) (written * 100 / total);
                        if (percent != lastPercent) {
                            lastPercent = percent;
                            final int p = percent;
                            MAIN.post(() -> callback.onProgress(p));
                        }
                    }
                }
            }

            if (target.exists() && !target.delete()) {
                Log.w(TAG, "删除旧文件失败");
            }
            if (!temp.renameTo(target)) {
                Log.e(TAG, "重命名失败");
                return false;
            }
            return true;
        } catch (Exception e) {
            Log.e(TAG, "下载异常", e);
            return false;
        }
    }

    /** 解压 zip（文件直接位于根目录，无外层文件夹） */
    private static void unzip(@NonNull File zip, @NonNull File targetDir) throws IOException {
        if (!targetDir.exists() && !targetDir.mkdirs()) {
            throw new IOException("无法创建目录: " + targetDir);
        }
        String root = targetDir.getCanonicalPath();
        byte[] buf = new byte[64 * 1024];

        try (ZipInputStream in = new ZipInputStream(new FileInputStream(zip))) {
            ZipEntry entry;
            while ((entry = in.getNextEntry()) != null) {
                String name = entry.getName();
                // 去掉可能存在的 ./ 前缀
                while (name.startsWith("./")) {
                    name = name.substring(2);
                }
                if (name.isEmpty() || name.contains("..")) {
                    continue;
                }
                File outFile = new File(targetDir, name);
                // 防止目录穿越
                if (!outFile.getCanonicalPath().startsWith(root)) {
                    continue;
                }
                if (entry.isDirectory()) {
                    //noinspection ResultOfMethodCallIgnored
                    outFile.mkdirs();
                    continue;
                }
                File parent = outFile.getParentFile();
                if (parent != null && !parent.exists() && !parent.mkdirs()) {
                    continue;
                }
                try (FileOutputStream out = new FileOutputStream(outFile)) {
                    int n;
                    while ((n = in.read(buf)) != -1) {
                        out.write(buf, 0, n);
                    }
                }
            }
        }
    }

    private static void deleteRecursively(@Nullable File f) {
        if (f == null || !f.exists()) {
            return;
        }
        if (f.isDirectory()) {
            File[] children = f.listFiles();
            if (children != null) {
                for (File c : children) {
                    deleteRecursively(c);
                }
            }
        }
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }
}
