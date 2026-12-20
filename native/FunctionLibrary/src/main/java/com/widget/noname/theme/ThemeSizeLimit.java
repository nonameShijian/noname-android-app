package com.widget.noname.theme;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Locale;

/**
 * 主题包的体积约束。
 *
 * <h3>为什么需要约束</h3>
 *
 * 主题包会把 wallpaper、启动视频、预览图整份复制进应用私有目录。
 * 内置主题最大 7MB（默认主题），而用户自己做主题时很容易塞进
 * 几十 MB 的单张图或几分钟的视频 —— 那会让启动解压变慢、
 * 占用存储、分享时也传不出去。
 *
 * <h3>为什么是「分级提示」而不是一刀切拒绝</h3>
 *
 * 上限设太松没意义，设太严会把合理的大主题挡在外面。所以：
 * <ul>
 *   <li>超过 {@link #WARN_BYTES}：能导入，但提示用户包偏大</li>
 *   <li>超过 {@link #MAX_BYTES}：拒绝导入，并说明超了多少</li>
 * </ul>
 * 单个文件也单独限制（{@link #MAX_SINGLE_FILE_BYTES}），
 * 因为一张 40MB 的背景图既解码慢又容易 OOM。
 */
public final class ThemeSizeLimit {

    /** 整个主题包的上限：60MB。内置主题约 7MB，留了充足的余量 */
    public static final long MAX_BYTES = 60L * 1024 * 1024;

    /** 超过这个大小就给用户一个「包偏大」的提示，但仍然允许导入 */
    public static final long WARN_BYTES = 25L * 1024 * 1024;

    /** 单个资源文件上限：20MB。背景图/视频单文件超过这个就偏大了 */
    public static final long MAX_SINGLE_FILE_BYTES = 20L * 1024 * 1024;

    private ThemeSizeLimit() {
    }

    /**
     * 检查包体积。
     *
     * @return null 表示没问题；否则返回要显示给用户的原因
     */
    @Nullable
    public static String checkTotal(long bytes) {
        if (bytes > MAX_BYTES) {
            return String.format(Locale.ROOT,
                    "主题包过大：%s，上限 %s。请压缩背景图或去掉启动视频后再导入",
                    format(bytes), format(MAX_BYTES));
        }
        return null;
    }

    /** 是否应该给「包偏大」的提示（不阻止导入） */
    public static boolean shouldWarn(long bytes) {
        // 等于上限属于「刚好通过」，不该再提示偏大 ——
        // 边界上多一句警告会让用户以为有问题。
        return bytes > WARN_BYTES && bytes < MAX_BYTES;
    }

    /**
     * 检查单个文件。
     *
     * @param fileName 文件名，仅用于提示
     * @return null 表示没问题
     */
    @Nullable
    public static String checkSingleFile(@NonNull String fileName, long bytes) {
        if (bytes > MAX_SINGLE_FILE_BYTES) {
            return String.format(Locale.ROOT,
                    "%s 过大（%s，单文件上限 %s）",
                    fileName, format(bytes), format(MAX_SINGLE_FILE_BYTES));
        }
        return null;
    }

    /** 人类可读的大小 */
    @NonNull
    public static String format(long bytes) {
        if (bytes >= 1024L * 1024 * 1024) {
            return String.format(Locale.ROOT, "%.1f GB", bytes / (1024.0 * 1024 * 1024));
        }
        if (bytes >= 1024L * 1024) {
            return String.format(Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024));
        }
        if (bytes >= 1024L) {
            return String.format(Locale.ROOT, "%.0f KB", bytes / 1024.0);
        }
        return bytes + " B";
    }

    /** 统计目录总大小；目录不存在返回 0 */
    public static long directorySize(@Nullable java.io.File dir) {
        if (dir == null || !dir.isDirectory()) {
            return 0;
        }
        long total = 0;
        java.io.File[] files = dir.listFiles();
        if (files == null) {
            return 0;
        }
        for (java.io.File f : files) {
            total += f.isDirectory() ? directorySize(f) : f.length();
        }
        return total;
    }
}
