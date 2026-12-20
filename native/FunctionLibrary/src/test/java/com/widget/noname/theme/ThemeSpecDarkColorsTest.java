package com.widget.noname.theme;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * 主题包的浅色 / 深色双色板。
 *
 * <p>这部分决定「系统切夜间模式后，主题会不会自动变深」。
 * 合并规则是<b>逐键覆盖</b>：{@code colors_dark} 没写的键继续用 {@code colors}，
 * 这样主题作者只补需要变的那几个颜色，少写少错。
 */
public class ThemeSpecDarkColorsTest {

    private static final String TWO_PALETTES = "{"
            + "\"colors\": {"
            + "  \"primary\": \"#1565C0\","
            + "  \"surface\": \"#FFFFFF\","
            + "  \"on_surface\": \"#212121\""
            + "},"
            + "\"colors_dark\": {"
            + "  \"primary\": \"#7C4DFF\","
            + "  \"surface\": \"#1E1E1E\""
            + "}"
            + "}";

    @Test
    public void lightColorsAreUsedAsIs() {
        ThemeSpec spec = ThemeSpec.parse(TWO_PALETTES);
        assertEquals(Integer.valueOf(0xFF1565C0), spec.color("primary"));
        assertEquals(Integer.valueOf(0xFFFFFFFF), spec.color("surface"));
    }

    @Test
    public void darkColorsOverrideOnlyDeclaredKeys() {
        ThemeSpec dark = ThemeSpec.parse(TWO_PALETTES).withDarkColors();
        // 声明了的被覆盖
        assertEquals(Integer.valueOf(0xFF7C4DFF), dark.color("primary"));
        assertEquals(Integer.valueOf(0xFF1E1E1E), dark.color("surface"));
        // 没声明的沿用浅色 —— 这是「逐键覆盖」的关键
        assertEquals(Integer.valueOf(0xFF212121), dark.color("on_surface"));
    }

    @Test
    public void withDarkColorsDoesNotMutateOriginal() {
        ThemeSpec light = ThemeSpec.parse(TWO_PALETTES);
        ThemeSpec dark = light.withDarkColors();
        assertNotSame(light, dark);
        assertEquals("原对象必须保持浅色，两份色板要能同时缓存",
                Integer.valueOf(0xFFFFFFFF), light.color("surface"));
        assertEquals(Integer.valueOf(0xFF1E1E1E), dark.color("surface"));
    }

    @Test
    public void themeWithoutDarkPaletteIsUnchanged() {
        ThemeSpec spec = ThemeSpec.parse("{\"colors\":{\"surface\":\"#FFFFFF\"}}");
        assertFalse(spec.hasDarkColors());
        // 没有深色色板时应当返回自身，不做多余拷贝
        assertSame(spec, spec.withDarkColors());
    }

    @Test
    public void hasDarkColorsReflectsDeclaration() {
        assertTrue(ThemeSpec.parse(TWO_PALETTES).hasDarkColors());
        assertFalse(ThemeSpec.parse("{\"colors\":{\"surface\":\"#FFFFFF\"}}").hasDarkColors());
        assertFalse(ThemeSpec.empty().hasDarkColors());
    }

    @Test
    public void darkPaletteSupportsReferences() {
        String json = "{"
                + "\"colors\": { \"primary\": \"#1565C0\", \"surface\": \"#FFFFFF\" },"
                + "\"colors_dark\": { \"surface\": \"#1E1E1E\", \"on_surface\": \"#F0F0F0\" },"
                + "\"components\": { \"button\": { \"bg\": \"@primary\" } }"
                + "}";
        // 组件引用在合并后仍然可用
        ThemeSpec dark = ThemeSpec.parse(json).withDarkColors();
        assertEquals(Integer.valueOf(0xFF1565C0),
                dark.componentColor("button", "bg"));
    }

    @Test
    public void unknownKeyReturnsNullInBoth() {
        ThemeSpec dark = ThemeSpec.parse(TWO_PALETTES).withDarkColors();
        assertNull(dark.color("no_such_key"));
    }

    @Test
    public void emptySpecToleratesDarkMerge() {
        ThemeSpec empty = ThemeSpec.empty();
        assertSame(empty, empty.withDarkColors());
        assertNull(empty.color("surface"));
    }
}
