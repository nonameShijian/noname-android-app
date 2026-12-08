package com.widget.noname.common.util;

import static com.kongzue.dialogx.dialogs.PopTip.tip;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.view.ViewTreeObserver;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.kongzue.dialogx.dialogs.GuideDialog;
import com.kongzue.dialogx.dialogs.MessageDialog;
import com.kongzue.dialogx.interfaces.OnDialogButtonClickListener;
import com.widget.noname.common.prism4j.GrammarLocatorDef;

import java.util.concurrent.atomic.AtomicBoolean;

import io.noties.markwon.Markwon;
import io.noties.markwon.ext.tables.TablePlugin;
import io.noties.markwon.html.HtmlPlugin;
import io.noties.markwon.image.glide.GlideImagesPlugin;
import io.noties.markwon.syntax.Prism4jThemeDefault;
import io.noties.markwon.syntax.SyntaxHighlightPlugin;
import io.noties.prism4j.Prism4j;

public class DialogXUtil {
    private static final String TAG = "DialogXUtil";

    /**
     * Markwon 实例缓存。
     *
     * <p>原先是在静态初始化块里用 {@code MyApplication.getContext()} 直接构建。
     * 但 MyApplication 在 FunctionLibrary 模块，而本类要下沉到 :Common，
     * 不能反向依赖。改为首次调用时按传入的 Context 惰性构建。
     *
     * <p>Markwon 内部持有 Application 级别的资源（Glide 图片加载器、表格插件等），
     * 构建一次即可全局复用，因此这里做单例缓存而不是每次新建。
     */
    private static volatile Markwon markwon = null;

    private static Markwon getMarkwon(Context context) {
        if (markwon == null) {
            synchronized (DialogXUtil.class) {
                if (markwon == null) {
                    Context appContext = context.getApplicationContext();
                    markwon = Markwon.builder(appContext)
                            // HTML
                            .usePlugin(HtmlPlugin.create())
                            // 图片
                            .usePlugin(GlideImagesPlugin.create(appContext))
                            // 代码高亮
                            .usePlugin(SyntaxHighlightPlugin.create(
                                    new Prism4j(new GrammarLocatorDef()), Prism4jThemeDefault.create()))
                            // 表格
                            .usePlugin(TablePlugin.create(appContext))
                            .build();
                }
            }
        }
        return markwon;
    }

    // GuideDialog闪烁动画方法，闪烁flashCount + 1次后消失。期间不可点击
    public static void startFlashingAnimation(@NonNull GuideDialog guideDialog, int flashCount) {
        View dialogView = guideDialog.getDialogView();
        if (dialogView == null) return;
        Handler handler = new Handler(Looper.getMainLooper());

        // 控制闪烁速度的参数
        final int SHOW_DURATION = 200;    // 显示持续时间（毫秒）
        final int HIDE_DURATION = 200;    // 隐藏持续时间（毫秒）
        final int INTERVAL = 500;         // 显示和隐藏之间的间隔（毫秒）

        // 计算总时间：每个闪烁周期 = 显示 + 间隔 + 隐藏 + 间隔
        long totalDuration = flashCount * (SHOW_DURATION + INTERVAL + HIDE_DURATION + INTERVAL);

        ValueAnimator animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(totalDuration);

        // 用于跟踪状态
        final long[] phaseDuration = {SHOW_DURATION, INTERVAL, HIDE_DURATION, INTERVAL};

        animator.addUpdateListener(animation -> {
            float progress = animation.getAnimatedFraction();
            long elapsed = (long) (progress * totalDuration);

            // 计算当前处于哪个阶段
            long accumulated = 0;
            int currentFlash = 0;
            int currentPhase = 0;

            for (int i = 0; i < flashCount; i++) {
                for (int j = 0; j < 4; j++) {
                    if (elapsed < accumulated + phaseDuration[j]) {
                        currentFlash = i;
                        currentPhase = j;
                        break;
                    }
                    accumulated += phaseDuration[j];
                }
                if (currentPhase != 0) break;
            }

            // 根据阶段设置透明度
            switch (currentPhase) {
                case 0: // SHOW - 淡入
                    float showProgress = (float)(elapsed - accumulated) / SHOW_DURATION;
                    dialogView.setAlpha(showProgress);
                    break;
                case 1: // PAUSE_SHOW - 保持显示
                    dialogView.setAlpha(1f);
                    break;
                case 2: // HIDE - 淡出
                    float hideProgress = 1f - (float)(elapsed - accumulated) / HIDE_DURATION;
                    dialogView.setAlpha(hideProgress);
                    break;
                case 3: // PAUSE_HIDE - 保持隐藏
                    dialogView.setAlpha(0f);
                    break;
            }
        });

        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                // 闪烁结束后淡出关闭
                dialogView.animate()
                        .alpha(0f)
                        .setDuration(300)
                        .withEndAction(guideDialog::dismiss)
                        .start();
            }

