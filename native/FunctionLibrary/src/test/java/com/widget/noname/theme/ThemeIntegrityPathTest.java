package com.widget.noname.theme;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/**
 * {@link ThemeIntegrity} 里「从清单路径取主题名」这条规则。
 *
 * <p>背景：{@code isIntact} 原来只要发现<b>任意一个</b>主题被定制过，
 * 就整体跳过校验。于是用户在「默认主题 副本」上改过一次之后，
 * 四个内置主题的版本更新被永久冻结 —— 新版 APK 里内置主题新增的文件
 * （比如后来的 assets/sounds）再也不会被释放出来，
 * 而且没有任何提示，只在「点了没声音」时才隐约察觉。
 *
 * <p>修法是把判定改成按主题逐个进行：先取清单路径的第一段当主题名，
 * 再单独判断这个主题是否被定制。这里直接测真实实现（通过反射），
 * 不复制一份规则 —— 复制出来的规则改了一边，另一边不会跟着变。
 */
public class ThemeIntegrityPathTest {

    @Test
    public void firstSegmentIsThemeName() throws Exception {
        assertEquals("默认主题", firstSegment("默认主题/assets/sounds/click.wav"));
        assertEquals("原版主题", firstSegment("原版主题/manifest.json"));
        assertEquals("默认主题 副本", firstSegment("默认主题 副本/preview/0.jpg"));
    }

    @Test
    public void themeNameWithSpacesAndChineseIsOneSegment() throws Exception {
        assertEquals("小无主题",
                firstSegment("小无主题/assets/images/background/0.jpg"));
    }

    @Test
    public void noSlashMeansNoThemeName() throws Exception {
        // 清单里不会出现这种条目，但取不到时必须安全返回 null，
        // 不能返回整串 —— 否则会被当成一个主题名去查定制标记
        assertNull(firstSegment("manifest.json"));
        assertNull(firstSegment(""));
    }

    private static String firstSegment(String relPath) throws Exception {
        java.lang.reflect.Method m = ThemeIntegrity.class
                .getDeclaredMethod("firstSegment", String.class);
        m.setAccessible(true);
        return (String) m.invoke(null, relPath);
    }
}
