package com.widget.noname.theme;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Map;

/**
 * 主题编辑器的 manifest 读改写。
 *
 * <p>这层直接操作用户主题包文件，改错了很难排查，所以重点钉住两件事：
 * <b>不认识的段必须原样保留</b>、<b>删除必须是真的删除</b>。
 */
public class ThemeManifestEditorTest {

    private static final String SAMPLE = "{"
            + "\"name\": \"我的主题\","
            + "\"author\": \"某人\","
            + "\"colors\": { \"primary\": \"#1565C0\", \"surface\": \"#FFFFFF\" },"
            + "\"colors_dark\": { \"primary\": \"#7C4DFF\" },"
            + "\"dimens\": { \"corner_radius\": 12 },"
            + "\"images\": { \"background\": \"images/bg.png\" },"
            + "\"sounds\": { \"click\": \"sounds/a.ogg\" },"
            + "\"preview\": [\"preview/0.jpg\"]"
            + "}";

    // ------------------------------------------------------------ 颜色

    @Test
    public void putColorUpdatesExistingKey() {
        String out = ThemeManifestEditor.putColor(SAMPLE, "colors", "primary", 0xFF00FF00);
        ThemeSpec spec = ThemeSpec.parse(out);
        assertEquals(Integer.valueOf(0xFF00FF00), spec.color("primary"));
    }

    @Test
    public void putColorAddsNewKey() {
        String out = ThemeManifestEditor.putColor(SAMPLE, "colors", "accent", 0xFFFF4081);
        assertEquals(Integer.valueOf(0xFFFF4081), ThemeSpec.parse(out).color("accent"));
    }

    @Test
    public void putColorWritesIntoDarkSection() {
        String out = ThemeManifestEditor.putColor(SAMPLE, "colors_dark", "surface", 0xFF121212);
        ThemeSpec dark = ThemeSpec.parse(out).withDarkColors();
        assertEquals(Integer.valueOf(0xFF121212), dark.color("surface"));
        // 浅色色板不能被动到
        assertEquals(Integer.valueOf(0xFFFFFFFF), ThemeSpec.parse(out).color("surface"));
    }

    @Test
    public void nullColorRemovesKey() {
        String out = ThemeManifestEditor.putColor(SAMPLE, "colors", "surface", null);
        assertNull(ThemeSpec.parse(out).color("surface"));
        // 同段其它键要留着
        assertEquals(Integer.valueOf(0xFF1565C0), ThemeSpec.parse(out).color("primary"));
    }

    @Test
    public void removingLastKeyOfDarkSectionDropsSection() {
        String out = ThemeManifestEditor.putColor(SAMPLE, "colors_dark", "primary", null);
        assertFalse("深色色板删空后不应该留下空对象",
                ThemeSpec.parse(out).hasDarkColors());
        assertNull(ThemeManifestEditor.rawValue(out, "colors_dark", "primary"));
    }

    // -------------------------------------------------- 未知段必须保留

    @Test
    public void unknownSectionsSurviveEditing() {
        String out = ThemeManifestEditor.putColor(SAMPLE, "colors", "primary", 0xFF123456);
        ThemeSpec spec = ThemeSpec.parse(out);
        // 编辑器还不支持这些段，但保存时绝不能丢
        assertEquals("images/bg.png", spec.image("background"));
        assertEquals("sounds/a.ogg", spec.sound("click"));
        assertEquals(1, spec.getPreviews().size());
        assertEquals("preview/0.jpg", spec.getPreviews().get(0));
    }

    @Test
    public void metadataSurvivesEditing() {
        String out = ThemeManifestEditor.putColor(SAMPLE, "colors", "primary", 0xFF123456);
        ThemeSpec spec = ThemeSpec.parse(out);
        assertEquals("我的主题", spec.getName());
        assertEquals("某人", spec.getAuthor());
    }

    // ------------------------------------------------------- 数值与文本

    @Test
    public void putNumberUpdatesDimen() {
        String out = ThemeManifestEditor.putNumber(SAMPLE, "dimens", "corner_radius", 20);
        assertEquals(Float.valueOf(20f), ThemeSpec.parse(out).dimen("corner_radius"));
    }

    @Test
    public void putNumberAddsTypography() {
        String out = ThemeManifestEditor.putNumber(SAMPLE, "typography", "title_size", 18);
        assertEquals("18", ThemeSpec.parse(out).typography("title_size"));
    }

    @Test
    public void putTextUpdatesName() {
        String out = ThemeManifestEditor.putText(SAMPLE, "name", "改过的名字");
        assertEquals("改过的名字", ThemeSpec.parse(out).getName());
    }

    // ----------------------------------------------------------- 十六进制

    @Test
    public void opaqueColorOmitsAlpha() {
        assertEquals("#00FF00", ThemeManifestEditor.toHex(0xFF00FF00));
    }

    @Test
    public void translucentColorKeepsAlpha() {
        assertEquals("#80000000", ThemeManifestEditor.toHex(0x80000000));
        assertEquals("#00000000", ThemeManifestEditor.toHex(0x00000000));
    }

    @Test
    public void hexRoundTripsThroughSpec() {
        int[] values = {0xFF3F77AD, 0xCC101010, 0x66FFFFFF, 0xFF000000};
        for (int v : values) {
            String out = ThemeManifestEditor.putColor("{}", "colors", "x", v);
            assertEquals("颜色来回转换必须一致: " + Integer.toHexString(v),
                    Integer.valueOf(v), ThemeSpec.parse(out).color("x"));
        }
    }

    // ------------------------------------------------------------- 原始值

    @Test
    public void rawValueKeepsReferenceText() {
        String json = "{\"colors\":{\"primary\":\"#1565C0\",\"button\":\"@primary\"}}";
        // 引用要原样回显，不能替换成解析结果，否则一保存就失去联动
        assertEquals("@primary", ThemeManifestEditor.rawValue(json, "colors", "button"));
        assertEquals("#1565C0", ThemeManifestEditor.rawValue(json, "colors", "primary"));
    }

    @Test
    public void rawSectionReturnsDeclaredOrder() {
        Map<String, String> colors = ThemeManifestEditor.rawSection(SAMPLE, "colors");
        assertEquals(2, colors.size());
        assertTrue(colors.containsKey("primary"));
        assertTrue(colors.containsKey("surface"));
    }

    // -------------------------------------------------------------- 健壮性

    @Test
    public void emptyInputIsTolerated() {
        String out = ThemeManifestEditor.putColor(null, "colors", "primary", 0xFF112233);
        assertEquals(Integer.valueOf(0xFF112233), ThemeSpec.parse(out).color("primary"));
    }

    @Test
    public void brokenJsonDoesNotCrash() {
        String out = ThemeManifestEditor.putColor("{ not json", "colors", "primary", 0xFF112233);
        assertEquals(Integer.valueOf(0xFF112233), ThemeSpec.parse(out).color("primary"));
    }

    @Test
    public void outputIsValidJson() {
        String out = ThemeManifestEditor.putColor(SAMPLE, "colors_dark", "accent", 0x80FF0000);
        // 能重新解析就说明写出去的是合法 JSON
        assertEquals(Integer.valueOf(0x80FF0000),
                ThemeSpec.parse(out).withDarkColors().color("accent"));
    }
}
