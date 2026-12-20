package com.widget.noname.theme;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * {@link ThemedStyler#darken} 的纯逻辑测试。
 *
 * <p>按下态颜色是从主色推导出来的，不需要主题再写一遍。这里只验证推导规则本身：
 * 各通道按比例压暗、alpha 保持不变、黑/白边界不溢出。
 */
public class ThemedStylerTest {

    @Test
    public void darken_reducesRgbAndKeepsAlpha() {
        // 0xFF4A90D9，压暗 25%
        int out = ThemedStyler.darken(0xFF4A90D9, 0.25f);
        assertEquals(0xFF, (out >>> 24) & 0xFF);
        assertEquals((int) (0x4A * 0.75f), (out >> 16) & 0xFF);
        assertEquals((int) (0x90 * 0.75f), (out >> 8) & 0xFF);
        assertEquals((int) (0xD9 * 0.75f), out & 0xFF);
    }

    @Test
    public void darken_preservesTransparentAlpha() {
        // 半透明主色压暗后仍然半透明
        int out = ThemedStyler.darken(0x80FFFFFF, 0.15f);
        assertEquals(0x80, (out >>> 24) & 0xFF);
    }

    @Test
    public void darken_blackStaysBlack() {
        assertEquals(0xFF000000, ThemedStyler.darken(0xFF000000, 0.15f));
    }

    @Test
    public void darken_zeroFactorIsIdentity() {
        assertEquals(0xFF4A90D9, ThemedStyler.darken(0xFF4A90D9, 0f));
    }

    @Test
    public void darken_oneFactorIsBlack() {
        assertEquals(0xFF000000, ThemedStyler.darken(0xFFFFFFFF, 1f));
    }

    @Test
    public void darken_neverExceedsChannels() {
        int out = ThemedStyler.darken(0xFFFFFFFF, 0.15f);
        assertTrue(((out >> 16) & 0xFF) <= 0xFF);
        assertEquals((int) (255 * 0.85f), (out >> 16) & 0xFF);
    }
}
