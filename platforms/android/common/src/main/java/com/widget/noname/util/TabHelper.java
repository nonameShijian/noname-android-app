package com.widget.noname.util;

import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;

import com.google.android.material.tabs.TabLayout;

/**
 * TabLayout 相关的通用处理。
 */
public final class TabHelper {

    private TabHelper() {
    }

    /**
     * 关闭 tab 文字的全大写转换。
     *
     * <p>Material 组件的 Tab 默认沿用 {@code TextAppearance.Design.Tab}，
     * 其中 {@code android:textAllCaps="true"}，会把英文标题强制渲染成大写
     * （"Resource" 显示为 "RESOURCE"）。中文不受影响，因此这个问题只在
     * 英文环境下暴露出来。
     *
     * <p>TabLayout 不允许直接设置 textAllCaps，需要在 tab 的视图树里
     * 找到承载文字的那个 TextView，逐个关闭。
     *
     * <p>注意：{@link TabLayoutMediator} 回调时，tab 内的 TextView 可能还未
     * 完成布局（尤其是第一个 tab 与自定义 View 的情况），此时遍历不到控件。
     * 因此这里除了立即尝试，还会在下一帧再处理一次。
     *
     * @param tab 由 {@link TabLayoutMediator} 回调给出的 tab
     */
    public static void disableAllCaps(@NonNull TabLayout.Tab tab) {
        applyNow(tab);
        View view = tab.view;
        if (view != null) {
            view.post(() -> applyNow(tab));
        }
    }

    /**
     * 对 TabLayout 的所有 tab 统一关闭全大写，适合在数据变更后兜底调用。
     */
    public static void disableAllCaps(@NonNull TabLayout tabLayout) {
        for (int i = 0; i < tabLayout.getTabCount(); i++) {
            TabLayout.Tab tab = tabLayout.getTabAt(i);
            if (tab != null) {
                disableAllCaps(tab);
            }
        }
        tabLayout.post(() -> {
            for (int i = 0; i < tabLayout.getTabCount(); i++) {
                TabLayout.Tab tab = tabLayout.getTabAt(i);
                if (tab != null) {
                    applyNow(tab);
                }
            }
        });
    }

    private static void applyNow(@NonNull TabLayout.Tab tab) {
        View view = tab.view;
        if (view == null) {
            return;
        }
        if (view instanceof ViewGroup) {
            disableAllCaps((ViewGroup) view);
        } else if (view instanceof TextView) {
            ((TextView) view).setAllCaps(false);
        }
    }

    private static void disableAllCaps(@NonNull ViewGroup group) {
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child instanceof TextView) {
                ((TextView) child).setAllCaps(false);
            } else if (child instanceof ViewGroup) {
                disableAllCaps((ViewGroup) child);
            }
        }
    }
}
