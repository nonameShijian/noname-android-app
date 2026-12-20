package com.widget.noname.theme;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 主题包的文件操作：「新增主题」（复制一份）与主题名去重。
 *
 * <p>把 IO 从编辑器界面里拆出来，一是这段逻辑有明确的失败点（磁盘满、
 * 权限、源目录不存在），二是界面层只该负责交互。
 */
public final class ThemePackageStore {

    private static final String TAG = "ThemePackageStore";

    private static final String MANIFEST = "manifest.json";

    private ThemePackageStore() {
    }

    /** 所有主题名（即 {@code theme_package/} 下的目录名） */
    @NonNull
    public static Set<String> listThemeNames(@NonNull Context context) {
        Set<String> names = new HashSet<>();
        File[] dirs = rootDir(context).listFiles();
        if (dirs == null) {
            return names;
        }
        for (File dir : dirs) {
            if (dir.isDirectory()) {
                names.add(dir.getName());
            }
        }
        return names;
    }

    /**
     * 复制一个主题包为新的主题。
     *
     * @param sourceName 源主题名（可以是内置主题 —— 复制它正是新增主题的主要用法）
     * @param desiredName 想用的新名字；为 null 时自动生成「<源主题> 副本」
     * @return 实际创建的主题名；失败时抛异常（由调用方提示用户）
     */
    @NonNull
    public static String duplicate(@NonNull Context context, @NonNull String sourceName,
                                   @Nullable String desiredName) throws IOException {
        File source = new File(rootDir(context), sourceName);
        if (!source.isDirectory()) {
            throw new IOException("源主题不存在: " + sourceName);
        }

        Set<String> existing = listThemeNames(context);
        String target = desiredName == null
                ? ThemeNaming.copyNameOf(sourceName, existing)
                : resolveName(desiredName, existing);

        File targetDir = new File(rootDir(context), target);
        if (targetDir.exists()) {
            throw new IOException("同名主题已存在: " + target);
        }
        if (!targetDir.mkdirs()) {
            throw new IOException("无法创建目录: " + target);
        }

        try {
            copyDir(source, targetDir);
        } catch (IOException e) {
            // 复制到一半失败就整个删掉，别留一个残缺主题在列表里
            deleteDir(targetDir);
            throw e;
        }

        // 改写 manifest 里的 name：界面上显示的是 manifest 的 name，
        // 不改会出现「两个默认主题」，用户分不清哪个是新的。
        File manifest = new File(targetDir, MANIFEST);
        String json = manifest.isFile()
                ? new String(readAll(manifest), StandardCharsets.UTF_8)
                : null;
        String renamed = ThemeNaming.rename(json, target);

        // 新主题默认写明「最低应用版本 = 当前应用版本」。
        //
        // 为什么要给这个默认值：主题可以依赖新版本才有的字段，
        // 如果不在 manifest 里标出来，装到旧版应用上会静默失效，
        // 用户看到的只是「这主题做了但没效果」，很难排查。
        // 从别的主题复制过来时源主题可能没写这一项，这里补上。
        String current = currentVersionName(context);
        if (current != null
                && ThemeManifestEditor.topLevelValue(renamed, "minVersionName") == null) {
            renamed = ThemeManifestEditor.putText(renamed, "minVersionName", current);
        }

        writeAll(manifest, renamed);

        return target;
    }

    /**
     * 删除一个主题包。
     *
     * <p>内置主题<b>不允许</b>删除：它们随 APK 分发，删了下次启动会被重新释放，
     * 而且删掉默认主题会让应用失去兜底外观。
     */
    public static boolean delete(@NonNull Context context, @NonNull String themeName) {
        if (BuiltInThemes.isBuiltIn(themeName)) {
            return false;
        }
        boolean ok = deleteDir(new File(rootDir(context), themeName));
        if (ok) {
            // 主题各有一份 MMKV 设置（背景图路径、启动视频、图标…），
            // 只删目录会把这些留在磁盘上。同名主题以后再建出来会「继承」
            // 上一个主题的自定义背景，看起来像串了。
            clearThemeSettings(context, themeName);
        }
        return ok;
    }