            @Override
            public void onAnimationCancel(Animator animation) {
                handler.removeCallbacksAndMessages(null);
            }
        });

        // 延迟开始
        handler.postDelayed(animator::start, 800);

        guideDialog
                // 点击了原按钮
                .setOnStageLightPathClickListener((dialog, v) -> true)
                // 点击了外围遮罩
                .setOnBackgroundMaskClickListener((dialog, v) -> true)
                // 清理
                .onDismiss(dialog -> {
                    animator.cancel();
                    handler.removeCallbacksAndMessages(null);
                });
    }

    // GuideDialog闪烁动画方法，闪烁flashCount + 1次后消失。期间可点击按钮触发点击事件
    public static void startFlashingAnimation(@NonNull GuideDialog guideDialog, int flashCount, @NonNull View clickView) {
        View dialogView = guideDialog.getDialogView();
        if (dialogView == null) return;
        Handler handler = new Handler(Looper.getMainLooper());

        // 控制闪烁速度的参数
        final int SHOW_DURATION = 200;    // 显示持续时间（毫秒）
        final int HIDE_DURATION = 200;    // 隐藏持续时间（毫秒）
        final int INTERVAL = 500;         // 显示和隐藏之间的间隔（毫秒）

        // 计算总时间：每个闪烁周期 = 显示 + 间隔 + 隐藏 + 间隔
        long totalDuration = flashCount * (SHOW_DURATION + INTERVAL + HIDE_DURATION + INTERVAL);

        ValueAnimator animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(totalDuration);

        // 用于跟踪状态
        final long[] phaseDuration = {SHOW_DURATION, INTERVAL, HIDE_DURATION, INTERVAL};

        animator.addUpdateListener(animation -> {
            float progress = animation.getAnimatedFraction();
            long elapsed = (long) (progress * totalDuration);

            // 计算当前处于哪个阶段
            long accumulated = 0;
            int currentFlash = 0;
            int currentPhase = 0;

            for (int i = 0; i < flashCount; i++) {
                for (int j = 0; j < 4; j++) {
                    if (elapsed < accumulated + phaseDuration[j]) {
                        currentFlash = i;
                        currentPhase = j;
                        break;
                    }
                    accumulated += phaseDuration[j];
                }
                if (currentPhase != 0) break;
            }

            // 根据阶段设置透明度
            switch (currentPhase) {
                case 0: // SHOW - 淡入
                    float showProgress = (float)(elapsed - accumulated) / SHOW_DURATION;
                    dialogView.setAlpha(showProgress);
                    break;
                case 1: // PAUSE_SHOW - 保持显示
                    dialogView.setAlpha(1f);
                    break;
                case 2: // HIDE - 淡出
                    float hideProgress = 1f - (float)(elapsed - accumulated) / HIDE_DURATION;
                    dialogView.setAlpha(hideProgress);
                    break;
                case 3: // PAUSE_HIDE - 保持隐藏
                    dialogView.setAlpha(0f);
                    break;
            }
        });

        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                // 闪烁结束后淡出关闭
                dialogView.animate()
                        .alpha(0f)
                        .setDuration(300)
                        .withEndAction(guideDialog::dismiss)
                        .start();
            }

            @Override
            public void onAnimationCancel(Animator animation) {
                handler.removeCallbacksAndMessages(null);
            }
        });

        // 延迟开始
        handler.postDelayed(animator::start, 800);

        guideDialog
                // 点击了原按钮
                .setOnStageLightPathClickListener((dialog, v) -> {
                    clickView.callOnClick();
                    dialog.dismiss();
                    return true;
                })
                // 点击了外围遮罩
                .setOnBackgroundMaskClickListener((dialog, v) -> true)
                // 清理
                .onDismiss(dialog -> {
                    animator.cancel();
                    handler.removeCallbacksAndMessages(null);
                });
    }

    // MessageDialog设置显示Markdown
    public static void setupMarkdownForMessage(@NonNull MessageDialog dialog) {
        if (dialog.getDialogView() == null) {
            dialog.onShow(dialogX -> {
                TextView msgTextView = dialogX.getDialogView().findViewById(com.kongzue.dialogx.R.id.txt_dialog_tip);
                if (msgTextView != null) {
                    getMarkwon(msgTextView.getContext())
                            .setMarkdown(msgTextView, msgTextView.getText().toString());
                } else {
                    Log.e(TAG, "setupMarkdownForMessage: msgTextView is null");
                }
            });

        }
        else {
            TextView msgTextView = dialog.getDialogView().findViewById(com.kongzue.dialogx.R.id.txt_dialog_tip);
            if (msgTextView != null) {
                getMarkwon(msgTextView.getContext())
                        .setMarkdown(msgTextView, msgTextView.getText().toString());
            } else {
                Log.e(TAG, "setupMarkdownForMessage: msgTextView is null");
            }
        }
    }

    // 需要阅读完毕的MessageDialog
    //
    // notScrolledToBottomTipResId：未滚动到底部就点「同意」时弹出的提示文案。
    // 原先这里硬编码了 FunctionLibrary 的 R.string，导致本类无法下沉到 :Common。
    // 改为由调用方传入自己的字符串资源，:Common 不再依赖任何模块的具体资源。
    public static MessageDialog showReadRequiredDialog(
            int okTextRedId,
            @Nullable OnDialogButtonClickListener<MessageDialog> okListener,
            int cancelTextRedId,
            @Nullable OnDialogButtonClickListener<MessageDialog> cancelListener,
            int notScrolledToBottomTipResId
    ) {
        final boolean[] isScrolledToBottom = {false};
        final AtomicBoolean isLayoutComplete = new AtomicBoolean(false);
        return MessageDialog.build()
                .onShow(dialog -> {
                    ScrollView scrollView = (ScrollView) dialog.getDialogImpl().scrollView;
                    View contentView = scrollView.getChildAt(0);

                    // 使用ViewTreeObserver确保布局完成后再测量
                    contentView.getViewTreeObserver().addOnGlobalLayoutListener(
                            new ViewTreeObserver.OnGlobalLayoutListener() {
                                @Override
                                public void onGlobalLayout() {
                                    if (isLayoutComplete.get()) return;

                                    // 移除监听器避免重复执行
                                    contentView.getViewTreeObserver().removeOnGlobalLayoutListener(this);
                                    isLayoutComplete.set(true);

                                    boolean canScrollDown = scrollView.canScrollVertically(1);

                                    // 如果不需要滚动，直接标记为已滚动到底部
                                    if (!canScrollDown) {
                                        isScrolledToBottom[0] = true;
                                    }

                                    Log.e("TAG", "isScrolledToBottom: " + isScrolledToBottom[0]);
                                }
                            });

                    scrollView.setOnScrollChangeListener((v, scrollX, scrollY, oldScrollX, oldScrollY) -> {
                        // 判断是否滚动到底部
                        if (!isScrolledToBottom[0]) {
                            isScrolledToBottom[0] = contentView.getMeasuredHeight() == scrollY + scrollView.getHeight();
                        }
                    });
                })
                .setOkButton(okTextRedId, (baseDialog, view) -> {
                    if (!isScrolledToBottom[0]) {
                        tip(notScrolledToBottomTipResId).iconError().show();
                        return true;
                    }
                    else {
                        if (okListener != null) {
                            return okListener.onClick(baseDialog, view);
                        }
                        return false;
                    }
                })
                .setCancelButton(cancelTextRedId, (baseDialog, view) -> {
                    if (cancelListener != null) {
                        return cancelListener.onClick(baseDialog, view);
                    }
                    return false;
                });
    }
}
