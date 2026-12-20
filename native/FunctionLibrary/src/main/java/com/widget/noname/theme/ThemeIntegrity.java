package com.widget.noname.theme;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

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

    /**
     * 「该主题已被用户编辑过」的标记文件名，放在主题目录里。
     *
     * <p>为什么需要它：内置主题的磁盘副本会和 APK 内的清单逐个比对大小，
     * 不一致就整个删掉重放。主题编辑器允许用户直接改当前主题 ——
     * 改完的 manifest 大小必然不同，下一次启动就会被还原，用户的编辑全丢。
     *
     * <p>光比对大小也不够可靠：用户改动后大小恰好相同的情况虽然少见，
     * 但一旦发生，编辑会「静默丢失」，比报错更难排查。
     * 所以用标记文件明确区分「磁盘副本被改动过」和「用户有意定制过」。
     */
    public static final String CUSTOMIZED_MARKER = ".user_customized";

    private ThemeIntegrity() {
    }

    /** 该主题目录是否被用户定制过 */
    public static boolean isCustomized(@NonNull Context context, @NonNull String themeName) {
        File marker = new File(new File(context.getFilesDir(), THEME_PACKAGE_DIR), themeName);
        return new File(marker, CUSTOMIZED_MARKER).isFile();
    }

    /** 标记该主题已被用户定制，此后启动不再用 APK 内的副本覆盖它 */
    public static void markCustomized(@NonNull Context context, @NonNull String themeName) {
        File dir = new File(new File(context.getFilesDir(), THEME_PACKAGE_DIR), themeName);
        if (!dir.isDirectory()) {
            return;
        }
        try {
            //noinspection ResultOfMethodCallIgnored
            new File(dir, CUSTOMIZED_MARKER).createNewFile();
        } catch (Exception e) {
            Log.w(TAG, "写入定制标记失败: " + themeName, e);
        }
    }

    /** 取消定制标记（例如用户选择「恢复出厂设置」时） */
    public static void clearCustomized(@NonNull Context context, @NonNull String themeName) {
        File marker = new File(new File(context.getFilesDir(), THEME_PACKAGE_DIR), themeName);
        //noinspection ResultOfMethodCallIgnored
        new File(marker, CUSTOMIZED_MARKER).delete();
    }

    /**
     * 校验磁盘上的内置主题是否与 APK 内的一致。
     *
     * <p>被用户定制过的主题<b>直接跳过校验</b>：既然用户改过，就不该被覆盖。
     *
     * @param context 任意 Context
     * @return true 表示文件齐全且大小全部吻合（或该主题已被定制），无需重新释放；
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
            // 按主题逐个判断是否被定制过，而不是「有任一主题被定制就整体跳过」。
            //
            // 旧逻辑的缺陷：用户在「默认主题 副本」上改过一次，就会把
            // 四个内置主题的版本更新永久冻结 —— 新版 APK 里内置主题新增的文件
            // （比如这次加的 assets/sounds）再也不会被释放出来，
            // 而且没有任何提示，只在「点了没声音」时才隐约察觉。
            String themeName = firstSegment(relPath);
            if (themeName != null && isCustomized(context, themeName)) {
                continue; // 这个主题用户改过，不动它
            }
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

    /** 取相对路径的第一段作为主题名；取不到返回 null */
    @Nullable
    private static String firstSegment(@NonNull String relPath) {
        int slash = relPath.indexOf('/');
        return slash > 0 ? relPath.substring(0, slash) : null;
    }

    /**
     * 校验并返回更详细的结果，便于日志排查或界面提示。
     */
    @NonNull
    public static Result verify(@NonNull Context context) {
        if (hasAnyCustomizedTheme(context)) {
            return new Result(true, 0, 0, "存在用户定制过的主题");
        }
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

    /**
     * 是否至少有一个主题被用户定制过。
     *
     * @deprecated 只用于统计/提示。判断「要不要重新释放」请用 {@link #isIntact}
     *             —— 它会按主题逐个跳过，不再因为某个主题被定制就整体放弃。
     */
    @Deprecated
    public static boolean hasAnyCustomizedTheme(@NonNull Context context) {
        File root = new File(context.getFilesDir(), THEME_PACKAGE_DIR);
        File[] dirs = root.listFiles();
        if (dirs == null) {
            return false;
        }
        for (File dir : dirs) {
            if (dir.isDirectory() && new File(dir, CUSTOMIZED_MARKER).isFile()) {
                return true;
            }
        }
        return false;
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