    /** 清掉某个主题自己的设置存储 */
    public static void clearThemeSettings(@NonNull Context context, @NonNull String themeName) {
        try {
            com.widget.noname.Settings.ThemeSettings.clear(themeName);
        } catch (Throwable t) {
            Log.w(TAG, "清理主题设置失败: " + themeName, t);
        }
    }

    /**
     * 把外部文件复制成主题的背景图，按 {@code 0.jpg / 1.jpg / 2.jpg …} 顺序命名。
     *
     * <p><b>为什么必须是这套命名</b>：导入主题包时的类型识别条件之一就是
     * {@code *}{@code /assets/images/background/0.jpg}（见 DecompressManager）。
     * 没有 {@code 0.jpg} 的主题包根本不会被识别成主题包，所以序号必须从 0 开始连续，
     * 不能保留原来的文件名。
     *
     * <p>扩展名沿用源文件的（png/jpg/webp 都认），但序号固定。
     *
     * @return 落盘后的文件名，如 {@code 1.jpg}
     */
    @NonNull
    public static String addBackground(@NonNull Context context, @NonNull String themeName,
                                       @NonNull InputStream source, @NonNull String displayName)
            throws IOException {
        File dir = new File(themeDir(context, themeName), "assets/images/background");
        return writeSequenced(dir, source, displayName);
    }

    /**
     * 删除一张背景图。
     *
     * <p>删除后会把后面的序号依次往前挪，保证从 {@code 0} 开始连续 ——
     * 否则删掉 0.jpg 之后目录里没有 0.jpg，主题包就不再被识别，
     * 而且主题实际引用的路径也会断掉。
     *
     * @return 删除成功返回 true
     */
    public static boolean deleteBackground(@NonNull Context context, @NonNull String themeName,
                                           @NonNull String fileName) {
        File dir = new File(themeDir(context, themeName), "assets/images/background");
        File target = new File(dir, fileName);
        if (!target.isFile()) {
            return false;
        }
        if (!target.delete()) {
            return false;
        }
        // 重新编号，把空洞补上
        renumber(dir);
        return true;
    }

    /**
     * 目录内的图片按 0,1,2… 重新编号，保证连续且从 0 开始。
     *
     * <p>先全部改成临时名再改回目标名，否则「0→1、1→0」这种交换会互相覆盖。
     */
    private static void renumber(@NonNull File dir) {
        File[] files = dir.listFiles();
        if (files == null) {
            return;
        }
        java.util.List<File> images = new java.util.ArrayList<>();
        for (File f : files) {
            if (f.isFile() && isImageName(f.getName())) {
                images.add(f);
            }
        }
        images.sort((a, b) -> naturalCompare(a.getName(), b.getName()));

        // 第一轮：改名到带前缀的临时名，避开互相覆盖
        java.util.List<File> staged = new java.util.ArrayList<>();
        for (int i = 0; i < images.size(); i++) {
            File f = images.get(i);
            File tmp = new File(dir, ".__tmp_" + i + ext(f.getName()));
            if (f.renameTo(tmp)) {
                staged.add(tmp);
            } else {
                staged.add(f);
            }
        }
        // 第二轮：改成正式序号
        for (int i = 0; i < staged.size(); i++) {
            File tmp = staged.get(i);
            String ext = ext(tmp.getName());
            if (ext.isEmpty()) {
                ext = ".jpg";
            }
            //noinspection ResultOfMethodCallIgnored
            tmp.renameTo(new File(dir, i + ext));
        }
    }

    private static boolean isImageName(@NonNull String name) {
        String lower = name.toLowerCase(java.util.Locale.ROOT);
        return lower.endsWith(".jpg") || lower.endsWith(".jpeg")
                || lower.endsWith(".png") || lower.endsWith(".webp")
                || lower.startsWith(".__tmp_");
    }

    /** 取扩展名（含点）；没有则返回空串 */
    @NonNull
    private static String ext(@NonNull String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(dot) : "";
    }

