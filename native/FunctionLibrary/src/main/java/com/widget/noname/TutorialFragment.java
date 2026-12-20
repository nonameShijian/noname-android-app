package com.widget.noname;

import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.util.Log;
import android.view.View;
import android.view.ViewParent;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.viewpager2.widget.ViewPager2;

import com.kongzue.dialogx.util.DialogListBuilder;
import com.widget.noname.tutorial.Tutorial;
import com.widget.noname.tutorial.TutorialDirector;

/**
 * 带新手教程的 Fragment 基类。
 *
 * <p>子类只需要用 {@link #buildTutorial()} 声明教程内容（步骤 + 标题 + key），
 * 是否已读、内测版跳过、完成标记等通用逻辑都由 {@link TutorialDirector} 处理。
 */
public abstract class TutorialFragment extends Fragment {
    public static final String TAG = "TutorialFragment";

    ViewPager2 viewPager;
    private ViewPager2.OnPageChangeCallback pageChangeCallback;
    private boolean tutorialShown = false;
    private final Handler handler = new Handler();

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        tutorialShown = isTutorialCompleted();
        // 整页套主题：教程页原本没主题化，换深色主题会突兀
        com.widget.noname.theme.ThemedStyler.applyPageTheme(view, requireContext(), false);
    }

    @Override
    public void onResume() {
        super.onResume();

        // 在 onResume 中执行，确保 Fragment 已恢复
        handler.postDelayed(() -> {
            if (!isResumed() || tutorialShown) {
                return;
            }

            viewPager = findViewPager();
            Log.e(TAG, "viewPager: " + viewPager);

            if (viewPager != null) {
                setupPageChangeListener();

                // 初始检查
                if (viewPager.getCurrentItem() == getFragmentPosition()) {
                    showTutorialIfNeeded();
                }
            }
        }, 100);
    }

    private void setupPageChangeListener() {
        if (pageChangeCallback != null) {
            return;
        }

        pageChangeCallback = new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                Log.e(TAG, "position: " + position);
                Log.e(TAG, "getFragmentPosition: " + getFragmentPosition());

                if (position == getFragmentPosition() && !tutorialShown) {
                    handler.postDelayed(() -> showTutorialIfNeeded(), 300);
                }
            }
        };
        viewPager.registerOnPageChangeCallback(pageChangeCallback);
    }

    private void showTutorialIfNeeded() {
        if (!isResumed() || tutorialShown) {
            return;
        }

        DialogListBuilder builder = createTutorial();
        if (builder != null) {
            builder.show();
        }
        tutorialShown = true;
    }

    /** 由子类声明教程内容 */
    @NonNull
    protected abstract Tutorial buildTutorial();

    /** 展开为对话框列表，交给 {@link TutorialDirector} 统一处理 */
    @NonNull
    protected DialogListBuilder createTutorial() {
        return TutorialDirector.build(requireContext(), buildTutorial(), null);
    }

    /** 该教程是否已读完 */
    protected boolean isTutorialCompleted() {
        Context context = getContext();
        return context != null && TutorialDirector.isCompleted(context, buildTutorial().getKey());
    }

    @Override
    public void onPause() {
        super.onPause();
        // 清除所有延迟任务
        handler.removeCallbacksAndMessages(null);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (pageChangeCallback != null && viewPager != null) {
            viewPager.unregisterOnPageChangeCallback(pageChangeCallback);
            pageChangeCallback = null;
        }
        tutorialShown = false;
        handler.removeCallbacksAndMessages(null);
    }

    /**
     * 判断当前是否为内测版。
     *
     * @deprecated 统一由 {@link TutorialDirector#isBetaVersion(Context)} 提供，
     * 此处保留仅为兼容既有调用。
     */
    @Deprecated
    protected boolean isBetaVersion() {
        Context context = getContext();
        return context != null && TutorialDirector.isBetaVersion(context);
    }

    private ViewPager2 findViewPager() {
        ViewParent parent = getView() != null ? getView().getParent() : null;
        while (parent != null) {
            if (parent instanceof ViewPager2) {
                return (ViewPager2) parent;
            }
            parent = parent.getParent();
        }
        return null;
    }

    protected abstract int getFragmentPosition();
}
