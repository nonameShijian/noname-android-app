package com.widget.noname.theme;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * {@link ContrastColors} 的对比度推导测试。
 *
 * <p>这里的东西不在屏幕上直接可见，但决定了「浅色主题下联机日志还看不看得清」，
 * 所以按规则逐条钉住。
 *
 * <p>注意：{@code ColorUtils.colorToHSL} 是 Android 实现（AWT 的 Color.RGBtoHSB
 * 语义不同），JVM 单测里 {@code returnDefaultValues} 会让它返回 0。
 * 因此这里只测不依赖 ColorUtils 的部分：亮度、对比度、readableText。
 */
public class ContrastColorsTest {

    private static final int BLACK = 0xFF000000;
    private static final int WHITE = 0xFFFFFFFF;

    // ------------------------------------------------------------ 基础计算

    @Test
    public void luminance_isZeroForBlackAndOneForWhite() {
        assertEquals(0.0, ContrastColors.luminance(BLACK), 1e-9);
        assertEquals(1.0, ContrastColors.luminance(WHITE), 1e-9);
    }

    @Test
    public void contrast_blackOnWhiteIs21() {
        assertEquals(21.0, ContrastColors.contrast(BLACK, WHITE), 0.01);
    }

    @Test
    public void contrast_isSymmetric() {
        int gray = 0xFF767676;
        assertEquals(ContrastColors.contrast(gray, WHITE),
                ContrastColors.contrast(WHITE, gray), 1e-9);
    }

    @Test
    public void contrast_sameColorIsOne() {
        assertEquals(1.0, ContrastColors.contrast(0xFF3F77AD, 0xFF3F77AD), 1e-9);
    }

    // ------------------------------------------------------------ 文字色

    @Test
    public void readableText_onDarkBackground_usesThemeLightText() {
        int bg = 0xFF1A1A1A;
        int light = 0xFFE0E0E0;
        int darkText = 0xFF333333;
        // 深色背景 + 主题的浅色正文：直接用主题色
        assertEquals(light, ContrastColors.readableText(bg, light, darkText));
    }

    @Test
    public void readableText_onLightBackground_usesThemeDarkText() {
        int bg = 0xFFF5F5F5;
        int light = 0xFFE0E0E0;   // 浅色正文在浅背景上读不清
        int darkText = 0xFF333333;
        assertEquals(darkText, ContrastColors.readableText(bg, light, darkText));
    }

    @Test
    public void readableText_fallsBackToMonoWhenThemeColorsTooClose() {
        int bg = 0xFF1A1A1A;
        int lowContrast = 0xFF2A2A2A; // 和背景几乎一样
        int result = ContrastColors.readableText(bg, lowContrast, lowContrast);
        assertEquals(WHITE, result);
    }

    @Test
    public void readableText_lightBackgroundWithBadDarkText_fallsBackToBlack() {
        int bg = 0xFFF0F0F0;
        int lowContrast = 0xFFE8E8E8;
        assertEquals(BLACK, ContrastColors.readableText(bg, lowContrast, lowContrast));
    }

    @Test
    public void readableText_resultAlwaysMeetsAa() {
        int[] backgrounds = {0xFF000000, 0xFF1A1A1A, 0xFF3F77AD, 0xFF808080,
                0xFFE0E0E0, 0xFFFFFFFF};
        int[] candidates = {0xFF000000, 0xFFFFFFFF, 0xFFE0E0E0, 0xFF333333};
        for (int bg : backgrounds) {
            for (int a : candidates) {
                for (int b : candidates) {
                    int picked = ContrastColors.readableText(bg, a, b);
                    assertTrue("背景 " + Integer.toHexString(bg)
                                    + " 选出的颜色对比度不足",
                            ContrastColors.contrast(picked, bg) >= ContrastColors.MIN_CONTRAST);
                }
            }
        }
    }

    // ------------------------------------------------------------ 阴影

    @Test
    public void needsShadow_whenBackgroundIsImage() {
        assertTrue(ContrastColors.needsShadow(WHITE, true));
        assertTrue(ContrastColors.needsShadow(0xFF1A1A1A, true));
        // 半透明面板下面透出的是用户背景图，由调用方声明为「不确定」
        assertTrue(ContrastColors.needsShadow(0x66000000, true));
    }

    @Test
    public void needsShadow_falseForKnownSolidBackground() {
        assertTrue(!ContrastColors.needsShadow(0xFFFFFFFF, false));
        assertTrue(!ContrastColors.needsShadow(0xFF1A1A1A, false));
    }
}
