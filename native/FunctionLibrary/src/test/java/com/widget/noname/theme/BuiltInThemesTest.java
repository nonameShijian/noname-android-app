package com.widget.noname.theme;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

/**
 * 内置主题判定 + 主题命名规则。
 *
 * <p>这两块决定「哪些主题能改」和「新主题叫什么」。前者是硬约束
 * （内置主题在正式版里不可修改），后者出错会让用户看到两个同名主题。
 */
public class BuiltInThemesTest {

    // -------------------------------------------------------- 内置主题

    @Test
    public void allFourShippedThemesAreBuiltIn() {
        assertTrue(BuiltInThemes.isBuiltIn("默认主题"));
        assertTrue(BuiltInThemes.isBuiltIn("原版主题"));
        assertTrue(BuiltInThemes.isBuiltIn("小无主题"));
        assertTrue(BuiltInThemes.isBuiltIn("教主主题"));
    }

    @Test
    public void builtInThemesAreNotEditable() {
        for (String name : BuiltInThemes.names()) {
            assertFalse("内置主题不允许编辑: " + name, BuiltInThemes.isEditable(name));
        }
    }

    @Test
    public void userThemesAreEditable() {
        assertTrue(BuiltInThemes.isEditable("我的主题"));
        assertTrue(BuiltInThemes.isEditable("默认主题 副本"));
    }

    @Test
    public void nullAndEmptyAreNotEditable() {
        assertFalse(BuiltInThemes.isEditable(null));
        assertFalse(BuiltInThemes.isEditable(""));
        assertFalse(BuiltInThemes.isBuiltIn(null));
    }

    @Test
    public void builtInListIsExposed() {
        assertEquals(4, BuiltInThemes.names().size());
    }

    // ---------------------------------------------------------- 名字校验

    @Test
    public void normalNameIsValid() {
        assertNull(ThemeNaming.invalidReason("我的暗色主题"));
    }

    @Test
    public void emptyNameIsRejected() {
        assertNotNull(ThemeNaming.invalidReason(""));
        assertNotNull(ThemeNaming.invalidReason("   "));
        assertNotNull(ThemeNaming.invalidReason(null));
    }

    @Test
    public void pathSeparatorsAreRejected() {
        // 名字就是目录名，带斜杠会写到 theme_package 之外
        assertNotNull(ThemeNaming.invalidReason("../逃出"));
        assertNotNull(ThemeNaming.invalidReason("a/b"));
        assertNotNull(ThemeNaming.invalidReason("a\\b"));
    }

    @Test
    public void dotPrefixIsRejected() {
        // 以点开头会和 .user_customized 这类标记文件混淆
        assertNotNull(ThemeNaming.invalidReason(".hidden"));
        assertNotNull(ThemeNaming.invalidReason(".."));
        assertNotNull(ThemeNaming.invalidReason("."));
    }

    @Test
    public void illegalFileCharsAreRejected() {
        for (String bad : new String[]{"a:b", "a*b", "a?b", "a\"b", "a<b", "a>b", "a|b"}) {
            assertNotNull("应当拒绝: " + bad, ThemeNaming.invalidReason(bad));
        }
    }

    @Test
    public void tooLongNameIsRejected() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < ThemeNaming.MAX_LENGTH + 1; i++) {
            sb.append('x');
        }
        assertNotNull(ThemeNaming.invalidReason(sb.toString()));
    }

    @Test
    public void surroundingSpacesAreTrimmed() {
        assertNull(ThemeNaming.invalidReason("  正常名字  "));
        assertEquals("正常名字", ThemeNaming.sanitize("  正常名字  "));
    }

    // ------------------------------------------------------------ 去重

    @Test
    public void uniqueNameReturnsBaseWhenFree() {
        Set<String> existing = new HashSet<>();
        assertEquals("新主题", ThemeNaming.uniqueName("新主题", existing));
    }

    @Test
    public void uniqueNameAppendsNumberOnCollision() {
        Set<String> existing = new HashSet<>();
        existing.add("新主题");
        assertEquals("新主题 2", ThemeNaming.uniqueName("新主题", existing));

        existing.add("新主题 2");
        assertEquals("新主题 3", ThemeNaming.uniqueName("新主题", existing));
    }

    @Test
    public void copyNameUsesSourceName() {
        Set<String> existing = new HashSet<>();
        existing.add("默认主题");
        assertEquals("默认主题 副本", ThemeNaming.copyNameOf("默认主题", existing));
    }

    @Test
    public void copyNameIsUnique() {
        Set<String> existing = new HashSet<>();
        existing.add("默认主题");
        existing.add("默认主题 副本");
        assertEquals("默认主题 副本 2", ThemeNaming.copyNameOf("默认主题", existing));
    }

    // ---------------------------------------------------- manifest 改名

    @Test
    public void renameUpdatesManifestName() {
        String out = ThemeNaming.rename("{\"name\":\"默认主题\",\"colors\":{\"primary\":\"#123456\"}}",
                "我的主题");
        ThemeSpec spec = ThemeSpec.parse(out);
        assertEquals("我的主题", spec.getName());
        // 其它内容必须原样保留
        assertEquals(Integer.valueOf(0xFF123456), spec.color("primary"));
    }

    @Test
    public void renameKeepsDarkPalette() {
        String out = ThemeNaming.rename(
                "{\"name\":\"默认主题\",\"colors_dark\":{\"surface\":\"#1E1E1E\"}}", "副本");
        assertTrue(ThemeSpec.parse(out).hasDarkColors());
    }

    @Test
    public void renameToleratesMissingManifest() {
        // 源主题没有 manifest 或内容坏掉时，新主题至少要是可解析的
        ThemeSpec spec = ThemeSpec.parse(ThemeNaming.rename(null, "新主题"));
        assertEquals("新主题", spec.getName());
    }

    @Test
    public void renameToleratesBrokenJson() {
        ThemeSpec spec = ThemeSpec.parse(ThemeNaming.rename("{ 坏掉的", "新主题"));
        assertEquals("新主题", spec.getName());
    }
}
