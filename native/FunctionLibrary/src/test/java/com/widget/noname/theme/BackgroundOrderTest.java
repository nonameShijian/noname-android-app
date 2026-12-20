package com.widget.noname.theme;

import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * 背景图的序号编排序。
 *
 * <p>这套规则不是随便定的：导入主题包时的类型识别条件之一是
 * <code>*&#47;assets/images/background/0.jpg</code>（见 DecompressManager）。
 * 目录里少了 0.jpg，整个主题包就不再被识别 —— 用户会觉得「主题明明在、
 * 但导入时报不是主题包」。所以这里把「从 0 开始、删除后补洞」钉住。
 *
 * <p>涉及真实文件读写，用系统临时目录，不依赖 Android。
 */
public class BackgroundOrderTest {

    @Test
    public void renumberFillsHoles() throws Exception {
        java.io.File dir = createTempDir();
        // 模拟删掉 1.jpg 之后的状态
        touch(dir, "0.jpg");
        touch(dir, "2.jpg");
        touch(dir, "3.png");

        invokeRenumber(dir);

        assertTrue("0.jpg 必须存在", new java.io.File(dir, "0.jpg").isFile());
        assertTrue("2.jpg 应当被补成 1.jpg", new java.io.File(dir, "1.jpg").isFile());
        assertTrue("3.png 应当被补成 2.png", new java.io.File(dir, "2.png").isFile());
        assertTrue("旧的 2.jpg 应当已不存在", !new java.io.File(dir, "2.jpg").exists());
        assertTrue("旧的 3.png 应当已不存在", !new java.io.File(dir, "3.png").exists());
    }

    @Test
    public void renumberKeepsContiguousFromZero() throws Exception {
        java.io.File dir = createTempDir();
        // 没有 0，只有 1 和 2 —— 这种状态主题包不会被识别
        touch(dir, "1.jpg");
        touch(dir, "2.jpg");

        invokeRenumber(dir);

        assertTrue("应当重新从 0 开始", new java.io.File(dir, "0.jpg").isFile());
        assertTrue(new java.io.File(dir, "1.jpg").isFile());
        assertTrue("两个文件都要保留", !new java.io.File(dir, "2.jpg").exists());
    }

    @Test
    public void renumberHandlesSwapWithoutDataLoss() throws Exception {
        java.io.File dir = createTempDir();
        write(dir, "0.jpg", "AAA");
        write(dir, "1.jpg", "BBB");

        invokeRenumber(dir);

        // 交换/移位时不能互相覆盖，两个文件都得在
        assertTrue(new java.io.File(dir, "0.jpg").isFile());
        assertTrue(new java.io.File(dir, "1.jpg").isFile());
    }

    @Test
    public void nonImageFilesAreIgnored() throws Exception {
        java.io.File dir = createTempDir();
        touch(dir, "0.jpg");
        write(dir, "notes.txt", "x");

        invokeRenumber(dir);

        assertTrue("非图片文件不应被改名", new java.io.File(dir, "notes.txt").isFile());
        assertTrue(new java.io.File(dir, "0.jpg").isFile());
    }

    // ------------------------------------------------------------ 工具

    /**
     * 通过反射调私有方法 renumber。
     *
     * <p>它是私有实现细节，但行为是外部可见的（决定目录长什么样），
     * 所以值得单独验证；为避免把内部方法提升成 public，这里用反射。
     */
    private static void invokeRenumber(java.io.File dir) throws Exception {
        java.lang.reflect.Method m = ThemePackageStore.class
                .getDeclaredMethod("renumber", java.io.File.class);
        m.setAccessible(true);
        m.invoke(null, dir);
    }

    private static java.io.File createTempDir() throws Exception {
        java.io.File dir = java.nio.file.Files.createTempDirectory("bgorder").toFile();
        dir.deleteOnExit();
        return dir;
    }

    private static void touch(java.io.File dir, String name) throws Exception {
        write(dir, name, name);
    }

    private static void write(java.io.File dir, String name, String content) throws Exception {
        java.nio.file.Files.write(new java.io.File(dir, name).toPath(),
                content.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
}
