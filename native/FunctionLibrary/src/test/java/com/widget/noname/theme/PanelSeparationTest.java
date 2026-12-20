package com.widget.noname.theme;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * 弹窗背景与面板背景的「明暗分离」。
 *
 * <p>解决的场景：弹窗叠在半透明面板上，若两者颜色几乎一致，弹窗边界就看不出来，
 * 用户看到的是「一整块糊在一起」。{@link ContrastColors#separate} 把弹窗按
 * 面板的深/浅往反方向推开一点亮度。
 *
 * <p>这里直接用手算的 ARGB 字面量，不依赖 {@code android.graphics.Color}
 * （JVM 单测里 Android 类会返回默认值）。
 */
public class PanelSeparationTest {

    private static final int DARK_PANEL = 0xCC1E1E1E;
    private static final int LIGHT_PANEL = 0xCCFFFFFF;

    private static double lum(int c) {
        return ContrastColors.luminance(c);
    }

    private static int alpha(int c) {
        return (c >>> 24) & 0xFF;
    }

    @Test
    public void darkPanelGetsLighterDialog() {
        int dialog = ContrastColors.separate(DARK_PANEL, 0.12f);
        assertTrue("深色面板上的弹窗应当更亮", lum(dialog) > lum(DARK_PANEL));
    }

    @Test
    public void lightPanelGetsDarkerDialog() {
        int dialog = ContrastColors.separate(LIGHT_PANEL, 0.12f);
        assertTrue("浅色面板上的弹窗应当更暗", lum(dialog) < lum(LIGHT_PANEL));
    }

    @Test
    public void alphaIsPreserved() {
        int dialog = ContrastColors.separate(DARK_PANEL, 0.12f);
        assertEquals("半透明属性不能变，否则弹窗会挡住背景图",
                alpha(DARK_PANEL), alpha(dialog));
    }

    @Test
    public void defaultPanelActuallySeparatesFromDialog() {
        // 默认主题面板 #66000000 —— 弹窗必须和它看得出区别
        int panel = 0x66000000;
        int dialog = ContrastColors.separate(panel, 0.12f);
        assertNotEquals(panel, dialog);
        assertTrue("亮度应当被推开", Math.abs(lum(dialog) - lum(panel)) > 0.01);
    }

    @Test
    public void pureBlackStaysDistinguishable() {
        int dialog = ContrastColors.separate(0xFF000000, 0.12f);
        assertTrue("纯黑面板上弹窗必须提亮", lum(dialog) > 0.0);
    }

    @Test
    public void pureWhiteStaysDistinguishable() {
        int dialog = ContrastColors.separate(0xFFFFFFFF, 0.12f);
        assertTrue("纯白面板上弹窗必须压暗", lum(dialog) < 1.0);
    }

    @Test
    public void blackPanelDialogKeepsAlphaAndLifts() {
        int dialog = ContrastColors.separate(0x66000000, 0.12f);
        assertEquals(0x66, alpha(dialog));
        assertTrue(lum(dialog) > 0.0);
    }
}
