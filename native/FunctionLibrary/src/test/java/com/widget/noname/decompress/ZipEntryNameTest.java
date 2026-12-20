package com.widget.noname.decompress;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/**
 * zip 条目名分隔符归一化。
 *
 * <p>这是个「看起来无所谓、但会让 Windows 用户完全无法导入主题」的点：
 * zip 规范要求分隔符是 {@code /}，而 Windows 资源管理器、PowerShell
 * {@code Compress-Archive} 写的是反斜杠。不归一化时，多级匹配条件
 * （形如 <code>*&#47;assets/images/background/0.jpg</code>）永远命中不了，
 * 用户只看到「无法确认压缩包类型」。
 *
 * <p>⚠️ 注释里不要直接写 {@code *&#47;}，它会提前闭合注释块。
 */
public class ZipEntryNameTest {

    @Test
    public void backslashBecomesSlash() {
        assertEquals("assets/images/background/0.jpg",
                BaseEngine.normalizeZipEntryName("assets\\images\\background\\0.jpg"));
    }

    @Test
    public void directoryEntryBackslashBecomesSlash() {
        assertEquals("assets/images/",
                BaseEngine.normalizeZipEntryName("assets\\images\\"));
    }

    @Test
    public void forwardSlashIsUntouched() {
        assertEquals("assets/images/background/0.jpg",
                BaseEngine.normalizeZipEntryName("assets/images/background/0.jpg"));
    }

    @Test
    public void rootFileIsUntouched() {
        assertEquals("manifest.json", BaseEngine.normalizeZipEntryName("manifest.json"));
    }

    @Test
    public void mixedSeparatorsAreNormalized() {
        assertEquals("a/b/c/d.txt", BaseEngine.normalizeZipEntryName("a\\b/c\\d.txt"));
    }

    @Test
    public void nullIsSafe() {
        assertNull(BaseEngine.normalizeZipEntryName(null));
    }

    @Test
    public void emptyIsSafe() {
        assertEquals("", BaseEngine.normalizeZipEntryName(""));
    }
}
