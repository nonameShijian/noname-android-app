package com.widget.noname.theme;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

import com.kongzue.dialogx.interfaces.DialogXStyle;

import org.junit.Test;

/**
 * {@link DialogStyleProxy} 的按钮顺序测试。
 *
 * <p>这里不依赖 DialogueContext：用一个假的 {@link DialogXStyle} 提供固定的
 * 按钮顺序，验证「horizontal 用原顺序 / vertical 反转」以及「不写 buttons 时
 * 完全不包装」。
 *
 * <p>顺序里的数字对应 {@link DialogXStyle} 的常量语义：
 * 1 = BUTTON_OK，2 = BUTTON_CANCEL，3 = BUTTON_OTHER，4 = SPACE，5 = SPLIT。
 */
public class DialogStyleProxyTest {

    private static final int OK = 1;
    private static final int CANCEL = 2;
    private static final int OTHER = 3;
    private static final int SPACE = 4;
    private static final int SPLIT = 5;

    /** 模拟 MaterialStyle：横排 {SPACE, SPACE, CANCEL, ...}、竖排 {OK, OTHER, CANCEL} */
    private static class FakeStyle extends DialogXStyle {
        private final int[] horizontal;
        private final int[] vertical;

        FakeStyle(int[] horizontal, int[] vertical) {
            this.horizontal = horizontal;
            this.vertical = vertical;
        }

        @Override
        public int[] horizontalButtonOrder() {
            return horizontal;
        }

        @Override
        public int[] verticalButtonOrder() {
            return vertical;
        }

        @Override
        public int layout(boolean light) {
            return light ? 100 : 200;
        }

        @Override
        public boolean tintButtonBackground() {
            return true;
        }
    }

    // ------------------------------------------------------------ 不包装

    @Test
    public void wrap_noButtons_returnsBaseUnchanged() {
        DialogXStyle base = new FakeStyle(new int[]{SPACE, SPACE, SPACE, CANCEL, OK},
                new int[]{OK, SPLIT, OTHER, SPLIT, CANCEL});
        assertSame(base, DialogStyleProxy.wrap(base, (String) null));
        assertSame(base, DialogStyleProxy.wrap(base, "unknown"));
        assertSame(base, DialogStyleProxy.wrap(base, (DialogStyleProxy.Buttons) null));
    }

    @Test
    public void parse_mapsKnownStrings() {
        assertEquals(DialogStyleProxy.Buttons.HORIZONTAL, DialogStyleProxy.parse("horizontal"));
        assertEquals(DialogStyleProxy.Buttons.VERTICAL, DialogStyleProxy.parse("vertical"));
        assertNull(DialogStyleProxy.parse("sideways"));
        assertNull(DialogStyleProxy.parse(null));
    }

    // ------------------------------------------------------------ 顺序

    @Test
    public void horizontal_keepsBaseHorizontalOrder() {
        int[] horizontal = {SPACE, SPACE, SPACE, CANCEL, OK};
        DialogXStyle proxy = DialogStyleProxy.wrap(
                new FakeStyle(horizontal, new int[]{OK, SPLIT, OTHER, SPLIT, CANCEL}),
                DialogStyleProxy.Buttons.HORIZONTAL);
        assertArrayEquals(horizontal, proxy.horizontalButtonOrder());
    }

    @Test
    public void vertical_reversesHorizontalOrder() {
        int[] horizontal = {SPACE, SPACE, SPACE, CANCEL, OK};
        DialogXStyle proxy = DialogStyleProxy.wrap(
                new FakeStyle(horizontal, new int[]{OK, SPLIT, OTHER, SPLIT, CANCEL}),
                DialogStyleProxy.Buttons.VERTICAL);
        // 反转后 OK 在最前面，SPACE 跟着走到末尾：阅读顺序和横排一致
        assertArrayEquals(new int[]{OK, CANCEL, SPACE, SPACE, SPACE}, proxy.horizontalButtonOrder());
        // 竖排顺序保持基底原样，不做二次反转
        assertArrayEquals(new int[]{OK, SPLIT, OTHER, SPLIT, CANCEL}, proxy.verticalButtonOrder());
    }

    @Test
    public void horizontal_reversesVerticalOrder() {
        int[] vertical = {OK, SPLIT, OTHER, SPLIT, CANCEL};
        DialogXStyle proxy = DialogStyleProxy.wrap(
                new FakeStyle(new int[]{SPACE, SPACE, SPACE, CANCEL, OK}, vertical),
                DialogStyleProxy.Buttons.HORIZONTAL);
        assertArrayEquals(new int[]{CANCEL, SPLIT, OTHER, SPLIT, OK}, proxy.verticalButtonOrder());
    }

    @Test
    public void reverse_nullStaysNull() {
        assertNull(DialogStyleProxy.reverse(null));
    }

    @Test
    public void wrap_nullOrderArraysDoNotCrash() {
        DialogXStyle proxy = DialogStyleProxy.wrap(
                new FakeStyle(null, null), DialogStyleProxy.Buttons.VERTICAL);
        assertNull(proxy.horizontalButtonOrder());
        assertNull(proxy.verticalButtonOrder());
    }

    // ------------------------------------------------------------ 其余方法委托

    @Test
    public void otherMethodsDelegateToBase() {
        FakeStyle base = new FakeStyle(new int[]{OK}, new int[]{OK});
        DialogStyleProxy proxy = (DialogStyleProxy)
                DialogStyleProxy.wrap(base, DialogStyleProxy.Buttons.VERTICAL);
        assertEquals(100, proxy.layout(true));
        assertEquals(200, proxy.layout(false));
        assertEquals(true, proxy.tintButtonBackground());
        assertSame(base, proxy.base());
        assertEquals(DialogStyleProxy.Buttons.VERTICAL, proxy.buttons());
    }
}
