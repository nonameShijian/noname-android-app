package com.widget.noname.theme;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.alibaba.fastjson.JSONObject;

import org.junit.Test;

/**
 * {@link ThemeSpec} 的解析规则测试。
 *
 * <p>这些规则决定了「主题包写错时界面长什么样」，所以覆盖得比功能代码更细：
 * 缺字段、引用断裂、循环引用、色值格式非法，都必须安静地回退到 null，
 * 交给 {@link ThemeResolver} 用默认值兜底，而不是抛异常。
 *
 * <p>运行：{@code gradlew :FunctionLibrary:testDebugUnitTest --tests '*ThemeSpecTest' }
 */
public class ThemeSpecTest {

    // ------------------------------------------------------------ 色值格式

    @Test
    public void parseColor_acceptsAllHexLengths() {
        assertEquals(0xFFFF0000, (int) ThemeSpec.parseColor("#FF0000"));
        assertEquals(0xFF00FF00, (int) ThemeSpec.parseColor("#0F0"));
        assertEquals(0x80FF0000, (int) ThemeSpec.parseColor("#80FF0000"));
        // #ARGB 的 A 是「不透明度」：#8FFF -> ARGB 整数 0x88FFFFFF
        assertEquals(0x88FFFFFF, (int) ThemeSpec.parseColor("#8FFF"));
    }

    @Test
    public void parseColor_rejectsGarbage() {
        assertNull(ThemeSpec.parseColor("#GGGGGG"));
        assertNull(ThemeSpec.parseColor("#12345"));
        assertNull(ThemeSpec.parseColor("rgb(1,2,3)"));
        assertNull(ThemeSpec.parseColor(""));
    }

    // ------------------------------------------------------------ 基本解析

    @Test
    public void parse_readsColorsDimensTypographyImages() {
        ThemeSpec spec = ThemeSpec.parse("{\n" +
                "  \"name\": \"暗夜\",\n" +
                "  \"version\": \"2.0\",\n" +
                "  \"minAppVersion\": 103001,\n" +
                "  \"colors\": { \"primary\": \"#4A90D9\", \"on_primary\": \"#FFFFFF\" },\n" +
                "  \"dimens\": { \"corner_radius\": 12 },\n" +
                "  \"typography\": { \"font_file\": \"fonts/xxx.ttf\", \"title_size\": 18 },\n" +
                "  \"images\": { \"background\": \"images/background.png\" },\n" +
                "  \"sounds\": { \"click\": \"sounds/click.ogg\" },\n" +
                "  \"preview\": [\"preview/0.jpg\", \"preview/1.jpg\"]\n" +
                "}");

        assertEquals("暗夜", spec.getName());
        assertEquals("2.0", spec.getVersion());
        assertEquals(103001L, spec.getMinAppVersion());
        assertEquals(Integer.valueOf(0xFF4A90D9), spec.color("primary"));
        assertEquals(Float.valueOf(12f), spec.dimen("corner_radius"));
        assertEquals("fonts/xxx.ttf", spec.fontFile());
        assertEquals("images/background.png", spec.image("background"));
        assertEquals("sounds/click.ogg", spec.sound("click"));
        assertEquals(2, spec.getPreviews().size());
        assertFalse(spec.isEmpty());
    }

    @Test
    public void parse_dimenAcceptsStringNumbersAndNestedGroups() {
        ThemeSpec spec = ThemeSpec.parse("{\"dimens\":{\"corner_radius\":\"12\",\"controls\":{\"height\":48},\"bad\":\"abc\"}}");
        assertEquals(Float.valueOf(12f), spec.dimen("corner_radius"));
        assertEquals(Float.valueOf(48f), spec.dimen("controls.height"));
        assertNull(spec.dimen("bad"));
    }

    // ------------------------------------------------------------ 引用解析