    /** 按名字里的数字自然排序，避免 "10" 排在 "2" 前面 */
    private static int naturalCompare(@NonNull String a, @NonNull String b) {
        int na = leadingNumber(a);
        int nb = leadingNumber(b);
        if (na != nb) {
            return Integer.compare(na, nb);
        }
        return a.compareToIgnoreCase(b);
    }

    /** 名字开头的数字；没有则返回 Integer.MAX_VALUE（排到最后） */
    private static int leadingNumber(@NonNull String name) {
        int i = 0;
        while (i < name.length() && Character.isDigit(name.charAt(i))) {
            i++;
        }
        if (i == 0) {
            return Integer.MAX_VALUE;
        }
        try {
            return Integer.parseInt(name.substring(0, i));
        } catch (NumberFormatException e) {
            return Integer.MAX_VALUE;
        }
    }

    /**
     * 按 {@code 0.ext, 1.ext, …} 的顺序写文件，返回实际文件名。
     *
     * <p>与 {@link #writeInto} 的区别：那边保留原文件名并按需加序号，
     * 这边<b>强制</b>用序号 —— 背景图有固定命名约定，必须遵守。
     */
    @NonNull
    private static String writeSequenced(@NonNull File dir, @NonNull InputStream source,
                                         @NonNull String displayName) throws IOException {
        if (!dir.isDirectory() && !dir.mkdirs()) {
            throw new IOException("无法创建目录: " + dir);
        }
        String ext = sanitizeFileName(displayName);
        ext = ext.substring(ext.lastIndexOf('.') > 0 ? ext.lastIndexOf('.') : ext.length());
        if (ext.isEmpty() || ext.equals(".") || !isImageName("x" + ext)) {
            ext = ".jpg";
        }
        int index = 0;
        while (new File(dir, index + ext).exists() || new File(dir, index + ".jpg").exists()
                || new File(dir, index + ".png").exists() || new File(dir, index + ".webp").exists()) {
            index++;
        }
        String target = index + ext;
        File out = new File(dir, target);
        try (OutputStream os = new FileOutputStream(out)) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = source.read(buf)) != -1) {
                os.write(buf, 0, n);
            }
        }
        return target;
    }

    /**
     * 把外部文件复制成主题的启动视频。
     *
     * <p>约定路径 {@code assets/video/<名字>}。
     */
    @NonNull
    public static String importSplashVideo(@NonNull Context context, @NonNull String themeName,
                                           @NonNull InputStream source, @NonNull String displayName)
            throws IOException {
        File dir = new File(themeDir(context, themeName), "assets/video");
        return writeInto(dir, source, displayName);
    }

    /**
     * 把外部文件复制成主题的预览图。
     *
     * <p>约定路径 {@code preview/<名字>}，主题列表里展示的就是这些图。
     */
    @NonNull
    public static String importPreview(@NonNull Context context, @NonNull String themeName,
                                       @NonNull InputStream source, @NonNull String displayName)
            throws IOException {
        File dir = new File(themeDir(context, themeName), "preview");
        return writeInto(dir, source, displayName);
    }

    /**
     * 把外部文件复制成主题的自定义字体。
     *
     * <p>约定路径 {@code assets/fonts/<名字>}；具体用哪个由 manifest 的
     * {@code typography.font_file} 指定，所以要让调用方把它写进 manifest。
     */
    @NonNull
    public static String importFont(@NonNull Context context, @NonNull String themeName,
                                    @NonNull InputStream source, @NonNull String displayName)
            throws IOException {
        File dir = new File(themeDir(context, themeName), "assets/fonts");
        return writeInto(dir, source, displayName);
    }

    /** 当前应用版本名（如 1.3.2）；读不到时返回 null */
    @Nullable
    public static String currentVersionName(@NonNull Context context) {
        try {
            android.content.pm.PackageInfo info = context.getPackageManager()
                    .getPackageInfo(context.getPackageName(), 0);
            return info.versionName;
        } catch (Throwable t) {
            return null;
        }
    }

    /** 把外部文件复制成主题的音效，约定路径 {@code assets/sounds/<名字>} */
    @NonNull
    public static String importSound(@NonNull Context context, @NonNull String themeName,
                                     @NonNull InputStream source, @NonNull String displayName)
            throws IOException {
        File dir = new File(themeDir(context, themeName), "assets/sounds");
        return writeInto(dir, source, displayName);
    }

    /**
     * 导入某个音效键对应的音频，并返回要写进 manifest 的相对路径。
     *
     * <p><b>为什么固定文件名</b>：音效键是约定的固定集合（click/success/error），
     * 每个键只该有一个文件。用 {@code <键>.<扩展名>} 命名，
     * 重新上传时直接覆盖同名文件，不会在目录里堆出
     * {@code click.wav / click_2.wav / click_3.wav} 这种越传越乱的状态；
     * 同时也能从文件名一眼看出它属于哪个键。
     *
     * <p>扩展名沿用源文件（wav/ogg/mp3 都认），但会先删掉同键的旧文件
     * （扩展名可能变了，例如从 .wav 换成 .ogg）。
     *
     * @return 相对主题包根目录的路径，如 {@code assets/sounds/click.wav}
     */
    @NonNull
    public static String importSoundFor(@NonNull Context context, @NonNull String themeName,
                                        @NonNull String key, @NonNull InputStream source,
                                        @NonNull String displayName) throws IOException {
        File dir = new File(themeDir(context, themeName), "assets/sounds");
        if (!dir.isDirectory() && !dir.mkdirs()) {
            throw new IOException("无法创建目录: " + dir);
        }
        // 先清掉这个键的旧文件（可能扩展名不同）
        File[] existing = dir.listFiles();
        if (existing != null) {
            for (File f : existing) {
                String n = f.getName();
                int dot = n.lastIndexOf('.');
                String base = dot > 0 ? n.substring(0, dot) : n;
                if (base.equals(key)) {
                    //noinspection ResultOfMethodCallIgnored
                    f.delete();
                }
            }
        }
        String ext = audioExtOf(displayName);
        String target = key + ext;
        File out = new File(dir, target);
        try (OutputStream os = new FileOutputStream(out)) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = source.read(buf)) != -1) {
                os.write(buf, 0, n);
            }
        }
        return "assets/sounds/" + target;
    }

    /** 从文件名取音频扩展名；取不到或不认识时回落 .wav */
    @NonNull
    private static String audioExtOf(@NonNull String displayName) {
        String safe = sanitizeFileName(displayName).toLowerCase(java.util.Locale.ROOT);
        int dot = safe.lastIndexOf('.');
        String ext = dot > 0 ? safe.substring(dot) : "";
        switch (ext) {
            case ".wav":
            case ".ogg":
            case ".mp3":
            case ".m4a":
            case ".aac":
            case ".flac":
                return ext;
            default:
                return ".wav";
        }
    }

    /**
     * 写文件到指定目录，返回实际使用的文件名。
     *
     * <p>同名不覆盖：自动加序号，避免用户导入第二张背景时把第一张顶掉 ——
     * 这两张可能被不同主题的配置引用。
     */
    @NonNull
    private static String writeInto(@NonNull File dir, @NonNull InputStream source,
                                    @NonNull String displayName) throws IOException {
        if (!dir.isDirectory() && !dir.mkdirs()) {
            throw new IOException("无法创建目录: " + dir);
        }
        String safe = sanitizeFileName(displayName);
        String target = safe;
        int dot = safe.lastIndexOf('.');
        String base = dot > 0 ? safe.substring(0, dot) : safe;
        String ext = dot > 0 ? safe.substring(dot) : "";
        for (int i = 2; new File(dir, target).exists() && i < 10000; i++) {
            target = base + "_" + i + ext;
        }
        File out = new File(dir, target);
        try (OutputStream os = new FileOutputStream(out)) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = source.read(buf)) != -1) {
                os.write(buf, 0, n);
            }
        }
        return target;
    }

    /** 只保留安全字符，防止外部文件名带出路径 */
    @NonNull
    public static String sanitizeFileName(@NonNull String name) {
        String base = name;
        int slash = Math.max(base.lastIndexOf('/'), base.lastIndexOf('\\'));
        if (slash >= 0) {
            base = base.substring(slash + 1);
        }
        StringBuilder sb = new StringBuilder();
        for (char c : base.toCharArray()) {
            if (Character.isLetterOrDigit(c) || c == '.' || c == '_' || c == '-') {
                sb.append(c);
            } else {
                sb.append('_');
            }
        }
        String out = sb.toString();
        if (out.isEmpty() || out.equals(".") || out.equals("..")) {
            out = "file";
        }
        return out;
    }

    /** 删除主题包某个资源目录下的文件 */
    public static boolean deleteFile(@NonNull Context context, @NonNull String themeName,
                                     @NonNull String subDir, @NonNull String fileName) {
        File target = new File(new File(themeDir(context, themeName), subDir), fileName);
        return target.isFile() && target.delete();
    }

    /** 列出某个资源目录里已有的文件（供编辑器选择用） */
    @NonNull
    public static java.util.List<String> listFiles(@NonNull Context context, @NonNull String themeName,
                                                   @NonNull String subDir) {
        java.util.List<String> out = new java.util.ArrayList<>();
        File[] files = new File(themeDir(context, themeName), subDir).listFiles();
        if (files == null) {
            return out;
        }
        java.util.Arrays.sort(files, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
        for (File f : files) {
            if (f.isFile()) {
                out.add(f.getName());
            }
        }
        return out;
    }

    @NonNull
    private static File themeDir(@NonNull Context context, @NonNull String themeName) {
        return new File(rootDir(context), themeName);
    }

    @Nullable
    private static String resolveName(@NonNull String desiredName, @NonNull Set<String> existing) {
        List<String> reserved = BuiltInThemes.names();
        Set<String> taken = new HashSet<>(existing);
        taken.addAll(reserved);
        // 名字与内置主题重名、或与已有主题重名时自动加序号
        return ThemeNaming.uniqueName(desiredName, taken);
    }

    @NonNull
    private static File rootDir(@NonNull Context context) {
        return new File(context.getFilesDir(), ThemeIntegrity.THEME_PACKAGE_DIR);
    }

    private static void copyDir(@NonNull File from, @NonNull File to) throws IOException {
        File[] children = from.listFiles();
        if (children == null) {
            return;
        }
        for (File child : children) {
            if (ThemeIntegrity.CUSTOMIZED_MARKER.equals(child.getName())) {
                // 定制标记不随复制带过去：新主题是独立的一份，
                // 它是否「被定制过」应该只取决于用户对新主题做了什么。
                continue;
            }
            File target = new File(to, child.getName());
            if (child.isDirectory()) {
                if (!target.mkdirs()) {
                    throw new IOException("无法创建目录: " + target);
                }
                copyDir(child, target);
            } else {
                copyFile(child, target);
            }
        }
    }

    private static void copyFile(@NonNull File from, @NonNull File to) throws IOException {
        try (InputStream in = new FileInputStream(from);
             OutputStream out = new FileOutputStream(to)) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
            }
        }
    }

    @NonNull
    private static byte[] readAll(@NonNull File file) throws IOException {
        long len = file.length();
        byte[] buf = new byte[(int) len];
        try (InputStream in = new FileInputStream(file)) {
            int read = 0;
            while (read < buf.length) {
                int n = in.read(buf, read, buf.length - read);
                if (n < 0) {
                    break;
                }
                read += n;
            }
        }
        return buf;
    }

    private static void writeAll(@NonNull File file, @NonNull String text) throws IOException {
        try (OutputStream out = new FileOutputStream(file)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static boolean deleteDir(@NonNull File dir) {
        File[] children = dir.listFiles();
        if (children != null) {
            for (File child : children) {
                if (child.isDirectory()) {
                    deleteDir(child);
                } else {
                    //noinspection ResultOfMethodCallIgnored
                    child.delete();
                }
            }
        }
        return dir.delete();
    }
}
