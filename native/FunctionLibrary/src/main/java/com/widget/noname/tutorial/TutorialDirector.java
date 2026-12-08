package com.widget.noname.tutorial;

import static com.kongzue.dialogx.dialogs.PopTip.tip;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.util.Log;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.kongzue.dialogx.DialogX;
import com.kongzue.dialogx.dialogs.GuideDialog;
import com.kongzue.dialogx.dialogs.MessageDialog;
import com.kongzue.dialogx.util.DialogListBuilder;
import com.widget.noname.common.util.FileConstant;
import com.widget.noname.function.functionlibrary.R;
import com.widget.noname.common.util.DialogXUtil;

import java.util.List;

/**
 * 教程的统一执行器。
 *
 * <p>把「判断是否已读 → 处理内测跳过 → 逐条播放步骤 → 标记已完成 → 触发回调」
 * 这条流程收敛到一处，各页面只需要声明 {@link Tutorial} 的内容。
 *
 * <p>教程完成状态保存在 {@code nonameyuri} SharedPreferences 中，
 * key 即 {@link Tutorial#getKey()}，保持与旧实现一致，避免升级后所有用户重新看到教程。
 */
public final class TutorialDirector {

    private static final String TAG = "TutorialDirector";

    /** 教程状态所在的 SharedPreferences 文件名 */
    public static final String PREFS_NAME = FileConstant.PREFS_NAME;

    /**
     * 教程内容版本号。
     *
     * <p>每次对教程内容做不兼容调整（精简、重排）时递增，
     * 旧版本的已读记录会自动失效，所有用户都会重新看一遍新版教程。
     * <p>实现方式是记录的 key 带上版本号，旧 key 自然被忽略。
     */
    public static final int TUTORIAL_VERSION = 2;

    private TutorialDirector() {
    }

    // ---------------- 状态读写 ----------------

    private static SharedPreferences prefs(@NonNull Context context) {
        return context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    /** 实际写入的 key：带版本号，版本升级后旧的已读记录自动失效 */
    @NonNull
    private static String versionedKey(@NonNull String key) {
        return key + "_v" + TUTORIAL_VERSION;
    }

    /** 该教程是否已经读完（当前版本） */
    public static boolean isCompleted(@NonNull Context context, @NonNull String key) {
        return prefs(context).getBoolean(versionedKey(key), false);
    }

    /** 标记为已读（当前版本） */
    public static void markCompleted(@NonNull Context context, @NonNull String key) {
        prefs(context).edit().putBoolean(versionedKey(key), true).apply();
    }

    /** 重置为未读（供设置页调用） */
    public static void reset(@NonNull Context context, @NonNull String key) {
        prefs(context).edit().putBoolean(versionedKey(key), false).apply();
    }

    // ---------------- 内测版判断 ----------------

    /**
     * 判断当前是否为内测版（版本号第三位大于 0）。
     *
     * <p>旧实现散落在各 {@code TutorialFragment} 子类里，这里统一一份。
     */
    public static boolean isBetaVersion(@NonNull Context context) {
        String versionName = null;
        try {
            versionName = context.getPackageManager()
                    .getPackageInfo(context.getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            Log.e(TAG, "获取版本号失败", e);
        }
        if (versionName == null || versionName.isEmpty()) {
            return false;
        }
        try {
            String[] parts = versionName.split("\\.");
            if (parts.length >= 3) {
                return Integer.parseInt(parts[2]) > 0;
            }
        } catch (NumberFormatException e) {
            Log.e(TAG, "解析版本号失败: " + versionName, e);
        }
        return false;
    }

    // ---------------- 构建对话框 ----------------

    /**
     * 把教程展开为 DialogX 的 {@link DialogListBuilder}。
     *
     * @param context      用于取字符串资源
     * @param tutorial     教程内容
     * @param onFinished   全部播放完毕后的回调，可为 null
     */
    @NonNull
    public static DialogListBuilder build(
            @NonNull Context context,
            @NonNull Tutorial tutorial,
            @Nullable Runnable onFinished) {

        DialogListBuilder builder = DialogX.showDialogList();

        final String key = tutorial.getKey();
        final String title = context.getString(R.string.tutorial_title)
                + context.getString(R.string.tutorial_title_separator)
                + context.getString(tutorial.getTitleSuffixRes());

        // 内测版允许跳过：追加一步「是否跳过」
        if (isBetaVersion(context)) {
            builder.add(
                    MessageDialog.build()
                            .setTitle(title)
                            .setMessage(context.getString(R.string.tutorial_beta_skip_confirm))
                            .setCancelable(false)
                            .setOkButton(android.R.string.ok, (dialog, v) -> {
                                // 跳过：清空后续步骤并直接标记完成
                                builder.clear();
                                markCompleted(context, key);
                                if (onFinished != null) {
                                    onFinished.run();
                                }
                                return false;
                            })
                            .setCancelButton(android.R.string.cancel)
            );
        }

        List<TutorialStep> steps = tutorial.getSteps();
        for (int i = 0; i < steps.size(); i++) {
            TutorialStep step = steps.get(i);
            final boolean isLast = (i == steps.size() - 1);

            if (step.getKind() == TutorialStep.Kind.GUIDE) {
                final int flashCount = step.getFlashCount();
                GuideDialog guideDialog = GuideDialog.build()
                        .baseView(step.getGuideTarget())
                        .setStageLightType(GuideDialog.STAGE_LIGHT_TYPE.RECTANGLE)
                        .setAlign(step.getAlign())
                        .onShow(dialog -> {
                            View clickThrough = step.getGuideClickThrough();
                            if (clickThrough != null) {
                                // 聚光区域可点击：把点击转发给目标控件并关闭引导
                                DialogXUtil.startFlashingAnimation((GuideDialog) dialog, flashCount, clickThrough);
                            } else {
                                DialogXUtil.startFlashingAnimation((GuideDialog) dialog, flashCount);
                            }
                        });
                builder.add(guideDialog);
                continue;
            }

            MessageDialog messageDialog = MessageDialog.build()
                    .setTitle(title)
                    .setMessage(step.getMessageRes())
                    .setCancelable(false)
                    .setOkButton(android.R.string.ok);

            if (step.isMarkdown()) {
                DialogXUtil.setupMarkdownForMessage(messageDialog);
            }

            final Runnable onShowAction = step.getOnShowAction();
            if (onShowAction != null) {
                messageDialog.onShow(dialog -> onShowAction.run());
            }

            if (isLast) {
                // 最后一步消失时标记完成、弹出轻提示并回调
                messageDialog.onDismiss(dialog -> {
                    markCompleted(context, key);
                    tip(R.string.tutorial_finished).show();
                    if (onFinished != null) {
                        onFinished.run();
                    }
                });
            }

            builder.add(messageDialog);
        }

        return builder;
    }
}
