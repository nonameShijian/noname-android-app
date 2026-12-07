package com.widget.noname.tutorial;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import android.view.View;

import com.kongzue.dialogx.dialogs.CustomDialog;

/**
 * 新手教程中的单个步骤。
 *
 * <p>一个教程由若干步骤顺序播放，步骤分两种：
 * <ul>
 *   <li>{@link Kind#MESSAGE} —— 普通消息对话框，支持 Markdown；</li>
 *   <li>{@link Kind#GUIDE} —— 高亮引导，聚光某个 View 并闪烁提示。</li>
 * </ul>
 *
 * <p>文案一律通过字符串资源 id 引用，以支持多语言；不要在 Java 里硬编码文案。
 */
public final class TutorialStep {

    public enum Kind {
        /** 普通消息对话框 */
        MESSAGE,
        /** 高亮引导：聚光并闪烁目标 View */
        GUIDE
    }

    private final Kind kind;

    // MESSAGE
    @StringRes
    private final int messageRes;
    private final boolean markdown;
    /** 对话框显示时的副作用（可为 null） */
    private final Runnable onShowAction;

    // GUIDE
    private final View guideTarget;
    private final CustomDialog.ALIGN align;
    private final int flashCount;
    @StringRes
    private final int guideTextRes;
    /** 引导时允许点击并转发到目标 View；为 null 表示不允许点击 */
    private final View guideClickThrough;

    private TutorialStep(Kind kind,
                         @StringRes int messageRes,
                         boolean markdown,
                         Runnable onShowAction,
                         @Nullable View guideTarget,
                         CustomDialog.ALIGN align,
                         int flashCount,
                         @StringRes int guideTextRes,
                         @Nullable View guideClickThrough) {
        this.kind = kind;
        this.messageRes = messageRes;
        this.markdown = markdown;
        this.onShowAction = onShowAction;
        this.guideTarget = guideTarget;
        this.align = align;
        this.flashCount = flashCount;
        this.guideTextRes = guideTextRes;
        this.guideClickThrough = guideClickThrough;
    }

    // ---------------- 工厂方法 ----------------

    /** 普通纯文本对话框 */
    @NonNull
    public static TutorialStep message(@StringRes int messageRes) {
        return new TutorialStep(Kind.MESSAGE, messageRes, false, null, null, null, 0, 0, null);
    }

    /** 普通纯文本对话框，显示时执行一次副作用 */
    @NonNull
    public static TutorialStep message(@StringRes int messageRes, @Nullable Runnable onShowAction) {
        return new TutorialStep(Kind.MESSAGE, messageRes, false, onShowAction, null, null, 0, 0, null);
    }

    /** 需要按 Markdown 渲染的对话框 */
    @NonNull
    public static TutorialStep markdown(@StringRes int messageRes) {
        return new TutorialStep(Kind.MESSAGE, messageRes, true, null, null, null, 0, 0, null);
    }

    /**
     * 高亮引导步骤。
     *
     * @param target     需要聚光的目标 View
     * @param flashCount 闪烁轮数
     */
    @NonNull
    public static TutorialStep guide(@NonNull View target, int flashCount) {
        return new TutorialStep(Kind.GUIDE, 0, false, null, target, CustomDialog.ALIGN.TOP_CENTER, flashCount, 0, null);
    }

    /**
     * 高亮引导，聚光区域可点击并转发到目标 View。
     *
     * @param target        需要聚光的目标 View
     * @param flashCount    闪烁轮数
     * @param clickThrough  点击聚光区域时触发其点击事件的目标（通常与 target 相同）
     */
    @NonNull
    public static TutorialStep guideClickable(@NonNull View target, int flashCount, @NonNull View clickThrough) {
        return new TutorialStep(Kind.GUIDE, 0, false, null, target, CustomDialog.ALIGN.TOP_CENTER, flashCount, 0, clickThrough);
    }

    /** 带对齐方式与说明文字的高亮引导 */
    @NonNull
    public static TutorialStep guide(@NonNull View target,
                                     @NonNull CustomDialog.ALIGN align,
                                     int flashCount,
                                     @StringRes int guideTextRes) {
        return new TutorialStep(Kind.GUIDE, 0, false, null, target, align, flashCount, guideTextRes, null);
    }

    // ---------------- 访问器 ----------------

    @NonNull
    public Kind getKind() {
        return kind;
    }

    @StringRes
    public int getMessageRes() {
        return messageRes;
    }

    public boolean isMarkdown() {
        return markdown;
    }

    @Nullable
    public Runnable getOnShowAction() {
        return onShowAction;
    }

    @Nullable
    public View getGuideTarget() {
        return guideTarget;
    }

    @NonNull
    public CustomDialog.ALIGN getAlign() {
        return align == null ? CustomDialog.ALIGN.TOP_CENTER : align;
    }

    public int getFlashCount() {
        return flashCount;
    }

    @StringRes
    public int getGuideTextRes() {
        return guideTextRes;
    }

    @Nullable
    public View getGuideClickThrough() {
        return guideClickThrough;
    }
}
