package com.widget.noname.tutorial;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 一个完整的新手教程：由一个字符串 key（见 {@code TutorialConstant}）标识，
 * 一个标题资源与若干步骤组成。
 *
 * <p>标题的惯例是「教程」+ 分隔符 + 页面路径，例如「教程——主页面」。
 * 页面路径通过 {@link #titleSuffixRes} 单独提供，由执行器负责拼接，
 * 这样公共的「教程」二字与分隔符只需在资源里维护一份。
 */
public final class Tutorial {

    @NonNull
    private final String key;

    @StringRes
    private final int titleSuffixRes;

    @NonNull
    private final List<TutorialStep> steps;

    private Tutorial(@NonNull String key, @StringRes int titleSuffixRes, @NonNull List<TutorialStep> steps) {
        this.key = key;
        this.titleSuffixRes = titleSuffixRes;
        this.steps = Collections.unmodifiableList(new ArrayList<>(steps));
    }

    @NonNull
    public static Builder builder(@NonNull String key, @StringRes int titleSuffixRes) {
        return new Builder(key, titleSuffixRes);
    }

    @NonNull
    public String getKey() {
        return key;
    }

    @StringRes
    public int getTitleSuffixRes() {
        return titleSuffixRes;
    }

    @NonNull
    public List<TutorialStep> getSteps() {
        return steps;
    }

    public static final class Builder {
        private final String key;
        private final int titleSuffixRes;
        private final List<TutorialStep> steps = new ArrayList<>();

        private Builder(@NonNull String key, @StringRes int titleSuffixRes) {
            this.key = key;
            this.titleSuffixRes = titleSuffixRes;
        }

        /** 普通纯文本对话框 */
        @NonNull
        public Builder message(@StringRes int messageRes) {
            steps.add(TutorialStep.message(messageRes));
            return this;
        }

        /** 普通纯文本对话框，显示时执行一次副作用 */
        @NonNull
        public Builder message(@StringRes int messageRes, @Nullable Runnable onShowAction) {
            steps.add(TutorialStep.message(messageRes, onShowAction));
            return this;
        }

        /** Markdown 对话框 */
        @NonNull
        public Builder markdown(@StringRes int messageRes) {
            steps.add(TutorialStep.markdown(messageRes));
            return this;
        }

        /** 高亮引导（默认 TOP_CENTER + 2 轮闪烁） */
        @NonNull
        public Builder guide(@NonNull android.view.View target) {
            steps.add(TutorialStep.guide(target, 2));
            return this;
        }

        /** 高亮引导（指定闪烁轮数） */
        @NonNull
        public Builder guide(@NonNull android.view.View target, int flashCount) {
            steps.add(TutorialStep.guide(target, flashCount));
            return this;
        }

        /** 高亮引导，聚光区域可点击并转发到目标 View */
        @NonNull
        public Builder guideClickable(@NonNull android.view.View target, int flashCount) {
            steps.add(TutorialStep.guideClickable(target, flashCount, target));
            return this;
        }

        @NonNull
        public Builder add(@Nullable TutorialStep step) {
            if (step != null) {
                steps.add(step);
            }
            return this;
        }

        @NonNull
        public Tutorial build() {
            return new Tutorial(key, titleSuffixRes, steps);
        }
    }
}
