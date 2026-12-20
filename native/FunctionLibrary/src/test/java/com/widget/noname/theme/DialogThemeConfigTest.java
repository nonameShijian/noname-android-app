package com.widget.noname.theme;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * {@link DialogThemeConfig} 的解析规则测试。
 *
 * <p>重点不是「解析得出来」，而是「主题写错时不算数」：未知的 buttons 值、
 * 坏掉的色值、断裂的 @引用，都应该变成 null，让 {@link DialogThemeResolver}
 * 保持预置样式原样，而不是把对话框改成一片透明或黑块。
 */
public class DialogThemeConfigTest {

    // ------------------------------------------------------------ 未声明

    @Test
    public void from_noDialogXSection_isNotDeclared() {
        DialogThemeConfig config = DialogThemeConfig.from(ThemeSpec.parse("{\"name\":\"极简\"}"));
        assertFalse(config.isDeclared());
        assertFalse(config.hasOverrides());
        assertNull(config.background());
        assertNull(config.radius());
        assertNull(config.baseStyle());
    }

    @Test
    public void from_nullSpec_isNotDeclared() {
        assertFalse(DialogThemeConfig.from(null).isDeclared());
        assertFalse(DialogThemeConfig.none().isDeclared());
    }

    // ------------------------------------------------------------ 基本解析

    @Test
    public void colors_resolveReferences_andDimensResolveToGlobal() {
        DialogThemeConfig config = DialogThemeConfig.from(ThemeSpec.parse("{\n" +
                "  \"colors\": { \"surface\": \"#252525\", \"on_surface\": \"#E0E0E0\", \"primary\": \"#4A90D9\" },\n" +
                "  \"dimens\": { \"corner_radius\": 12 },\n" +
                "  \"dialogx\": {\n" +
                "    \"baseStyle\": \"ios\",\n" +
                "    \"buttons\": \"vertical\",\n" +
                "    \"colors\": {\n" +
                "      \"background\": \"@surface\",\n" +
                "      \"text\":       \"@on_surface\",\n" +
                "      \"ok\":         \"@primary\",\n" +
                "      \"split\":      \"#333333\"\n" +
                "    },\n" +
                "    \"dimens\": { \"radius\": \"@corner_radius\", \"titleSize\": 17 }\n" +
                "  }\n" +
                "}"));

        assertTrue(config.isDeclared());
        assertTrue(config.hasOverrides());
        assertEquals("ios", config.baseStyle());
        assertEquals(DialogThemeConfig.BUTTONS_VERTICAL, config.buttons());
        assertEquals(Integer.valueOf(0xFF252525), config.background());
        assertEquals(Integer.valueOf(0xFFE0E0E0), config.text());
        assertEquals(Integer.valueOf(0xFF4A90D9), config.ok());
        assertEquals(Integer.valueOf(0xFF333333), config.split());
        // @corner_radius 要一路解析到全局 dimens
        assertEquals(Float.valueOf(12f), config.radius());
        assertEquals(Float.valueOf(17f), config.titleSize());
        // 没声明的键保持 null
        assertNull(config.title());
        assertNull(config.bodySize());
    }

    @Test
    public void baseStyle_isOnlyInformational() {
        // baseStyle 不改变 override 的解析结果，只描述「没覆盖时继承谁」
        DialogThemeConfig a = DialogThemeConfig.from(
                ThemeSpec.parse("{\"dialogx\":{\"baseStyle\":\"material\",\"colors\":{\"background\":\"#111111\"}}}"));
        DialogThemeConfig b = DialogThemeConfig.from(
                ThemeSpec.parse("{\"dialogx\":{\"baseStyle\":\"miui\",\"colors\":{\"background\":\"#111111\"}}}"));
        assertEquals(a.background(), b.background());
        assertEquals(Integer.valueOf(0xFF111111), a.background());
    }

    // ------------------------------------------------------------ 容错

    @Test
    public void buttons_unknownValueBecomesNull() {
        DialogThemeConfig config = DialogThemeConfig.from(
                ThemeSpec.parse("{\"dialogx\":{\"buttons\":\"sideways\"}}"));
        assertNull(config.buttons());
    }

    @Test
    public void colors_danglingReferenceIsIgnored() {
        DialogThemeConfig config = DialogThemeConfig.from(
                ThemeSpec.parse("{\"dialogx\":{\"colors\":{\"background\":\"@nope\"}}}"));
        // 引用断裂 -> null -> 不覆盖，保持预置样式
        assertNull(config.background());
        assertFalse(config.hasOverrides());
    }

    @Test
    public void colors_invalidHexIsIgnored() {
        DialogThemeConfig config = DialogThemeConfig.from(
                ThemeSpec.parse("{\"dialogx\":{\"colors\":{\"background\":\"#GGGGGG\",\"text\":\"#12345\"}}}"));
        assertNull(config.background());
        assertNull(config.text());
    }

    @Test
    public void dimens_nonNumericIsIgnored() {
        DialogThemeConfig config = DialogThemeConfig.from(
                ThemeSpec.parse("{\"dialogx\":{\"dimens\":{\"radius\":\"big\"}}}"));
        assertNull(config.radius());
    }

    @Test
    public void dialogXSectionEmpty_isTreatedAsNotDeclared() {
        DialogThemeConfig config = DialogThemeConfig.from(
                ThemeSpec.parse("{\"name\":\"x\",\"dialogx\":{}}"));
        assertFalse(config.isDeclared());
    }

    @Test
    public void dialogXSectionWithOnlyUnknownKeys_hasNoOverrides() {
        // 写错的键名不应产生任何效果，避免「以为生效了其实没有」之外的副作用
        DialogThemeConfig config = DialogThemeConfig.from(
                ThemeSpec.parse("{\"dialogx\":{\"colour\":\"#000000\"}}"));
        assertTrue(config.isDeclared());
        assertFalse(config.hasOverrides());
    }

    @Test
    public void knownColorKeys_isStable() {
        assertTrue(DialogThemeConfig.knownColorKeys().containsKey(DialogThemeConfig.COLOR_BACKGROUND));
        assertEquals(9, DialogThemeConfig.knownColorKeys().size());
    }
}