    @Test
    public void color_resolvesReferences() {
        ThemeSpec spec = ThemeSpec.parse("{\"colors\":{\"primary\":\"#4A90D9\",\"alias\":\"@primary\"}}");
        assertEquals(Integer.valueOf(0xFF4A90D9), spec.color("alias"));
    }

    @Test
    public void color_breaksOnCycleWithoutStackOverflow() {
        ThemeSpec spec = ThemeSpec.parse("{\"colors\":{\"a\":\"@b\",\"b\":\"@a\"}}");
        assertNull(spec.color("a"));
        assertNull(spec.color("b"));
    }

    @Test
    public void color_danglingReferenceReturnsNull() {
        ThemeSpec spec = ThemeSpec.parse("{\"colors\":{\"a\":\"@nowhere\"}}");
        assertNull(spec.color("a"));
    }

    @Test
    public void colorValue_acceptsLiteralReferenceAndPlainKey() {
        ThemeSpec spec = ThemeSpec.parse("{\"colors\":{\"primary\":\"#4A90D9\"}}");
        assertEquals(Integer.valueOf(0xFF4A90D9), spec.colorValue("@primary"));
        assertEquals(Integer.valueOf(0xFF4A90D9), spec.colorValue("primary"));
        assertEquals(Integer.valueOf(0xFF333333), spec.colorValue("#333333"));
        assertNull(spec.colorValue(null));
    }

    // ------------------------------------------------------------ 组件

    @Test
    public void component_resolvesColorAndDimenShortcuts() {
        ThemeSpec spec = ThemeSpec.parse("{\n" +
                "  \"colors\": { \"primary\": \"#4A90D9\", \"surface\": \"#252525\" },\n" +
                "  \"dimens\": { \"corner_radius\": 12 },\n" +
                "  \"components\": {\n" +
                "    \"button\": { \"bg\": \"@primary\", \"corner\": 8 },\n" +
                "    \"card\":   { \"bg\": \"@surface\", \"corner\": \"@corner_radius\" }\n" +
                "  }\n" +
                "}");

        assertEquals(Integer.valueOf(0xFF4A90D9), spec.componentColor("button", "bg"));
        assertEquals(Float.valueOf(8f), spec.componentDimen("button", "corner"));
        assertEquals(Integer.valueOf(0xFF252525), spec.componentColor("card", "bg"));
        // 组件里的 "corner": "@corner_radius" 要能一路解析到 dimens
        assertEquals(Float.valueOf(12f), spec.componentDimen("card", "corner"));
        // 未声明的组件 / 属性安静返回 null
        assertNull(spec.componentColor("switch", "on"));
        assertNull(spec.component("button", "missing"));
    }

    // ------------------------------------------------------------ 容错

    @Test
    public void parse_invalidJsonFallsBackToEmpty() {
        ThemeSpec spec = ThemeSpec.parse("{ this is not json");
        assertTrue(spec.isEmpty());
        assertNull(spec.color("primary"));
    }

    @Test
    public void parse_nullOrBlankFallsBackToEmpty() {
        assertTrue(ThemeSpec.parse((String) null).isEmpty());
        assertTrue(ThemeSpec.parse("   ").isEmpty());
        assertTrue(ThemeSpec.parse((JSONObject) null).isEmpty());
    }

    @Test
    public void parse_missingSectionsAreFine() {
        // 只有 name 的极简主题：其余取值全部交给 fallback
        ThemeSpec spec = ThemeSpec.parse("{\"name\":\"极简\"}");
        assertEquals("极简", spec.getName());
        assertNull(spec.color("primary"));
        assertNull(spec.dimen("corner_radius"));
        assertNull(spec.fontFile());
        assertNull(spec.image("background"));
        assertTrue(spec.getPreviews().isEmpty());
    }

    @Test
    public void empty_specIsSafeToQuery() {
        ThemeSpec spec = ThemeSpec.empty();
        assertTrue(spec.isEmpty());
        assertNull(spec.color("primary"));
        assertNull(spec.dimenValue("@anything"));
        assertNull(spec.componentDimen("button", "corner"));
    }
}
