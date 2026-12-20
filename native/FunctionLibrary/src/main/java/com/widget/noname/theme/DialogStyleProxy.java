package com.widget.noname.theme;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.kongzue.dialogx.interfaces.DialogXStyle;

/**
 * 只在「按钮排列」上改动的样式代理。
 *
 * <h3>为什么需要它</h3>
 *
 * 主题包的 {@code dialogx.buttons} 想控制两个以上按钮时是并排还是堆叠。
 * DialogX 没有全局开关，按钮顺序与容器 orientation 都来自
 * {@link DialogXStyle#horizontalButtonOrder()} / {@link DialogXStyle#verticalButtonOrder()}：
 * {@code MessageDialog} 的 {@code DialogImpl.refreshView()} 里按这个顺序往按钮容器里加 View，
 * 数组里的 {@code SPACE} / {@code SPLIT} 决定要不要加间隔与分隔线。
 *
 * <p>于是 {@code horizontal} 直接用基底样式的原顺序；{@code vertical} 把基底顺序
 * <b>反转</b> —— 反转让同一组按钮在新方向上保持和原来一样的阅读顺序，
 * 同时 {@code SPACE} / {@code SPLIT} 仍然留在它们本来该在的位置。
 *
 * <h3>为什么只代理按钮顺序</h3>
 *
 * 除了这两个方法，其余全部原样委托给基底样式 {@link #base()}。颜色和字号不在这里 ——
 * 它们由 {@link DialogThemeResolver} 通过 {@code DialogX.*} 全局字段覆盖，
 * 两条路互不干扰：主题没写 {@code buttons} 时，本类根本不会被使用。
 */
public final class DialogStyleProxy extends DialogXStyle {

    /** 主题要求的按钮排列 */
    public enum Buttons {
        HORIZONTAL,
        VERTICAL
    }

    private final DialogXStyle base;
    private final Buttons buttons;
    private final int[] horizontalOrder;
    private final int[] verticalOrder;

    private DialogStyleProxy(@NonNull DialogXStyle base, @NonNull Buttons buttons) {
        this.base = base;
        this.buttons = buttons;
        int[] baseHorizontal = base.horizontalButtonOrder();
        int[] baseVertical = base.verticalButtonOrder();
        // 基底没给顺序（null 或空数组）时保持原样，不擅自造一个
        this.horizontalOrder = buttons == Buttons.VERTICAL ? reverse(baseHorizontal) : baseHorizontal;
        this.verticalOrder = buttons == Buttons.VERTICAL ? baseVertical : reverse(baseVertical);
    }

    /**
     * 包一层基底样式；{@code buttons} 为 null 时直接返回基底，不做任何包装。
     */
    @NonNull
    public static DialogXStyle wrap(@NonNull DialogXStyle base, @Nullable Buttons buttons) {
        if (buttons == null) {
            return base;
        }
        return new DialogStyleProxy(base, buttons);
    }

    @NonNull
    public static DialogXStyle wrap(@NonNull DialogXStyle base, @Nullable String buttons) {
        return wrap(base, parse(buttons));
    }

    @Nullable
    public static Buttons parse(@Nullable String buttons) {
        if (DialogThemeConfig.BUTTONS_HORIZONTAL.equals(buttons)) {
            return Buttons.HORIZONTAL;
        }
        if (DialogThemeConfig.BUTTONS_VERTICAL.equals(buttons)) {
            return Buttons.VERTICAL;
        }
        return null;
    }

    /**
     * 反转数组。整个数组反转（而不是只交换按钮位置）是为了让 SPACE / SPLIT
     * 跟着按钮一起走 —— 它们本来就是「两个按钮之间」的东西。
     */
    @Nullable
    static int[] reverse(@Nullable int[] source) {
        if (source == null) {
            return null;
        }
        int[] out = new int[source.length];
        for (int i = 0; i < source.length; i++) {
            out[i] = source[source.length - 1 - i];
        }
        return out;
    }

    // ------------------------------------------------------------ 被代理的方法

    @Override
    public int[] horizontalButtonOrder() {
        return horizontalOrder;
    }

    @Override
    public int[] verticalButtonOrder() {
        return verticalOrder;
    }

    // ------------------------------------------------------------ 原样委托

    public DialogXStyle base() {
        return base;
    }

    @NonNull
    public Buttons buttons() {
        return buttons;
    }

    @Override
    public int layout(boolean light) {
        return base.layout(light);
    }

    @Override
    public int enterAnimResId() {
        return base.enterAnimResId();
    }

    @Override
    public int exitAnimResId() {
        return base.exitAnimResId();
    }

    @Override
    public int splitWidthPx() {
        return base.splitWidthPx();
    }

    @Override
    public int splitColorRes(boolean light) {
        return base.splitColorRes(light);
    }

    @Override
    public BlurBackgroundSetting messageDialogBlurSettings() {
        return base.messageDialogBlurSettings();
    }

    @Override
    public HorizontalButtonRes overrideHorizontalButtonRes() {
        return base.overrideHorizontalButtonRes();
    }

    @Override
    public VerticalButtonRes overrideVerticalButtonRes() {
        return base.overrideVerticalButtonRes();
    }

    @Override
    public WaitTipRes overrideWaitTipRes() {
        return base.overrideWaitTipRes();
    }

    @Override
    public BottomDialogRes overrideBottomDialogRes() {
        return base.overrideBottomDialogRes();
    }

    @Override
    public PopTipSettings popTipSettings() {
        return base.popTipSettings();
    }

    @Override
    public PopNotificationSettings popNotificationSettings() {
        return base.popNotificationSettings();
    }

    @Override
    public PopMenuSettings popMenuSettings() {
        return base.popMenuSettings();
    }

    @Override
    public boolean tintButtonBackground() {
        return base.tintButtonBackground();
    }
}
