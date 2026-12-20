package com.widget.noname.theme;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/**
 * 颜色在「编辑 → 保存」往返中的保真性。
 *
 * <p>起因是一个真实 bug：面板色 {@code surface_panel} 默认是 {@code #66000000}
 * （半透明黑），用户拖动一次色条后变成了完全不透明的鲜艳色块，
 * 看起来像是「透明度丢了」。
 *
 * <p>根因有两层：
 * <ol>
 *   <li>色条取色时写死了饱和度 = 1，灰色（饱和度 0）被拉成高饱和彩色；</li>
 *   <li>编辑器没有透明度滑杆，用户根本改不了 alpha。</li>
 * </ol>
 *
 * <p>这里从「文本 → 颜色 → 文本」的往返上把保真性钉住，
 * 色条内部那部分由 {@code ColorSlider} 自己保证。
 */
public class ColorRoundTripTest {

    @Test
    public void translucentBlackKeepsAlpha() {
        // surface_panel 的默认值
        Integer parsed = ThemeSpec.parseColor("#66000000");
        assertEquals(Integer.valueOf(0x66000000), parsed);
        // 写回时 alpha 不能丢，也不能被省略成 #000000
        assertEquals("#66000000", ThemeManifestEditor.toHex(0x66000000));
    }

    @Test
    public void translucentPanelSurvivesRoundTrip() {
        for (String hex : new String[]{"#66000000", "#CC101010", "#B3FFFFFF", "#33000000"}) {
            Integer parsed = ThemeSpec.parseColor(hex);
            assertEquals("解析后又写回必须一致: " + hex, hex, ThemeManifestEditor.toHex(parsed));
        }
    }

    @Test
    public void opaqueColorOmitsAlpha() {
        // 不透明色写成 #RRGGBB，与手写 manifest 的习惯一致
        assertEquals("#EC0000", ThemeManifestEditor.toHex(0xFFEC0000));
    }

    @Test
    public void fullyTransparentKeepsAlpha() {
        // 完全透明不能被写成 #000000（那样会变成不透明黑）
        assertEquals("#00000000", ThemeManifestEditor.toHex(0x00000000));
    }

    @Test
    public void grayHasZeroSaturation() {
        // 灰阶色的饱和度必须是 0；色条若写死 s=1，这里的前提就不成立
        Integer gray = ThemeSpec.parseColor("#66000000");
        int r = (gray >> 16) & 0xFF;
        int g = (gray >> 8) & 0xFF;
        int b = gray & 0xFF;
        assertEquals("纯灰的 RGB 三分量应当相等", r, g);
        assertEquals(g, b);
    }
}
