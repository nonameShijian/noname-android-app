package com.widget.noname.theme;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * 主题元信息与文件名校验。
 *
 * <p>这些规则直接决定「用户填什么能存下来」，出错会让主题列表显示异常
 * 或者让文件被写到意外位置。
 */
public class ThemeMetaTest {

    // ------------------------------------------------------------ 描述

    @Test
    public void normalDescriptionIsValid() {
        assertNull(ThemeMeta.descriptionError("一个清爽的深色主题"));
        assertNull(ThemeMeta.descriptionError(""));
        assertNull(ThemeMeta.descriptionError(null));
    }

    @Test
    public void tooLongDescriptionIsRejected() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i <= ThemeMeta.MAX_DESCRIPTION; i++) {
            sb.append('字');
        }
        assertNotNull(ThemeMeta.descriptionError(sb.toString()));
    }

    // ------------------------------------------------------------ 作者

    @Test
    public void tooLongAuthorIsRejected() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i <= ThemeMeta.MAX_AUTHOR; i++) {
            sb.append('a');
        }
        assertNotNull(ThemeMeta.authorError(sb.toString()));
    }

    @Test
    public void normalAuthorIsValid() {
        assertNull(ThemeMeta.authorError("诗笺"));
    }

    // ---------------------------------------------------------- 版本号

    @Test
    public void semverIsValid() {
        assertNull(ThemeMeta.versionError("1.2.3"));
        assertNull(ThemeMeta.versionError("1.0"));
    }

    @Test
    public void prereleaseSuffixIsValid() {
        assertNull(ThemeMeta.versionError("2.0.0-beta1"));
        assertNull(ThemeMeta.versionError("1.0_rc+2"));
    }

    @Test
    public void emptyVersionIsAllowed() {
        assertNull(ThemeMeta.versionError(null));
        assertNull(ThemeMeta.versionError(""));
        assertNull(ThemeMeta.versionError("   "));
    }

    @Test
    public void versionWithSpacesIsRejected() {
        assertNotNull(ThemeMeta.versionError("1.0 beta"));
    }

    @Test
    public void versionWithChineseIsRejected() {
        assertNotNull(ThemeMeta.versionError("一版"));
    }

    @Test
    public void tooLongVersionIsRejected() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i <= ThemeMeta.MAX_VERSION; i++) {
            sb.append('1');
        }
        assertNotNull(ThemeMeta.versionError(sb.toString()));
    }

    @Test
    public void trimOrNullBehaves() {
        assertNull(ThemeMeta.trimOrNull(null));
        assertNull(ThemeMeta.trimOrNull("   "));
        assertEquals("abc", ThemeMeta.trimOrNull("  abc  "));
    }

    // -------------------------------------------------------- 文件名安全

    @Test
    public void fileNameStripsPath() {
        assertEquals("bg.png", ThemePackageStore.sanitizeFileName("/sdcard/DCIM/bg.png"));
        assertEquals("bg.png", ThemePackageStore.sanitizeFileName("C:\\x\\bg.png"));
    }

    @Test
    public void fileNameRejectsTraversal() {
        // 目录穿越必须被压平成普通文件名
        String out = ThemePackageStore.sanitizeFileName("../../etc/passwd");
        assertEquals("passwd", out);
    }

    @Test
    public void fileNameKeepsSafeChars() {
        assertEquals("my_theme-1.png", ThemePackageStore.sanitizeFileName("my_theme-1.png"));
    }

    @Test
    public void fileNameReplacesOddChars() {
        assertEquals("a_b_c.png", ThemePackageStore.sanitizeFileName("a b:c.png"));
    }

    @Test
    public void emptyFileNameGetsFallback() {
        assertEquals("file", ThemePackageStore.sanitizeFileName(""));
        assertEquals("file", ThemePackageStore.sanitizeFileName(".."));
    }

    // ------------------------------------------------------ 版本号比较

    @Test
    public void sameVersionComparesEqual() {
        assertEquals(0, ThemeMeta.compareVersion("1.3.1", "1.3.1"));
    }

    @Test
    public void newerVersionIsGreater() {
        assertTrue(ThemeMeta.compareVersion("1.3.2", "1.3.1") > 0);
        assertTrue(ThemeMeta.compareVersion("1.4", "1.3.9") > 0);
        assertTrue(ThemeMeta.compareVersion("2.0", "1.9.9") > 0);
    }

    @Test
    public void olderVersionIsLess() {
        assertTrue(ThemeMeta.compareVersion("1.3.0", "1.3.1") < 0);
        assertTrue(ThemeMeta.compareVersion("1.9", "2.0") < 0);
    }

    @Test
    public void missingSegmentsCountAsZero() {
        // 1.3 与 1.3.0 等价，否则作者少写一段会被误判成旧版本
        assertEquals(0, ThemeMeta.compareVersion("1.3", "1.3.0"));
        assertEquals(0, ThemeMeta.compareVersion("1", "1.0.0"));
    }

    @Test
    public void numericNotLexicalComparison() {
        // 字符串比较会让 1.10 < 1.9，必须按数字比
        assertTrue(ThemeMeta.compareVersion("1.10", "1.9") > 0);
    }

    @Test
    public void nullRequiredMeansNoLimit() {
        assertEquals(0, ThemeMeta.compareVersion(null, "1.3.1"));
        assertTrue(ThemeMeta.isAppVersionSufficient(null, "1.3.1"));
    }

    @Test
    public void sufficientCheckWorks() {
        assertTrue(ThemeMeta.isAppVersionSufficient("1.3.0", "1.3.1"));
        assertTrue(ThemeMeta.isAppVersionSufficient("1.3.1", "1.3.1"));
        assertTrue(!ThemeMeta.isAppVersionSufficient("1.4.0", "1.3.1"));
    }

    @Test
    public void nonNumericSegmentDoesNotCrash() {
        // 1.0-beta 这类写法要能比，不能抛异常
        ThemeMeta.compareVersion("1.0-beta", "1.0");
        ThemeMeta.compareVersion("1.0-beta", "1.0-alpha");
    }
}
