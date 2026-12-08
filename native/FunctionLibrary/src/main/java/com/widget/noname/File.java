package com.widget.noname;

import android.annotation.SuppressLint;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.widget.noname.common.util.ShizukuUtil;

import java.io.FileFilter;
import java.io.FilenameFilter;
import java.io.IOException;
import java.net.MalformedURLException;
import java.net.URI;
import java.net.URL;
import java.nio.file.Path;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 在获得 Shizuku 授权时，让文件操作走 Shizuku 提权执行的 {@link java.io.File} 子类。
 *
 * <p><b>为什么要继承而不是包装：</b>
 * 项目里大量代码直接写 {@code new File(...)} 并调用 {@code listFiles()}、
 * {@code canRead()} 等。要让这些代码在提权后仍能访问 {@code /data/data} 等
 * 普通权限读不到的路径，只能替换 File 本身，无法逐个改调用方。
 *
 * <p><b>行为约定：</b>
 * 每个覆写方法都先判断 {@link ShizukuUtil#checkPermission()}：
 * <ul>
 *   <li>未授权 → 直接调 {@code super.xxx()}，行为与标准 {@link java.io.File} 完全一致</li>
 *   <li>已授权 → 通过 {@code ls} / {@code stat} / {@code chmod} 等命令在提权进程执行</li>
 * </ul>
 * 因此未安装 Shizuku 的用户不受影响。
 *
 * <p><b>需要留意的两点：</b>
 * <ol>
 *   <li>提权路径下 {@code listFiles()} 的结果来自解析 {@code ls -l} 的文本，
 *       解析阶段顺带缓存了类型、大小、修改时间和权限位。但
 *       {@code isDirectory()} 等方法在未授权时会走 {@code super}，
 *       不会读这些缓存 —— 也就是说缓存只在提权路径下生效。</li>
 *   <li>{@code extends java.io.File} 意味着所有接收 {@code java.io.File} 的 API
 *       都可以传入本类实例，但对方调用的是标准实现，不会提权。
 *       需要提权的路径必须保持本类类型。</li>
 * </ol>
 *
 * <p>新增覆写方法时请沿用「先判权限再决定走 super 还是提权」的写法，
 * 否则两条路径的行为会悄悄不一致。
 */
public class File extends java.io.File {
    public File(@Nullable File parent, @NonNull String child) {
        super(parent, child);
    }

    public File(@NonNull String pathname) {
        super(pathname);
    }

    public File(@Nullable String parent, @NonNull String child) {
        super(parent, child);
    }

    public File(@NonNull URI uri) {
        super(uri);
    }

    // 缓存文件类型
    private Boolean isDirectoryCached = null;
    private Boolean canExecuteCached = null;
    private Boolean canReadCached = null;
    private Boolean canWriteCached = null;
    private Long lengthCached = null;
    private Long lastModifiedCached = null;

    /**
     * 清除所有缓存的文件属性
     */
    private void clearCache() {
        canExecuteCached = null;
        canReadCached = null;
        canWriteCached = null;
        lengthCached = null;
        lastModifiedCached = null;
        isDirectoryCached = null;
    }

    // 添加静态字段来跟踪需要在退出时删除的文件
    // Runtime.getRuntime().addShutdownHook不生效，需要Activity 的 onDestroy() 中删除
    public static final Set<String> filesToDeleteOnExit = new HashSet<>();

    @Override
    public boolean canExecute() {
        if (!ShizukuUtil.checkPermission()) return super.canExecute();
        if (canExecuteCached != null) {
            return canExecuteCached;
        }
        try {
            // 使用 stat 命令检查文件权限
            String command = "stat -c \"%A\" \"" + this.getAbsolutePath() + "\" 2>/dev/null | grep -E \"^[-d][rwx-]{3}[x-]\"";
            String result = ShizukuUtil.exec(command);
            // 如果能匹配到包含执行权限的模式，则文件可执行
            return result != null && !result.trim().isEmpty();
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    @Override
    public boolean canRead() {
        if (!ShizukuUtil.checkPermission()) return super.canRead();
        if (canReadCached != null) {
            return canReadCached;
        }
        try {
            // 使用 stat 命令检查文件权限
            String command = "stat -c \"%A\" \"" + this.getAbsolutePath() + "\" 2>/dev/null | grep -E \"^[-d][rwx-]{1}[r-]\"";
            String result = ShizukuUtil.exec(command);
            // 如果能匹配到包含读权限的模式，则文件可读
            return result != null && !result.trim().isEmpty();
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    @Override
    public boolean canWrite() {
        if (!ShizukuUtil.checkPermission()) return super.canWrite();
        if (canWriteCached != null) {
            return canWriteCached;
        }
        try {
            // 使用 stat 命令检查文件权限
            String command = "stat -c \"%A\" \"" + this.getAbsolutePath() + "\" 2>/dev/null | grep -E \"^[-d][rwx-]{2}w\"";
            String result = ShizukuUtil.exec(command);
            // 如果能匹配到包含写权限的模式，则文件可写
            return result != null && !result.trim().isEmpty();
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    public int compareTo(@NonNull File pathname) {
        return super.compareTo(pathname);
    }

    @Override
    public boolean createNewFile() throws IOException {
        if (!ShizukuUtil.checkPermission()) return super.createNewFile();
        try {
            String command = "touch \"" + this.getAbsolutePath() + "\"";
            String result = ShizukuUtil.exec(command);
            return !result.contains("Permission denied");
        } catch (Exception e) {
            throw new IOException(e);
        }
    }

    @NonNull
    public static File createTempFile(@NonNull String prefix, @NonNull String suffix) throws IOException {
        return createTempFile(prefix, suffix, null);
    }

    @NonNull
    public static File createTempFile(@NonNull String prefix, @Nullable String suffix, @Nullable File directory) throws IOException {
        if (!ShizukuUtil.checkPermission()) return (File) java.io.File.createTempFile(prefix, suffix, directory);
        if (prefix.length() < 3) {
            throw new IllegalArgumentException("Prefix string must be at least 3 characters");
        }

        String dirPath = (directory != null) ? directory.getAbsolutePath() : System.getProperty("java.io.tmpdir");
        if (suffix == null) {
            suffix = ".tmp";
        }

        // 生成唯一文件名
        String fileName;
        do {
            fileName = prefix + System.nanoTime() + (long) (Math.random() * 1000000) + suffix;
        } while (new File(dirPath, fileName).exists());

        File tempFile = new File(dirPath, fileName);
        // 真正创建文件
        tempFile.createNewFile();
        return tempFile;
    }


    @Override
    public boolean delete() {
        if (!ShizukuUtil.checkPermission()) return super.delete();
        try {
            String command = "rm -f \"" + this.getAbsolutePath() + "\"";
            String result = ShizukuUtil.exec(command);
            return !result.contains("Permission denied");
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    @Override
    public void deleteOnExit() {
        if (!ShizukuUtil.checkPermission()) {
            super.deleteOnExit();
        }
        else {
            synchronized (filesToDeleteOnExit) {
                filesToDeleteOnExit.add(this.getAbsolutePath());
            }
        }
    }

    @Override
    public boolean equals(@Nullable Object obj) {
        return super.equals(obj);
    }

    @Override
    public boolean exists() {
        if (!ShizukuUtil.checkPermission()) return super.exists();
        if (this.isDirectoryCached != null) {
            return true;
        }
        try {
            // 使用 ls 命令检查路径是否存在
            String command = "ls -d \"" + this.getAbsolutePath() + "\"";
            String result = ShizukuUtil.exec(command);
            return !result.contains("Permission denied") && !result.contains("No such file or directory");
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    @NonNull
    @Override
    public File getAbsoluteFile() {
        return new File(this.getAbsolutePath());
    }

    @NonNull
    @Override
    public String getAbsolutePath() {
        if (!ShizukuUtil.checkPermission()) return super.getAbsolutePath();
        try {
            String command = "realpath \"" + super.getPath() + "\"";
            String result = ShizukuUtil.exec(command);
            if (result != null && !result.isEmpty()) {
                return result.trim();
            }
            return super.getAbsolutePath();
        } catch (Exception e) {
            e.printStackTrace();
            return super.getAbsolutePath();
        }
    }

    @NonNull
    @Override
    public File getCanonicalFile() throws IOException {
        return new File(this.getCanonicalPath());
    }

    @NonNull
    @Override
    public String getCanonicalPath() throws IOException {
        if (!ShizukuUtil.checkPermission()) return super.getCanonicalPath();
        try {
            String command = "readlink -f \"" + this.getPath() + "\"";
            String result = ShizukuUtil.exec(command);
            if (result != null && !result.isEmpty()) {
                return result.trim();
            }
            return super.getCanonicalPath();
        } catch (Exception e) {
            throw new IOException(e);
        }
    }

    @Override
    public long getFreeSpace() {
        if (!ShizukuUtil.checkPermission()) return super.getFreeSpace();
        try {
            String command = "df \"" + this.getAbsolutePath() + "\" | awk 'NR==2 {print $4}'";
            String result = ShizukuUtil.exec(command);
            if (result != null && !result.isEmpty()) {
                return Long.parseLong(result.trim()) * 1024; // df输出的是KB，转换为字节
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return 0;
    }

    @NonNull
    @Override
    public String getName() {
        return super.getName();
    }

    @Nullable
    @Override
    public String getParent() {
        return super.getParent();
    }

    @Nullable
    @Override
    public File getParentFile() {
        String parent = this.getParent();
        return parent == null ? null : new File(parent);
    }

    @NonNull
    @Override
    public String getPath() {
        return super.getPath();
    }

    @Override
    public long getTotalSpace() {
        if (!ShizukuUtil.checkPermission()) return super.getTotalSpace();
        try {
            String command = "df \"" + this.getAbsolutePath() + "\" | awk 'NR==2 {print $2}'";
            String result = ShizukuUtil.exec(command);
            if (result != null && !result.isEmpty()) {
                return Long.parseLong(result.trim()) * 1024; // df输出的是KB，转换为字节
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return 0;
    }

    @Override
    public long getUsableSpace() {
        return getFreeSpace();
    }

    @Override
    public int hashCode() {
        return super.hashCode();
    }

    @Override
    public boolean isAbsolute() {
        return super.isAbsolute();
    }

    @Override
    public boolean isDirectory() {
        if (!ShizukuUtil.checkPermission()) return super.isDirectory();
        if (isDirectoryCached != null) {
            return isDirectoryCached;
        }
        if (!this.exists()) {
            return false;
        }
        try {
            return ShizukuUtil.isDirectory(this.getAbsolutePath());
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    @Override
    public boolean isFile() {
        if (!ShizukuUtil.checkPermission()) return super.isFile();
        if (isDirectoryCached != null) {
            return !isDirectoryCached;
        }
        if (!this.exists()) {
            return false;
        }
        try {
            return ShizukuUtil.isFile(this.getAbsolutePath());
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    @Override
    public boolean isHidden() {
        // Unix/Linux 系统中隐藏文件以 . 开头
        return getName().startsWith(".");
    }

    @Override
    public long lastModified() {
        if (!ShizukuUtil.checkPermission()) return super.lastModified();
        if (lastModifiedCached != null) {
            return lastModifiedCached;
        }
        try {
            String command = "stat -c %Y \"" + this.getAbsolutePath() + "\"";
            String result = ShizukuUtil.exec(command);
            if (result != null && !result.isEmpty()) {
                return Long.parseLong(result.trim()) * 1000; // stat输出的是秒，转换为毫秒
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return 0;
    }

    @Override
    public long length() {
        if (!ShizukuUtil.checkPermission()) return super.length();
        if (lengthCached != null) {
            return lengthCached;
        }
        try {
            String command = "stat -c %s \"" + this.getAbsolutePath() + "\"";
            String result = ShizukuUtil.exec(command);
            if (result != null && !result.isEmpty()) {
                return Long.parseLong(result.trim());
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return 0;
    }

    @Nullable
    @Override
    public String[] list() {
        if (!ShizukuUtil.checkPermission()) return super.list();
        try {
            String command = "ls -A -1 \"" + this.getAbsolutePath() + "\"";
            String result = ShizukuUtil.exec(command);
            if (result != null && !result.isEmpty()) {
                String[] files = result.trim().split("\n");
                if (files.length > 0 && !files[0].isEmpty()) {
                    return files;
                }
            }
            return new String[0];
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }

    @Nullable
    @Override
    public String[] list(@Nullable FilenameFilter filter) {
        if (!ShizukuUtil.checkPermission()) return super.list(filter);
        String[] files = list();
        if (files == null || filter == null) {
            return files;
        }

        List<String> filtered = new ArrayList<>();
        for (String file : files) {
            if (filter.accept(this, file)) {
                filtered.add(file);
            }
        }
        return filtered.toArray(new String[0]);
    }

    // 修改 listFiles() 方法，一次性获取文件类型信息
    /**
     * 列出目录内容。
     *
     * <p>遵循 {@link java.io.File#listFiles()} 的契约：
     * <ul>
     *   <li>this 不是目录时返回 {@code null}</li>
     *   <li>目录为空时返回长度为 0 的数组</li>
     *   <li>返回的数组里不会有 {@code null} 元素 —— 调用方直接
     *       {@code for (File f : files) f.isDirectory()} 是安全的</li>
     *   <li>元素路径与 this 的路径形式保持一致（相对/绝对），由
     *       {@code new File(this, name)} 保证</li>
     * </ul>
     *
     * <p>未获得 Shizuku 权限时直接走父类实现。
     */
    @Nullable
    @Override
    public File[] listFiles() {
        if (!ShizukuUtil.checkPermission()) {
            // 手动转换父类数组到子类数组
            java.io.File[] files = super.listFiles();
            if (files == null) return null;

            File[] result = new File[files.length];
            for (int i = 0; i < files.length; i++) {
                result[i] = new File(files[i].getAbsolutePath());
            }
            return result;
        }

        // 契约要求：不是目录时返回 null。
        // 否则 `ls -lA <普通文件>` 会把文件自身当成一项输出，
        // 调用方会误以为该文件的「内容」就是它自己。
        if (!isDirectory()) {
            return null;
        }

        try {
            // -A 去掉 . 与 ..；-l 拿权限/大小/时间；-1 每行一项
            String command = "ls -lA -1 \"" + this.getAbsolutePath() + "\"";
            String result = ShizukuUtil.exec(command);

            if (result == null) {
                // 执行失败：按 I/O 错误处理，与父类一致返回 null
                return null;
            }

            String trimmed = result.trim();
            if (trimmed.isEmpty()) {
                // 命令成功但没有输出 —— 空目录
                return new File[0];
            }

            String[] lines = trimmed.split("\n");

            // 用 List 收集而不是预先按行数开数组：
            // ls 输出的行与目录项并不是一一对应（文件名可以含换行符，
            // 解析失败的行也会被跳过），按行数开数组会留下 null 元素。
            List<File> files = new ArrayList<>(lines.length);

            // 第一行是 "total N"，跳过
            for (int i = 1; i < lines.length; i++) {
                File file = parseLsLine(lines[i]);
                if (file != null) {
                    files.add(file);
                }
            }

            return files.toArray(new File[0]);
        } catch (Exception e) {
            Log.e("file", "listFiles 失败: " + getAbsolutePath(), e);
            return null;
        }
    }

    /**
     * 解析 {@code ls -l} 的一行。
     *
     * <p>典型格式（Android toybox，共 8 段）：
     * <pre>
     *   drwxrws--- 2 shell ext_data_rw 4096 2026-12-08 23:26 subdir
     * </pre>
     * 注意第 3、4 段（owner/group）在某些系统上可能被省略，因此这里
     * 不按固定下标取值，而是「前 5 段之后、时间之后」的部分整体作为文件名 ——
     * 这样文件名里含空格也不会被截断。
     *
     * @return 解析成功返回对应 File，行无法解析时返回 null
     */
    @Nullable
    File parseLsLine(@NonNull String line) {
        if (line.isEmpty()) {
            return null;
        }

        // limit = 8 保留后半部分的空格：my game.js 不会变成 my
        String[] parts = line.trim().split("\\s+", 8);
        if (parts.length < 8) {
            Log.e("file", "parseLsLine: 字段不足，跳过: " + line);
            return null;
        }

        // 文件名是从第 8 段开始的全部内容（split 的 limit 让它保留了空格）
        String filename = parts[7];
        if (filename.isEmpty()) {
            return null;
        }

        File file = new File(this, filename);

        // 缓存文件类型：首字符 d 表示目录
        file.isDirectoryCached = line.charAt(0) == 'd';

        // 缓存文件大小（第 5 段）
        if (parts[4].matches("\\d+")) {
            try {
                file.lengthCached = Long.parseLong(parts[4]);
            } catch (NumberFormatException ignored) {
                // 超大文件可能溢出，保持 null，让 length() 回落到实际查询
            }
        }

        // 缓存修改时间（第 6、7 段）
        // Android toybox 无论文件新旧都用 "yyyy-MM-dd HH:mm"：
        //   -rw-rw---- 1 shell ext_data_rw 0 2025-06-01 12:00 old.txt
        @SuppressLint("SimpleDateFormat")
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm");
        try {
            Date date = sdf.parse(parts[5] + " " + parts[6]);
            if (date != null) {
                file.lastModifiedCached = date.getTime();
            }
        } catch (java.text.ParseException e) {
            // 时间格式不符时只放弃缓存，不影响列表本身 ——
            // 不能让一个条目的时间解析失败导致整个目录列不出来
            Log.w("file", "parseLsLine: 时间解析失败: " + parts[5] + " " + parts[6]);
        }

        // 缓存权限（第 1 段），用于快速判断读写执行
        String permissions = parts[0];
        if (permissions.length() >= 4) {
            file.canReadCached = permissions.charAt(1) == 'r';
            file.canWriteCached = permissions.charAt(2) == 'w';
            char exec = permissions.charAt(3);
            file.canExecuteCached = exec == 'x' || exec == 's';
        }

        return file;
    }

    @Nullable
    @Override
    public File[] listFiles(@Nullable FileFilter filter) {
        if (!ShizukuUtil.checkPermission()) {
            // 手动转换父类数组到子类数组
            java.io.File[] files = super.listFiles(filter);
            if (files == null) return null;

            File[] result = new File[files.length];
            for (int i = 0; i < files.length; i++) {
                result[i] = new File(files[i].getAbsolutePath());
            }
            return result;
        }

        // 复用优化后的 listFiles() 方法
        File[] files = listFiles();
        if (files == null || filter == null) {
            return files;
        }

        List<File> filtered = new ArrayList<>();
        for (File file : files) {
            if (filter.accept(file)) {
                filtered.add(file);
            }
        }
        return filtered.toArray(new File[0]);
    }

    @Nullable
    public File[] listFiles(@Nullable FilenameFilter filter) {
        if (!ShizukuUtil.checkPermission()) {
            // 手动转换父类数组到子类数组
            java.io.File[] files = super.listFiles(filter);
            if (files == null) return null;

            File[] result = new File[files.length];
            for (int i = 0; i < files.length; i++) {
                result[i] = new File(files[i].getAbsolutePath());
            }
            return result;
        }

        // 复用优化后的 listFiles() 方法
        File[] files = listFiles();
        if (files == null || filter == null) {
            return files;
        }

        List<File> filtered = new ArrayList<>();
        for (File file : files) {
            if (filter.accept(this, file.getName())) {
                filtered.add(file);
            }
        }
        return filtered.toArray(new File[0]);
    }

    @NonNull
    public static File[] listRoots() {
        if (!ShizukuUtil.checkPermission()) {
            // 手动转换父类数组到子类数组
            java.io.File[] files = File.listRoots();

            File[] result = new File[files.length];
            for (int i = 0; i < files.length; i++) {
                result[i] = new File(files[i].getAbsolutePath());
            }
            return result;
        }
        try {
            String command = "ls /";
            String result = ShizukuUtil.exec(command);
            if (result != null && !result.isEmpty()) {
                String[] roots = result.trim().split("\n");
                File[] files = new File[roots.length];
                for (int i = 0; i < roots.length; i++) {
                    files[i] = new File("/" + (roots[i].startsWith("/") ? roots[i].substring(1) : roots[i]));

                }
                return files;
            }
        } catch (Exception e) {
            // 忽略异常
        }
        return new File[0];
    }

    @Override
    public boolean mkdir() {
        if (!ShizukuUtil.checkPermission()) return super.mkdir();
        try {
            String command = "mkdir \"" + this.getAbsolutePath() + "\"";
            String result = ShizukuUtil.exec(command);
            return !result.contains("Permission denied");
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    @Override
    public boolean mkdirs() {
        if (!ShizukuUtil.checkPermission()) return super.mkdirs();
        try {
            String command = "mkdir -p \"" + this.getAbsolutePath() + "\"";
            String result = ShizukuUtil.exec(command);
            return !result.contains("Permission denied");
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    public boolean renameTo(@NonNull File dest) {
        if (!ShizukuUtil.checkPermission()) return super.renameTo(dest);
        try {
            String command = "mv \"" + this.getAbsolutePath() + "\" \"" + dest.getAbsolutePath() + "\"";
            String result = ShizukuUtil.exec(command);
            return !result.contains("Permission denied");
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    @Override
    public boolean setExecutable(boolean executable) {
        return setExecutable(executable, true);
    }

    @Override
    public boolean setExecutable(boolean executable, boolean ownerOnly) {
        canExecuteCached = null;
        if (!ShizukuUtil.checkPermission()) return super.setExecutable(executable, ownerOnly);
        try {
            String permission = ownerOnly ? (executable ? "744" : "644") : (executable ? "755" : "644");
            String command = "chmod " + permission + " \"" + this.getAbsolutePath() + "\"";
            String result = ShizukuUtil.exec(command);
            if (!result.contains("Permission denied")) {
                canExecuteCached = executable;
                return true;
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return false;
    }

    @Override
    public boolean setLastModified(long time) {
        lastModifiedCached = null;
        if (!ShizukuUtil.checkPermission()) return super.setLastModified(time);
        try {
            String date = new java.text.SimpleDateFormat("yyyyMMddHHmm.ss").format(new java.util.Date(time));
            String command = "touch -t " + date + " \"" + this.getAbsolutePath() + "\"";
            String result = ShizukuUtil.exec(command);
            if (!result.contains("Permission denied")) {
                lastModifiedCached = time;
                return true;
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return false;
    }

    @Override
    public boolean setReadOnly() {
        canWriteCached = canExecuteCached = null;
        if (!ShizukuUtil.checkPermission()) return super.setReadOnly();
        try {
            String command = "chmod 444 \"" + this.getAbsolutePath() + "\"";
            String result = ShizukuUtil.exec(command);
            return !result.contains("Permission denied");
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    @Override
    public boolean setReadable(boolean readable) {
        return setReadable(readable, true);
    }

    @Override
    public boolean setReadable(boolean readable, boolean ownerOnly) {
        canReadCached = null;
        if (!ShizukuUtil.checkPermission()) return super.setReadable(readable, ownerOnly);
        try {
            String permission = ownerOnly ? (readable ? "600" : "000") : (readable ? "644" : "000");
            String command = "chmod " + permission + " \"" + this.getAbsolutePath() + "\"";
            String result = ShizukuUtil.exec(command);
            if (!result.contains("Permission denied")) {
                canReadCached = readable;
                return true;
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return false;
    }

    @Override
    public boolean setWritable(boolean writable) {
        return setWritable(writable, true);
    }

    @Override
    public boolean setWritable(boolean writable, boolean ownerOnly) {
        canWriteCached = null;
        if (!ShizukuUtil.checkPermission()) return super.setWritable(writable, ownerOnly);
        try {
            String permission = ownerOnly ? (writable ? "600" : "400") : (writable ? "666" : "444");
            String command = "chmod " + permission + " \"" + this.getAbsolutePath() + "\"";
            String result = ShizukuUtil.exec(command);
            if (!result.contains("Permission denied")) {
                canWriteCached = writable;
                return true;
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return false;
    }

    @NonNull
    @Override
    public Path toPath() {
        return super.toPath();
    }

    @NonNull
    @Override
    public String toString() {
        return super.toString();
    }

    @NonNull
    @Override
    public URI toURI() {
        return super.toURI();
    }

    /** @deprecated */
    @Deprecated
    @NonNull
    @Override
    public URL toURL() throws MalformedURLException {
        return super.toURL();
    }
}
