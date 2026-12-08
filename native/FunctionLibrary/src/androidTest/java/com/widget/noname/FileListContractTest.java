package com.widget.noname;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * 按 {@link java.io.File#listFiles()} 的标准契约验证 com.widget.noname.File。
 *
 * <p>这些用例同时作用于标准实现（未授权 Shizuku 时走父类）与
 * Shizuku 分支（通过 ls 解析），断言的是同一套契约。
 */
@RunWith(AndroidJUnit4.class)
public class FileListContractTest {

    private File dir;

    @Before
    public void setUp() throws IOException {
        Context ctx = InstrumentationRegistry.getInstrumentation().getTargetContext();
        // 用字符串路径构造：getCacheDir() 返回的是 java.io.File，
        // 不能直接传给 com.widget.noname.File 的 (File, String) 构造器
        dir = new File(ctx.getCacheDir().getAbsolutePath(), "list_contract_test");
        deleteRecursively(dir);
        assertTrue(dir.mkdirs());
    }

    @After
    public void tearDown() {
        deleteRecursively(dir);
    }

    private static void deleteRecursively(File f) {
        if (f == null || !f.exists()) return;
        File[] children = f.listFiles();
        if (children != null) {
            for (File c : children) deleteRecursively(c);
        }
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }

    private void write(String name, String content) throws IOException {
        try (FileOutputStream out = new FileOutputStream(new File(dir, name))) {
            out.write(content.getBytes("UTF-8"));
        }
    }

    /** 契约：目录为空时返回长度为 0 的数组（而不是 null）。 */
    @Test
    public void emptyDir_returnsEmptyArray() {
        File[] files = dir.listFiles();
        assertNotNull("空目录应返回空数组而非 null", files);
        assertEquals(0, files.length);
    }

    /** 契约：返回的数组里绝不能有 null 元素。 */
    @Test
    public void listFiles_containsNoNullElements() throws IOException {
        write("a.txt", "a");
        write("b.txt", "b");
        assertTrue(new File(dir, "sub").mkdirs());

        File[] files = dir.listFiles();
        assertNotNull(files);
        for (File f : files) {
            assertNotNull("listFiles() 返回了 null 元素", f);
        }
        assertEquals(3, files.length);
    }

    /** 契约：文件名中的空格必须完整保留，不能被截断。 */
    @Test
    public void filenameWithSpaces_preserved() throws IOException {
        write("my game.js", "x");

        File[] files = dir.listFiles();
        assertNotNull(files);
        assertEquals(1, files.length);
        assertEquals("my game.js", files[0].getName());
    }

    /** 契约：对普通文件调用 listFiles() 返回 null。 */
    @Test
    public void listFilesOnRegularFile_returnsNull() throws IOException {
        write("plain.txt", "x");
        File file = new File(dir, "plain.txt");
        assertTrue(file.isFile());

        assertNull("对非目录调用 listFiles() 应返回 null", file.listFiles());
    }

    /** 契约：元素是 new File(this, name)，与父目录拼接正确。 */
    @Test
    public void entries_areChildrenOfThis() throws IOException {
        write("child.txt", "x");

        File[] files = dir.listFiles();
        assertNotNull(files);
        assertEquals(1, files.length);
        assertEquals(new File(dir, "child.txt").getAbsolutePath(),
                files[0].getAbsolutePath());
    }

    /** 契约：listFiles() 与标准实现列出的是同一批名字。 */
    @Test
    public void matchesStandardImplementation() throws IOException {
        write("a.txt", "a");
        write("with space.txt", "b");
        assertTrue(new File(dir, "sub").mkdirs());

        File[] ours = dir.listFiles();
        java.io.File[] std = ListStandard.listFiles(dir);

        assertNotNull(ours);
        assertNotNull(std);

        Set<String> oursNames = new HashSet<>();
        for (File f : ours) oursNames.add(f.getName());

        Set<String> stdNames = new HashSet<>();
        for (java.io.File f : std) stdNames.add(f.getName());

        assertEquals("与标准实现结果不一致: ours=" + oursNames + " std=" + stdNames,
                stdNames, oursNames);
    }

    /** 辅助：直接调用 java.io.File（而非子类）的 listFiles 作为参照。 */
    private static final class ListStandard {
        static java.io.File[] listFiles(File dir) {
            return new java.io.File(dir.getAbsolutePath()).listFiles();
        }
    }

    /** 契约：listFiles(FileFilter) 传 null 时等价于 listFiles()。 */
    @Test
    public void listFilesWithNullFilter_sameAsNoFilter() throws IOException {
        write("a.txt", "a");

        File[] noFilter = dir.listFiles();
        @SuppressWarnings("ConstantConditions")
        File[] nullFilter = dir.listFiles((java.io.FileFilter) null);

        assertNotNull(noFilter);
        assertNotNull(nullFilter);
        assertEquals(noFilter.length, nullFilter.length);
    }

    /** 契约：listFiles(FileFilter) 只返回被接受的条目，且不会收到 null。 */
    @Test
    public void listFilesWithFilter_neverReceivesNull() throws IOException {
        write("x.txt", "1");
        write("y.log", "2");

        final boolean[] sawNull = {false};
        File[] files = dir.listFiles(f -> {
            if (f == null) {
                sawNull[0] = true;
                return false;
            }
            return f.getName().endsWith(".txt");
        });

        assertNotNull(files);
        assertTrue("filter 收到了 null 元素", !sawNull[0]);
        assertEquals(1, files.length);
        assertEquals("x.txt", files[0].getName());
    }

    /** 直接打印一次实际列表，便于人工核对。 */
    @Test
    public void dumpListing() throws IOException {
        write("a.txt", "a");
        write("my game.js", "b");
        assertTrue(new File(dir, "sub").mkdirs());

        File[] files = dir.listFiles();
        System.out.println("[FILE-LIST-TEST] dir=" + dir.getAbsolutePath()
                + " entries=" + (files == null ? "null" : Arrays.toString(files)));
    }

    // ================= parseLsLine 单元验证 =================
    //
    // 模拟器上没有 Shizuku 权限，listFiles() 会走父类分支，
    // 覆盖不到 ls 输出解析。这里直接喂真实格式的 ls 行来验证解析逻辑。
    //
    // 注意：isDirectory() / length() / canRead() 等在无 Shizuku 权限时
    // 会直接走 super，忽略解析阶段写入的缓存字段。因此这里只断言
    // 「解析出来的路径部分」，属性缓存另用反射验证。

    /** Android toybox 的典型输出行。 */
    private static final String LINE_FILE =
            "-rw-rw---- 1 shell ext_data_rw    2 2026-12-08 23:26 a.txt";
    private static final String LINE_DIR =
            "drwxrws--- 2 shell ext_data_rw 4096 2026-12-08 23:26 subdir";
    private static final String LINE_WITH_SPACE =
            "-rw-rw---- 1 shell ext_data_rw    2 2026-12-08 23:26 my game.js";
    private static final String LINE_OLD_FILE =
            "-rw-rw---- 1 shell ext_data_rw    0 2025-06-01 12:00 old.txt";

    private static Boolean cachedIsDirectory(File f) throws Exception {
        java.lang.reflect.Field fld = File.class.getDeclaredField("isDirectoryCached");
        fld.setAccessible(true);
        return (Boolean) fld.get(f);
    }

    private static Long cachedLength(File f) throws Exception {
        java.lang.reflect.Field fld = File.class.getDeclaredField("lengthCached");
        fld.setAccessible(true);
        return (Long) fld.get(f);
    }

    private static Long cachedLastModified(File f) throws Exception {
        java.lang.reflect.Field fld = File.class.getDeclaredField("lastModifiedCached");
        fld.setAccessible(true);
        return (Long) fld.get(f);
    }

    /** 普通文件行：名字正确，类型/大小/权限缓存被设置。 */
    @Test
    public void parseLsLine_regularFile() throws Exception {
        File f = new File("/tmp/base").parseLsLine(LINE_FILE);
        assertNotNull(f);
        assertEquals("a.txt", f.getName());
        assertEquals(Boolean.FALSE, cachedIsDirectory(f));
        assertEquals(Long.valueOf(2L), cachedLength(f));
        assertNotNull("时间未解析", cachedLastModified(f));
    }

    /** 目录行：首字符 d 被识别成目录。 */
    @Test
    public void parseLsLine_directory() throws Exception {
        File f = new File("/tmp/base").parseLsLine(LINE_DIR);
        assertNotNull(f);
        assertEquals("subdir", f.getName());
        assertEquals(Boolean.TRUE, cachedIsDirectory(f));
        assertEquals(Long.valueOf(4096L), cachedLength(f));
    }

    /** 文件名含空格不能被截断 —— 这是原实现的主要 bug。 */
    @Test
    public void parseLsLine_filenameWithSpace() {
        File f = new File("/tmp/base").parseLsLine(LINE_WITH_SPACE);
        assertNotNull(f);
        assertEquals("my game.js", f.getName());
    }

    /** 半年前的文件时间同样是 yyyy-MM-dd HH:mm，且能被解析。 */
    @Test
    public void parseLsLine_oldFileTimestamp() throws Exception {
        File f = new File("/tmp/base").parseLsLine(LINE_OLD_FILE);
        assertNotNull(f);
        assertEquals("old.txt", f.getName());
        Long ts = cachedLastModified(f);
        assertNotNull("时间未被解析", ts);
        assertTrue("时间戳异常: " + ts, ts > 0);
    }

    /** 字段不足的行返回 null，而不是抛异常。 */
    @Test
    public void parseLsLine_invalidLine_returnsNull() {
        assertNull("只有文件名的行应被丢弃", new File("/tmp/base").parseLsLine("name.txt"));
        assertNull("空行应被丢弃", new File("/tmp/base").parseLsLine(""));
    }

    /** 父目录拼接正确：new File(this, name)。 */
    @Test
    public void parseLsLine_parentIsThis() {
        File f = new File("/tmp/base").parseLsLine(LINE_FILE);
        assertNotNull(f);
        assertEquals("/tmp/base/a.txt", f.getAbsolutePath());
    }
}
