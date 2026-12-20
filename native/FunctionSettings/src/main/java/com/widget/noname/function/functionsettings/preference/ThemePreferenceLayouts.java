package com.widget.noname.function.functionsettings.preference;

import android.content.Context;
import android.util.Log;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.PreferenceFragmentCompat;

import com.widget.noname.theme.ThemeResolver;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * 让设置页的 Preference 文字颜色跟随主题。
 *
 * <h3>问题所在</h3>
 *
 * androidx.preference 1.2.1 的 {@link Preference} <b>没有</b>
 * {@code setTitleTextColor} / {@code setSummaryTextColor}，单条 preference 的
 * 文字颜色完全来自它 inflate 时用的布局：默认布局里写的是
 * {@code android:textColor="?android:attr/textColorPrimary"}。
 *
 * <p>这些属性由 <b>theme attributes</b> 决定，而主题资源是编译期的、
 * 运行时改不了（见 {@code ThemeSpec} 的硬限制）。所以换了主题包之后，
 * 页面底色变了、DialogX 的弹窗变了，但列表条目的文字还是系统主题那套颜色。
 *
 * <h3>两种做法</h3>
 *
 * <ol>
 *   <li><b>替换 layoutResource</b>：给每种 Preference 复制一份布局，把
 *       {@code ?android:attr/textColorPrimary} 换成代码设置的固定色。
 *       缺点是复制十几份 XML，而且会和 preference 库的默认样式漂移。</li>
 *   <li><b>在 onBindViewHolder 之后改 TextView 颜色</b>：库内部不会在 bind 时
 *       再写 color，所以 bind 后设的值能保留。但 RecyclerView 会复用 View，
 *       滚动时需要重新套。</li>
 * </ol>
 *
 * <p>{@link #apply(PreferenceFragmentCompat, Context)} 采用第二种，并且
 * 通过反射挂到 RecyclerView 的 {@code addOnChildAttachStateChangeListener}
 * 上 —— 之所以用反射，是因为 {@code PreferenceFragmentCompat} 没有暴露
 * RecyclerView 的 getter（它内部字段名 {@code mList}）。
 * <b>这段反射在 R8 开启后需要 keep 规则</b>，见 FUTURE.md 构建优化一节。
 */
public final class ThemePreferenceLayouts {

    private static final String TAG = "ThemePreferenceLayouts";

    private ThemePreferenceLayouts() {
    }

    /**
     * 给设置页挂上「滚动时重新套色」的监听。
     *
     * <p>失败（反射被 R8 改名、库版本变了）时只打日志，不影响设置页本身 ——
     * 此时页面仍会拿到主题底色，只是文字颜色留在系统默认。
     */
    public static void apply(@NonNull PreferenceFragmentCompat fragment, @NonNull Context context) {
        apply(fragment, context, false);
    }

    /**
     * @param onPanel 设置页浮在半透明面板上（与主界面一致）时传 true，
     *                此时用「面板上的文字色」（默认白色）；传 false 则用白底卡片的深色。
     *                —— 这是「默认主题下设置页文字看不见」的根因：
     *                面板是深色半透明，再叠深色文字自然看不清。
     */
    public static void apply(@NonNull PreferenceFragmentCompat fragment, @NonNull Context context,
                             boolean onPanel) {
        androidx.recyclerview.widget.RecyclerView list = findRecyclerView(fragment);
        if (list == null) {
            Log.d(TAG, "拿不到 RecyclerView，跳过后套色");
            return;
        }
        int title = onPanel
                ? ThemeResolver.Style.textOnPanel(context)
                : ThemeResolver.Style.textPrimary(context);
        int summary = onPanel
                ? ThemeResolver.Style.textOnPanelDim(context)
                : ThemeResolver.Style.textSecondary(context);
        list.addOnChildAttachStateChangeListener(
                new androidx.recyclerview.widget.RecyclerView.OnChildAttachStateChangeListener() {
                    @Override
                    public void onChildViewAttachedToWindow(@NonNull View view) {
                        colorize(view, title, summary);
                    }

                    @Override
                    public void onChildViewDetachedFromWindow(@NonNull View view) {
                        // 不做处理：重新附着时会重新套色
                    }
                });
        // 已经显示出来的条目立刻套一次（含 PreferenceCategory 的标题与摘要）
        for (int i = 0; i < list.getChildCount(); i++) {
            colorize(list.getChildAt(i), title, summary);
        }
    }

    /**
     * 把一个 preference 行里的标题 / 摘要换成主题色。
     *
     * <p>用 {@code android.R.id.title} / {@code android.R.id.summary} 查找，
     * 这两个 id 是 preference 库默认布局约定的公共 id，比按层级猜更稳。
     * 附带把 {@code summary} 之外的控件（如 SeekBar 的值文本）留原样，
     * 避免误伤 Switch 之类有自己着色的控件。
     */
    public static void colorize(@Nullable View row, int titleColor, int summaryColor) {
        if (row == null) {
            return;
        }
        TextView title = row.findViewById(android.R.id.title);
        if (title != null) {
            title.setTextColor(titleColor);
        }
        TextView summary = row.findViewById(android.R.id.summary);
        if (summary != null) {
            summary.setTextColor(summaryColor);
        }
    }

    /**
     * 反射取出 {@code PreferenceFragmentCompat} 内部的 RecyclerView。
     *
     * <p>优先走 getter（1.2.1 里没有），再退回 {@code mList} 字段。
     */
    @Nullable
    private static androidx.recyclerview.widget.RecyclerView findRecyclerView(
            @NonNull PreferenceFragmentCompat fragment) {
        try {
            Method getList = fragment.getClass().getMethod("getListView");
            Object result = getList.invoke(fragment);
            if (result instanceof androidx.recyclerview.widget.RecyclerView) {
                return (androidx.recyclerview.widget.RecyclerView) result;
            }
        } catch (Exception ignored) {
            // 1.2.1 没有这个 getter，继续尝试字段
        }
        try {
            Field field = PreferenceFragmentCompat.class.getDeclaredField("mList");
            field.setAccessible(true);
            Object value = field.get(fragment);
            if (value instanceof androidx.recyclerview.widget.RecyclerView) {
                return (androidx.recyclerview.widget.RecyclerView) value;
            }
        } catch (Exception e) {
            Log.d(TAG, "反射读取 mList 失败: " + e.getClass().getSimpleName());
        }
        return null;
    }
}
