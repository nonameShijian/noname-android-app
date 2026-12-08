package com.widget.noname.theme;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;

import com.alibaba.fastjson.JSONObject;
import com.widget.noname.function.functionlibrary.R;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.util.Map;

/**
 * 内置主题的完整性校验。
 *
 * <p>内置主题随 APK 一起发布，运行时会释放到应用私有目录
 * {@code files/theme_package}。为了防止用户替换其中的素材
 * （背景图、启动视频等），需要在启动时确认磁盘上的文件仍然是
 * 打包时的那一份。
 *
 * <p>原先的做法是每次启动都无条件删除并重新复制，共约 20MB，
 * 开销很大。改为：编译期由 Gradle 任务扫描 {@code assets/themes}
 * 生成「文件路径 -> 文件大小」清单（{@code res/raw/theme_manifest.json}），
 * 启动时只需比对磁盘文件大小，一致就跳过复制。
 *
 * <p>比对全程不读取 assets 内容，只做 {@link File#length()} 判断，
 * 因此开销在毫秒级。
 */
public final class ThemeIntegrity {

    private static final String TAG = "ThemeIntegrity";

    /** 内置主题相对 {@code files/theme_package} 的根目录 */
    public static final String THEME_PACKAGE_DIR = "theme_package";

    private ThemeIntegrity() {
    }

    /**
     * 校验磁盘上的内置主题是否与 APK 内的一致。
     *
     * @param context 任意 Context
     * @return true 表示文件齐全且大小全部吻合，无需重新释放；
     *         false 表示缺失或被改动过，应重新释放
     */
    public static boolean isIntact(@NonNull Context context) {
        JSONObject manifest = readManifest(context);
        if (manifest == null) {
            // 清单读不到时，保守地认为需要重新释放
            Log.w(TAG, "主题清单缺失，按需要重新释放处理");
            return false;
        }

        JSONObject files = manifest.getJSONObject("files");
        if (files == null || files.isEmpty()) {
            Log.w(TAG, "主题清单为空");
            return false;
        }

        File root = new File(context.getFilesDir(), THEME_PACKAGE_DIR);
        if (!root.isDirectory()) {
            return false;
        }

        for (Map.Entry<String, Object> entry : files.entrySet()) {
            String relPath = entry.getKey();
            long expected = toLong(entry.getValue());
            File target = new File(root, relPath);

            if (!target.isFile()) {
                Log.d(TAG, "主题文件缺失: " + relPath);
                return false;
            }
            if (target.length() != expected) {
                Log.d(TAG, "主题文件被改动: " + relPath
                        + " 期望 " + expected + " 实际 " + target.length());
                return false;
            }
        }
        return true;
    }

    /**
     * 校验并返回更详细的结果，便于日志排查或界面提示。
     */
    @NonNull
    public static Result verify(@NonNull Context context) {
        JSONObject manifest = readManifest(context);
        if (manifest == null) {
            return new Result(false, 0, 0, "清单缺失");
        }
        JSONObject files = manifest.getJSONObject("files");
        if (files == null || files.isEmpty()) {
            return new Result(false, 0, 0, "清单为空");
        }

        File root = new File(context.getFilesDir(), THEME_PACKAGE_DIR);
        int missing = 0;
        int modified = 0;
        for (Map.Entry<String, Object> entry : files.entrySet()) {
            File target = new File(root, entry.getKey());
            if (!target.isFile()) {
                missing++;
            } else if (target.length() != toLong(entry.getValue())) {
                modified++;
            }
        }
        boolean intact = missing == 0 && modified == 0;
        return new Result(intact, missing, modified, intact ? "完整" : "有文件缺失或被改动");
    }

    private static JSONObject readManifest(@NonNull Context context) {
        try (InputStream in = context.getResources().openRawResource(R.raw.theme_manifest)) {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) != -1) {
                bos.write(buf, 0, n);
            }
            return JSONObject.parseObject(bos.toString("UTF-8"));
        } catch (Exception e) {
            Log.e(TAG, "读取主题清单失败", e);
            return null;
        }
    }

    private static long toLong(Object o) {
        if (o instanceof Number) {
            return ((Number) o).longValue();
        }
        try {
            return Long.parseLong(String.valueOf(o));
        } catch (NumberFormatException e) {
            return -1L;
        }
    }

    /** 校验结果 */
    public static final class Result {
        public final boolean intact;
        public final int missing;
        public final int modified;
        @NonNull
        public final String description;

        Result(boolean intact, int missing, int modified, @NonNull String description) {
            this.intact = intact;
            this.missing = missing;
            this.modified = modified;
            this.description = description;
        }

        @NonNull
        @Override
        public String toString() {
            return "Result{intact=" + intact + ", missing=" + missing
                    + ", modified=" + modified + ", desc=" + description + "}";
        }
    }
}
