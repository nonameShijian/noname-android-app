package com.widget.noname.theme;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * 主题分享：把主题目录打包成可导入的 zip。
 *
 * <h3>为什么用系统的 ZipOutputStream 而不是项目里已有的 7z/zip 引擎</h3>
 *
 * 那些引擎是给「解压」用的，压缩侧要么不支持、要么参数复杂。
 * 导出只需要一个标准的 zip，用 JDK 自带的就够了，还少一个依赖面。
 *
 * <h3>包内结构必须与导入格式一致</h3>
 *
 * 导入时识别主题包的条件是包内存在 {@code manifest.json} 与
 * {@code assets/images/background/0.jpg}（见 DecompressManager）。测试样例
 * 也是直接把 {@code assets/ manifest.json preview/} 放在根上，
 * <b>不带外层目录</b> —— 所以这里也平铺，不能套一层主题名目录，
 * 否则导出的包别人导不回来。
 */
public final class ThemeExporter {

    private static final String TAG = "ThemeExporter";

    private ThemeExporter() {
    }

    /**
     * 把主题导出成 zip。
     *
     * @param target 输出文件（调用方决定放缓存目录还是外部目录）
     * @return 成功时返回 target；失败抛异常，由调用方提示
     */
    @NonNull
    public static File export(@NonNull Context context, @NonNull String themeName,
                              @NonNull File target) throws IOException {
        File dir = new File(new File(context.getFilesDir(), ThemeIntegrity.THEME_PACKAGE_DIR),
                themeName);
        if (!dir.isDirectory()) {
            throw new IOException("主题目录不存在: " + themeName);
        }
        File manifest = new File(dir, "manifest.json");
        if (!manifest.isFile()) {
            throw new IOException("主题缺少 manifest.json");
        }

        File parent = target.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            throw new IOException("无法创建输出目录");
        }

        List<File> files = new ArrayList<>();
        collect(dir, files);
        if (files.isEmpty()) {
            throw new IOException("主题目录为空");
        }

        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(target))) {
            for (File f : files) {
                // 相对路径，且统一用正斜杠 —— zip 规范要求，同时也让
                // 「带反斜杠的条目名」这个老问题不会在导出侧再次出现。
                String rel = relativize(dir, f).replace(File.separatorChar, '/');
                if (rel.startsWith("/")) {
                    rel = rel.substring(1);
                }
                ZipEntry entry = new ZipEntry(rel);
                // 固定时间戳：同样的主题重复导出应得到相同内容，
                // 便于用户对比「这次和上次是不是一份」
                entry.setTime(manifest.lastModified());
                zos.putNextEntry(entry);
                copy(f, zos);
                zos.closeEntry();
            }
        } catch (IOException e) {
            // 失败时删掉半成品，别留一个打不开的 zip
            //noinspection ResultOfMethodCallIgnored
            target.delete();
            throw e;
        }
        return target;
    }

    /** 递归收集常规文件（目录条目不必单独写入，解压时会自动创建） */
    private static void collect(@NonNull File dir, @NonNull List<File> out) {
        File[] children = dir.listFiles();
        if (children == null) {
            return;
        }
        Arrays.sort(children, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
        for (File child : children) {
            if (child.isDirectory()) {
                collect(child, out);
            } else if (child.isFile()) {
                // 定制标记是本机的内部状态，不该分享出去 ——
                // 别人拿到之后会以为「这个主题被作者定制过」
                if (ThemeIntegrity.CUSTOMIZED_MARKER.equals(child.getName())) {
                    continue;
                }
                out.add(child);
            }
        }
    }

    private static void copy(@NonNull File file, @NonNull ZipOutputStream zos) throws IOException {
        try (InputStream in = new java.io.FileInputStream(file)) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) != -1) {
                zos.write(buf, 0, n);
            }
        }
    }

    /** 求 file 相对 base 的路径 */
    @NonNull
    private static String relativize(@NonNull File base, @NonNull File file) {
        String basePath = base.getAbsolutePath();
        String filePath = file.getAbsolutePath();
        if (filePath.startsWith(basePath)) {
            String rel = filePath.substring(basePath.length());
            return rel.startsWith(File.separator) ? rel.substring(1) : rel;
        }
        return file.getName();
    }

    /**
     * 导出用的默认文件名。
     *
     * <p>用主题名，但把路径分隔符与 zip 里的非法字符换掉，
     * 避免在别的应用里保存时出错。
     */
    @NonNull
    public static String defaultFileName(@NonNull String themeName) {
        StringBuilder sb = new StringBuilder();
        for (char c : themeName.toCharArray()) {
            if (c == '/' || c == '\\' || c == ':' || c == '*' || c == '?'
                    || c == '"' || c == '<' || c == '>' || c == '|') {
                sb.append('_');
            } else {
                sb.append(c);
            }
        }
        return sb.append(".zip").toString();
    }

    /** 主题是否可分享（存在且非空） */
    public static boolean canExport(@NonNull Context context, @Nullable String themeName) {
        if (themeName == null || themeName.isEmpty()) {
            return false;
        }
        File dir = new File(new File(context.getFilesDir(), ThemeIntegrity.THEME_PACKAGE_DIR),
                themeName);
        return new File(dir, "manifest.json").isFile();
    }
}
