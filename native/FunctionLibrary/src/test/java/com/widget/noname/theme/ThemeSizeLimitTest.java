package com.widget.noname.theme;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * 主题包体积约束。
 *
 * <p>背景：主题包会把资源整份复制进应用私有目录。内置主题最大 7MB，
 * 用户自己做主题时很容易塞进几十 MB 的图或视频 —— 那会让启动解压变慢、
 * 占存储、分享也传不出去。
 *
 * <p>规则是「分级」的：超 {@link ThemeSizeLimit#WARN_BYTES} 给提示但放行，
 * 超 {@link ThemeSizeLimit#MAX_BYTES} 才拒绝。一刀切会把合理的大主题挡外面。
 */
public class ThemeSizeLimitTest {

    private static final long MB = 1024L * 1024;

    @Test
    public void normalThemePasses() {
        // 内置默认主题约 7MB
        assertNull(ThemeSizeLimit.checkTotal(7 * MB));
        assertFalse(ThemeSizeLimit.shouldWarn(7 * MB));
    }

    @Test
    public void bigButAcceptableThemeOnlyWarns() {
        long size = 30 * MB; // 超过 25MB 警告线，但低于 60MB 上限
        assertNull("只是偏大，不该拒绝", ThemeSizeLimit.checkTotal(size));
        assertTrue("应该给出偏大提示", ThemeSizeLimit.shouldWarn(size));
    }

    @Test
    public void oversizedThemeIsRejected() {
        assertNotNull("超过上限必须拒绝", ThemeSizeLimit.checkTotal(80 * MB));
    }

    @Test
    public void exactlyAtLimitIsAccepted() {
        // 边界：等于上限算通过（用户视角更容易理解「不超过」）
        assertNull(ThemeSizeLimit.checkTotal(ThemeSizeLimit.MAX_BYTES));
        assertFalse(ThemeSizeLimit.shouldWarn(ThemeSizeLimit.MAX_BYTES));
    }

    @Test
    public void singleFileLimit() {
        assertNull(ThemeSizeLimit.checkSingleFile("bg.jpg", 2 * MB));
        assertNotNull("单文件过大要拒绝", ThemeSizeLimit.checkSingleFile("bg.jpg", 25 * MB));
    }

    @Test
    public void formatIsReadable() {
        // 提示信息里直接拼给用户看，格式要正常
        assertEquals("0 B", ThemeSizeLimit.format(0));
        assertEquals("1 B", ThemeSizeLimit.format(1));
        assertTrue(ThemeSizeLimit.format(1536).contains("KB"));
        assertTrue(ThemeSizeLimit.format(7 * MB).contains("MB"));
        assertTrue(ThemeSizeLimit.format(2L * 1024 * MB).contains("GB"));
    }

    @Test
    public void rejectionMessageMentionsNumbers() {
        String msg = ThemeSizeLimit.checkTotal(80 * MB);
        assertNotNull(msg);
        // 提示里要带上「多大」和「上限多少」，否则用户不知道要清什么
        assertTrue("提示应包含实际大小", msg.contains("MB"));
        assertTrue("提示应给出建议", msg.contains("上限"));
    }

    @Test
    public void directorySizeOfMissingDirIsZero() {
        assertEquals(0, ThemeSizeLimit.directorySize(null));
        assertEquals(0, ThemeSizeLimit.directorySize(new java.io.File("/definitely/not/here")));
    }
}
