package com.widget.noname.theme;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * 主题键的「声明了但没生效」清单。
 *
 * <p>背景：审计发现 manifest 里有相当一批键能被解析，但应用里没有任何代码
 * 读它们。编辑器如果把它们也列出来，用户改了看不到变化，只会以为是 bug ——
 * 这种问题极难自查，也很消耗信任。
 *
 * <p>所以这里把「暂不生效」的名单固定成常量，
 * <b>编辑器按这份名单渲染，README 按这份名单说明</b>。
 * 等某个键补上了使用点，把名字从这里移走，两侧自然就一致了。
 *
 * <p>注意这不是在「记录 bug」，而是把当前能力边界显式化：
 * 名单上的键照样能被解析、也不影响主题加载，只是暂时没有可见效果。
 */
public class UnsupportedThemeKeysTest {

    @Test
    public void typographyAndFontAreWired() {
        // 这几个已经接上了（字号只作用于主题详情页，字体是全局），不该再留在名单里
        assertFalse(ThemeKeys.TEMPORARILY_UNUSED.contains("title_size"));
        assertFalse(ThemeKeys.TEMPORARILY_UNUSED.contains("body_size"));
        assertFalse(ThemeKeys.TEMPORARILY_UNUSED.contains("button_size"));
        assertFalse(ThemeKeys.TEMPORARILY_UNUSED.contains("font_file"));
    }

    @Test
    public void statusColorsAreNowWired() {
        // 本轮补上了：success/warning/error 接到了 ThemedStyler.statusBanner，
        // divider_on_panel 接到了 TabLayout 底边，尺寸三项接到了 Shape 页。
        // 它们不该再留在「不生效」名单里。
        for (String key : new String[]{
                "divider_on_panel", "success", "warning", "error",
                "on_surface_disabled",
                "card_elevation", "spacing_unit", "icon_size"}) {
            assertFalse("键 " + key + " 已经接上使用点，应从名单移除",
                    ThemeKeys.TEMPORARILY_UNUSED.contains(key));
        }
    }

    @Test
    public void playerColorsStayOutOnPurpose() {
        // 播放器区域刻意不跟随主题：视频画面本身才是主体，
        // 主题把播放器染成奇怪的颜色反而更难看清。
        assertTrue(ThemeKeys.TEMPORARILY_UNUSED.contains("player_bar"));
        assertTrue(ThemeKeys.TEMPORARILY_UNUSED.contains("player_background"));
    }

    @Test
    public void coreColorsAreWired() {
        for (String key : new String[]{"primary", "on_primary", "background", "surface",
                "surface_panel", "on_surface", "on_surface_dim", "divider",
                "on_panel", "on_panel_dim"}) {
            assertFalse("核心颜色 " + key + " 必须已生效",
                    ThemeKeys.TEMPORARILY_UNUSED.contains(key));
        }
    }
}
