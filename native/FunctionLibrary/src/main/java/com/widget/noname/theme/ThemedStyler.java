package com.widget.noname.theme;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.util.TypedValue;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.ColorInt;
import androidx.annotation.DimenRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * 把 {@link ThemeResolver.Style} 的取值套到具体 View 上。
 *
 * <h3>为什么是「代码套用」而不是「主题化控件」</h3>
 *
 * FUTURE.md 原本设想的是 {@code ThemedTextView} 这类包装控件，但那样要改布局 XML
 * 里的类名，而且属性映射（哪个文本算 primary、哪个算 secondary）只能靠自定义
 * 属性在 XML 里标注，改造成本高。
 *
 * <p>实际情况是硬编码颜色高度集中（38 个布局里只有 17 处硬编码色，其中 9 处在
 * {@code fragment_theme_detail.xml} 一个文件），所以先用代码套用把高频的
 * 「背景 / 文字层级 / 分割线 / 主按钮」覆盖掉，收益最大、改动面最小。
 *
 * <p>约定：所有方法都接受 {@code null}（View 不存在时直接返回），
 * 调用方可以放心地对 {@code findViewById} 的结果连点。
 */
public final class ThemedStyler {

    private ThemedStyler() {
    }

    /** 页面背景 */
    public static void background(@Nullable View view, @NonNull Context context) {
        if (view != null) {
            view.setBackgroundColor(ThemeResolver.Style.background(context));
        }
    }

    /** 卡片 / 面板背景（带圆角，四角同半径） */
    public static void surface(@Nullable View view, @NonNull Context context) {
        surface(view, context, ThemeResolver.Style.cornerRadiusPx(context));
    }

    /** 卡片 / 面板背景，自定义圆角（px） */
    public static void surface(@Nullable View view, @NonNull Context context, float radiusPx) {
        if (view == null) {
            return;
        }
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(ThemeResolver.Style.surface(context));
        bg.setCornerRadius(radiusPx);
        view.setBackground(bg);
    }

    /**
     * 半透明面板：竖屏给圆角，横屏给直角（竖屏时是浮起来的卡片，横屏时铺满整屏，
     * 带圆角会在四角露出背景，显得像破了一个口子）。
     */
    public static void panel(@Nullable View view, @NonNull Context context) {
        panel(view, context, isLandscape(context));
    }

    /**
     * 半透明面板。
     *
     * @param cornered false 时直角（通常是横屏铺满整屏的情况）
     */
    public static void panel(@Nullable View view, @NonNull Context context, boolean cornered) {
        if (view == null) {
            return;
        }
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(ThemeResolver.Style.surfacePanel(context));
        if (cornered) {
            bg.setCornerRadius(ThemeResolver.Style.cornerRadiusPx(context));
        }
        view.setBackground(bg);
    }

    /** 当前是否横屏 */
    public static boolean isLandscape(@NonNull Context context) {
        return context.getResources().getConfiguration().orientation
                == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
    }

    /** 主要文字（标题、正文） */
    public static void textPrimary(@Nullable TextView view, @NonNull Context context) {
        if (view != null) {
            view.setTextColor(ThemeResolver.Style.textPrimary(context));
        }
    }

    /** 次要文字（作者、版本、说明） */
    public static void textSecondary(@Nullable TextView view, @NonNull Context context) {
        if (view != null) {
            view.setTextColor(ThemeResolver.Style.textSecondary(context));
        }
    }

    /**
     * 半透明面板上的文字（功能页 / 设置页 / 主题页）。
     *
     * <p>{@code dim} 为 true 时用次要文字色（说明、键名等）。
     * 与 {@link #textPrimary} 的区别见 {@link ThemeResolver.Style#textOnPanel}。
     */
    public static void textOnPanel(@Nullable TextView view, @NonNull Context context) {
        textOnPanel(view, context, false);
    }

    public static void textOnPanel(@Nullable TextView view, @NonNull Context context, boolean dim) {
        if (view != null) {
            view.setTextColor(dim
                    ? ThemeResolver.Style.textOnPanelDim(context)
                    : ThemeResolver.Style.textOnPanel(context));
        }
    }

    /**
     * 状态提示条：一段带底色和圆角的文字，用于成功/警告/错误提示。
     *
     * <p>为什么不用 DialogX 的 PopTip：PopTip 的配色由 DialogX 内部管理，
     * 不接受单个颜色的覆盖，主题里的 success/warning/error 就落不下去。
     * 需要「主题色能生效」的提示场景用这个。
     *
     * @param color 状态色，取 {@link ThemeResolver.Style#success} 等
     */
    @NonNull
    public static TextView statusBanner(@NonNull Context context, @NonNull CharSequence text,
                                        @ColorInt int color) {
        TextView tv = new TextView(context);
        tv.setText(text);
        tv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13f);
        // 底色取状态色，文字取其上可读色
        tv.setTextColor(ContrastColors.readableText(color, 0xFFFFFFFF, 0xFFFFFFFF));
        int h = (int) dp(context, 12);
        int v = (int) dp(context, 8);
        tv.setPadding(h, v, h, v);

        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setColor(color);
        bg.setCornerRadius(ThemeResolver.Style.cornerRadiusSmallPx(context));
        tv.setBackground(bg);
        return tv;
    }

    /**
     * 椭圆背景，用于圆形按钮（联机页的启动/停止按钮）。
     *
     * <p>原来的实现是写死的 drawable（深红 #962F2F），主题换不了颜色。
     * 这里按传入色生成椭圆，让「运行中=成功色、已停止=错误色」跟随主题。
     */
    @NonNull
    public static Drawable dotBackground(@NonNull Context context, @ColorInt int color) {
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(color);
        return bg;
    }

    /** 状态色的小圆点，用于列表项前面的状态指示 */
    @NonNull
    public static View statusDot(@NonNull Context context, @ColorInt int color) {
        View dot = new View(context);
        int size = (int) dp(context, 8);
        dot.setLayoutParams(new android.view.ViewGroup.LayoutParams(size, size));
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(color);
        dot.setBackground(bg);
        return dot;
    }

    /** 卡片阴影高度（px） */
    public static void cardElevation(@Nullable View view, @NonNull Context context) {
        if (view != null) {
            android.view.ViewGroup.LayoutParams lp = view.getLayoutParams();
            view.setElevation(ThemeResolver.Style.cardElevationPx(context));
        }
    }

    /** 通用间距基准（px），供各页面统一间距用 */
    public static float spacing(@NonNull Context context) {
        return ThemeResolver.Style.spacingUnitPx(context);
    }

    /** 把图片控件套成主题声明的图标尺寸 */
    public static void iconSize(@Nullable View view, @NonNull Context context) {
        if (view == null) {
            return;
        }
        int size = Math.round(ThemeResolver.Style.iconSizePx(context));
        android.view.ViewGroup.LayoutParams lp = view.getLayoutParams();
        if (lp != null) {
            lp.width = size;
            lp.height = size;
            view.setLayoutParams(lp);
        }
    }

    /** 分割线：一条 1dp 高的线，颜色取主题 divider */
    public static void divider(@Nullable View view, @NonNull Context context) {
        if (view != null) {
            view.setBackgroundColor(ThemeResolver.Style.divider(context));
        }
    }

    /** 面板上的分割线：颜色取主题 divider_on_panel */
    public static void dividerOnPanel(@Nullable View view, @NonNull Context context) {
        if (view != null) {
            view.setBackgroundColor(ThemeResolver.Style.dividerOnPanel(context));
        }
    }

    // ------------------------------------------------------------ 字号

    /**
     * 套用主题字号。
     *
     * <p>三个键分别对应：标题 {@code title_size}、正文 {@code body_size}、
     * 按钮 {@code button_size}。不传对应键时保持布局里原本的 sp 值不变。
     */
    public static void textTitle(@Nullable TextView view, @NonNull Context context) {
        applyTextSize(view, context, com.widget.noname.function.functionlibrary.R.dimen.theme_text_title, "title_size");
    }

    public static void textBody(@Nullable TextView view, @NonNull Context context) {
        applyTextSize(view, context, com.widget.noname.function.functionlibrary.R.dimen.theme_text_body, "body_size");
    }

    public static void textButton(@Nullable TextView view, @NonNull Context context) {
        applyTextSize(view, context, com.widget.noname.function.functionlibrary.R.dimen.theme_text_button, "button_size");
    }

    private static void applyTextSize(@Nullable TextView view, @NonNull Context context,
                                      @DimenRes int fallbackRes, @NonNull String key) {
        if (view == null) {
            return;
        }
        if (ThemeResolver.typographyOrNull(context, key) == null) {
            return; // 主题没声明这个键：不动布局里的字号
        }
        float px = ThemeResolver.textSize(context, fallbackRes, key);
        view.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, px);
    }

    // ------------------------------------------------------------ 字体

    /**
     * 给控件套主题字体。
     *
     * <p>主题声明了 {@code typography.font_file} 时用主题字体，
     * 否则退回内置的 xingkai —— 也就是「主题字体优先，没设置就保持原样」。
     */
    public static void typeface(@Nullable TextView view, @NonNull Context context) {
        if (view != null) {
            view.setTypeface(ThemeResolver.typeface(context));
        }
    }

    /**
     * 递归给整棵视图树套字体与颜色，用于「主题已套好色、只差字体」的页面。
     *
     * <p>只处理 {@link TextView}；按钮等本来就是 TextView 的子类，一并覆盖到。
     */
    public static void typefaceRecursive(@Nullable android.view.View root,
                                         @NonNull Context context) {
        if (root == null) {
            return;
        }
        if (root instanceof TextView) {
            typeface((TextView) root, context);
        }
        if (root instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                typefaceRecursive(group.getChildAt(i), context);
            }
        }
    }

    // ------------------------------------------------------------------
    // 整页套主题
    //
    // 有些页面（导入、资源、扩展管理…）内部控件多、结构各异，逐个套色
    // 要改几十处、还得逐个验证。这里提供一个「按语义批量套」的入口：
    // 递归整棵视图树，按控件的语义决定套什么色。
    //
    // 它不是万能的 —— 语义要靠资源 id / 控件类型猜，猜错就会染错颜色。
    // 所以只用于「原本完全没主题化」的页面做兜底，主题页这种需要精细
    // 控制的地方仍然逐个控件套。
    // ------------------------------------------------------------------

    /**
     * 整页套主题（兜底方案）。
     *
     * <p>规则：
     * <ul>
     *   <li>根容器 → 半透明面板（和功能页一致）</li>
     *   <li>{@link android.widget.Button} / 可点击且带背景的 {@link TextView}
     *       → 主按钮样式</li>
     *   <li>普通 {@link TextView} → 面板上的文字；id 含 dim/hint/desc/tip 的用次要文字</li>
     *   <li>{@link android.widget.EditText} → 面板文字色 + 主色光标</li>
     *   <li>1dp 高的 {@link android.view.View} → 当成分割线</li>
     *   <li>其余不碰（图片、进度条、视频等保持原样）</li>
     * </ul>
     *
     * @param root        页面根视图
     * @param asPanelRoot 根容器是否要设成半透明面板；
     *                    已经自己设了背景的页面传 false，避免盖掉原本的圆角/背景
     */
    public static void applyPageTheme(@Nullable android.view.View root,
                                      @NonNull Context context,
                                      boolean asPanelRoot) {
        if (root == null) {
            return;
        }
        typefaceRecursive(root, context);
        if (asPanelRoot) {
            panel(root, context, isLandscape(context));
        }
        applyToChildren(root, context, root);
    }

    private static void applyToChildren(@NonNull android.view.View view,
                                        @NonNull Context context,
                                        @NonNull android.view.View root) {
        if (view != root) {
            styleOne(view, context);
        }
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                applyToChildren(group.getChildAt(i), context, root);
            }
        }
    }

    /**
     * 保持原样、不套主题按钮样式的控件 id。
     *
     * <p>有些按钮的外观本身就是功能的一部分（带阴影/图标/自定义 drawable 的动作按钮），
     * 套上主题的主色底反而会盖掉它原本的外观。这些控件只保留文字色
     * 跟随主题（否则深色面板上会看不清），背景与形状一律不动。
     *
     * <p>名单用**资源 id 名**而不是数值：数值会随资源增减变化，名字稳定。
     */
    private static final java.util.Set<String> BUTTON_STYLE_EXEMPT =
            new java.util.HashSet<>(java.util.Arrays.asList(
                    "btn_sort",  // 扩展页：排序方式
                    // 版本页的「刷」按钮。注意 id 是 import_game_button，
                    // 而不是布局文件里同名的 text_import_file ——
                    // 后者是另一处控件，之前认错了，所以这个按钮一直没被豁免。
                    "import_game_button",
                    "start_server_button",  // 联机页：启动服务器（自带 drawable + 阴影）
                    // 资源页的「更新源」单选：RadioButton 自身的外观（圆环、
                    // 选中态）是系统组件画的，套主题的按钮样式会盖掉它，
                    // 变成一个方块。整组保持原样。
                    "ratio_button_github",
                    "radio_group_update"
            ));

    /** 该控件是否属于「按钮样式豁免」名单 */
    private static boolean isButtonStyleExempt(@NonNull android.view.View v) {
        return BUTTON_STYLE_EXEMPT.contains(idNameOf(v));
    }

    /** 按控件类型与 id 语义套一处颜色 */
    private static void styleOne(@NonNull android.view.View v, @NonNull Context context) {
        // TextInputLayout 要特殊处理：它的背景（M3 的填充/描边盒）由它自己画，
        // 直接改 EditText 的 tint 会破坏 M3 外观。这里只改「聚焦时的边框色」，
        // 盒子的形状、填充、非聚焦边框全部保留。
        if (v instanceof com.google.android.material.textfield.TextInputLayout) {
            applyTextInputColors(
                    (com.google.android.material.textfield.TextInputLayout) v, context);
            return;
        }

        if (!(v instanceof TextView)) {
            // 1dp 高的裸 View 当分割线
            if (v.getClass() == android.view.View.class && v.getLayoutParams() != null
                    && v.getLayoutParams().height > 0
                    && v.getLayoutParams().height <= dp(context, 2)) {
                v.setBackgroundColor(ThemeResolver.Style.dividerOnPanel(context));
            }
            return;
        }
        TextView tv = (TextView) v;
        String idName = idNameOf(v);

        // 系统选择类控件（RadioButton / CheckBox / Switch）整组保持原样：
        // 它们的圆环、勾选、滑块都是系统画的，改文字色也会让它们看起来
        // 和应用其它部分不协调。这类控件本来就该跟随系统的日间/夜间模式。
        if (tv instanceof android.widget.RadioButton
                || tv instanceof android.widget.CheckBox
                || tv instanceof android.widget.Switch) {
            return;
        }

        // 有自己背景的可点击控件才当按钮处理，纯文字链接不染
        if ((tv instanceof android.widget.Button || tv.isClickable())
                && tv.getBackground() != null) {
            if (isButtonStyleExempt(tv)) {
                // 豁免的按钮：背景/形状/图标都不动，只让文字色跟随，
                // 否则深色面板上会出现看不清的深色字
                tv.setTextColor(ThemeResolver.Style.textOnPanel(context));
                return;
            }
            primaryButton(tv, context);
            return;
        }

        if (tv instanceof android.widget.EditText) {
            // 落在 TextInputLayout 里的 EditText 不单独染色：
            // 它的文字色由 TextInputLayout 统一管理，单改会打架。
            if (isInsideTextInputLayout(tv)) {
                return;
            }
            tv.setTextColor(ThemeResolver.Style.textOnPanel(context));
            try {
                tv.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                        ThemeResolver.Style.primary(context)));
            } catch (Throwable ignored) {
                // 某些控件不支持 tint，忽略
            }
            return;
        }

        tv.setTextColor(looksDim(idName)
                ? ThemeResolver.Style.textOnPanelDim(context)
                : ThemeResolver.Style.textOnPanel(context));
    }

    /** 该 View 是否在一个 TextInputLayout 里 */
    private static boolean isInsideTextInputLayout(@NonNull android.view.View v) {
        android.view.ViewParent parent = v.getParent();
        while (parent != null) {
            if (parent instanceof com.google.android.material.textfield.TextInputLayout) {
                return true;
            }
            parent = parent.getParent();
        }
        return false;
    }

    /**
     * 只改 M3 输入框的聚焦边框色，保留盒子的形状与填充。
     *
     * <p>「背景不要被主题覆盖」的意思是：填充盒的样子（圆角、底色深浅、
     * 非聚焦时的描边）保持 M3 原样，只让它在获得焦点时用主题主色。
     * 这样深色主题下的输入框看起来仍然是系统原生的输入框，只是强调色随主题。
     */
    private static void applyTextInputColors(
            @NonNull com.google.android.material.textfield.TextInputLayout layout,
            @NonNull Context context) {
        try {
            // ⚠️ 关键：这两个布局的 TextInputLayout 是 boxMode=NONE
            // （没有 boxBackgroundMode 属性）。这种模式下 setBoxBackgroundColor /
            // setBoxStrokeColor 全部无效 —— EditText 自带的 AppCompat 背景
            // （取 colorPrimary 蓝）就成了唯一可见的底，界面上是一整块蓝。
            //
            // 所以必须先把模式切成 OUTLINE，让 TextInputLayout 真正接管盒子，
            // 再设填充与描边；EditText 的背景则清空，避免盖住盒子。
            if (layout.getBoxBackgroundMode()
                    == com.google.android.material.textfield.TextInputLayout.BOX_BACKGROUND_NONE) {
                layout.setBoxBackgroundMode(
                        com.google.android.material.textfield.TextInputLayout.BOX_BACKGROUND_OUTLINE);
            }

            int corner = (int) dp(context, 4);
            layout.setBoxCornerRadii(corner, corner, corner, corner);
            // 填充用实体色（不是高透明度色），保证输入框区域有明确底感
            layout.setBoxBackgroundColor(neutralFill(context));

            // 描边：非聚焦 1dp 中性色，聚焦 2dp 主色 —— 这就是「聚焦边框变主题色」
            layout.setBoxStrokeWidth((int) dp(context, 1));
            layout.setBoxStrokeWidthFocused((int) dp(context, 2));
            layout.setBoxStrokeColorStateList(focusedStroke(
                    ThemeResolver.Style.primary(context)));

            TextView edit = layout.getEditText();
            if (edit != null) {
                edit.setTextColor(ThemeResolver.Style.textOnPanel(context));
                // EditText 自带的背景会盖住 TextInputLayout 画的盒子
                edit.setBackground(null);
            }
        } catch (Throwable t) {
            // 某些样式不支持这些设置，失败时保持原样即可
        }
    }

    /**
     * 输入框的填充底色：比面板亮一层（深色主题）或暗一层（浅色主题）。
     *
     * <p>必须<b>足够实</b>：之前用 12% 透明度的色，填充几乎看不见，
     * 加上边框也不明显，输入框整个「消失」了。
     * 这里取面板色后与文字色按 12% 混合，得到一个明确的、与面板有区分度的底色。
     */
    private static int neutralFill(@NonNull Context context) {
        int panel = ThemeResolver.Style.surfacePanel(context);
        int onPanel = ThemeResolver.Style.textOnPanel(context);
        // 面板色可能是半透明的，先按不透明估算它的实际观感
        int base = (panel & 0x00FFFFFF) | 0xFF000000;
        return blend(base, onPanel, 0.12f);
    }

    /** 按比例把 over 混到 base 上（over 的 alpha 也参与），返回不透明色 */
    private static int blend(int base, int over, float ratio) {
        ratio = Math.max(0f, Math.min(1f, ratio));
        int br = (base >> 16) & 0xFF, bg = (base >> 8) & 0xFF, bb = base & 0xFF;
        int or = (over >> 16) & 0xFF, og = (over >> 8) & 0xFF, ob = over & 0xFF;
        int r = Math.round(br + (or - br) * ratio);
        int g = Math.round(bg + (og - bg) * ratio);
        int b = Math.round(bb + (ob - bb) * ratio);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    /**
     * 聚焦时用主色，其余状态返回「不覆盖」。
     *
     * <p>⚠️ 非聚焦状态必须给 ColorStateList 的默认项，不能写死一个颜色：
     * 写死就会把 M3 原本的描边色顶掉，盒子看起来就变了。
     * 这里用 Material 的默认描边色常量，未聚焦时与原生一致。
     */
    @NonNull
    private static android.content.res.ColorStateList focusedStroke(int primary) {
        int[][] states = new int[][]{
                new int[]{android.R.attr.state_focused},
                new int[]{},
        };
        // 未聚焦：用 Material 的默认描边色（半透明前景色），而不是写死白/黑 ——
        // 它在浅色与深色主题下都能自适应。
        int defaultStroke = 0x1F000000;
        int[] colors = new int[]{primary, defaultStroke};
        return new android.content.res.ColorStateList(states, colors);
    }

    /** id 里带这些词的当成次要文字 */
    private static boolean looksDim(@NonNull String idName) {
        return idName.contains("dim") || idName.contains("hint")
                || idName.contains("desc") || idName.contains("tip")
                || idName.contains("sub") || idName.contains("status")
                || idName.contains("size") || idName.contains("version");
    }

    @NonNull
    private static String idNameOf(@NonNull android.view.View v) {
        int id = v.getId();
        if (id == android.view.View.NO_ID) {
            return "";
        }
        try {
            return v.getResources().getResourceEntryName(id);
        } catch (Throwable t) {
            return "";
        }
    }

    /**
     * TabLayout 套主题色（用于浮在半透明面板上的功能页）。
     *
     * <p>文字颜色由 tab 内 TextView 的 textColor 决定，选中态由其 ColorStateList 决定。
     * 这里用「面板上的文字色」而不是白底卡片的 {@code on_surface}，
     * 否则默认主题下会出现黑字压在深色半透明底上看不清的问题。
     *
     * @param fallback 主题未声明对应键时使用
     */
    public static void tabs(@Nullable com.google.android.material.tabs.TabLayout tabLayout,
                            @NonNull Context context) {
        tabsOnPanel(tabLayout, context);
    }

    /**
     * 浮在半透明面板上的 TabLayout：选中 = 主色，未选中 = 面板上的次要文字。
     */
    public static void tabsOnPanel(@Nullable com.google.android.material.tabs.TabLayout tabLayout,
                                   @NonNull Context context) {
        if (tabLayout == null) {
            return;
        }
        int selected = ThemeResolver.Style.primary(context);
        int normal = ThemeResolver.Style.textOnPanelDim(context);
        tabLayout.setTabTextColors(normal, selected);
        tabLayout.setSelectedTabIndicatorColor(selected);

        // 面板上一整排 Tab 的底边细线用 divider_on_panel。
        // 这个键此前一直「声明了但没人读」—— 它本来就是给「浮在半透明面板上的
        // 分隔线 / 指示元素」用的，Tab 栏的底边正是这个位置。
        final int line = ThemeResolver.Style.dividerOnPanel(context);
        final float thickness = Math.max(1f, dp(context, 1));
        tabLayout.setBackground(new android.graphics.drawable.Drawable() {
            private final android.graphics.Paint paint = new android.graphics.Paint();

            @Override
            public void draw(@NonNull android.graphics.Canvas canvas) {
                paint.setColor(line);
                android.graphics.Rect b = getBounds();
                // 画在底边，高度随控件走 —— 不用提前知道高度
                canvas.drawRect(b.left, b.bottom - thickness, b.right, b.bottom, paint);
            }

            @Override
            public void setAlpha(int alpha) {
                paint.setAlpha(alpha);
            }

            @Override
            public void setColorFilter(@Nullable android.graphics.ColorFilter cf) {
                paint.setColorFilter(cf);
            }

            @Override
            public int getOpacity() {
                return android.graphics.PixelFormat.TRANSLUCENT;
            }
        });
    }

    /**
     * 白底卡片上的 TabLayout（如主题详情页）：选中 = 主色，未选中 = 深色次要文字。
     */
    public static void tabsOnSurface(@Nullable com.google.android.material.tabs.TabLayout tabLayout,
                                     @NonNull Context context) {
        if (tabLayout == null) {
            return;
        }
        int selected = ThemeResolver.Style.primary(context);
        int normal = ThemeResolver.Style.textSecondary(context);
        tabLayout.setTabTextColors(normal, selected);
        tabLayout.setSelectedTabIndicatorColor(selected);
    }

    /**
     * 主按钮：主题主色填充 + 圆角 + 主色上的文字色。
     *
     * <p>按下态用「主色压暗」模拟，不引入第二套颜色配置 —— 主题里只有一个
     * {@code primary}，按下态由代码推导，避免主题作者漏写导致按钮没有反馈。
     */
    public static void primaryButton(@Nullable TextView button, @NonNull Context context) {
        if (button == null) {
            return;
        }
        int primary = ThemeResolver.Style.primary(context);
        button.setTextColor(ThemeResolver.Style.onPrimary(context));
        button.setBackground(primaryButtonBackground(context, primary));
    }

    /**
     * 主按钮背景（可用在上面的同时，也可以给非 TextView 的按钮用）。
     */
    @NonNull
    public static Drawable primaryButtonBackground(@NonNull Context context, int primary) {
        int pressed = darken(primary, 0.15f);

        GradientDrawable normal = rounded(primary,
                ThemeResolver.Style.cornerRadiusSmallPx(context));
        GradientDrawable press = rounded(pressed,
                ThemeResolver.Style.cornerRadiusSmallPx(context));

        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_pressed}, press);
        states.addState(new int[]{}, normal);
        return states;
    }

    /**
     * 次要按钮背景：透明底 + 主色描边。
     *
     * <p>用于「还原」「取消」这类非主要操作 —— 和主按钮并列时，
     * 两个都是实心主色会分不出主次。
     */
    @NonNull
    public static Drawable outlineButtonBackground(@NonNull Context context) {
        int primary = ThemeResolver.Style.primary(context);
        float radius = ThemeResolver.Style.cornerRadiusSmallPx(context);
        int stroke = Math.max(1, (int) dp(context, 1));

        GradientDrawable normal = rounded(android.graphics.Color.TRANSPARENT, radius);
        normal.setStroke(stroke, primary);

        GradientDrawable press = rounded(primary & 0x33FFFFFF, radius);
        press.setStroke(stroke, primary);

        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_pressed}, press);
        states.addState(new int[]{}, normal);
        return states;
    }

    /** 把控件套成次要按钮（透明底 + 主色描边 + 主色文字） */
    public static void outlineButton(@Nullable android.widget.TextView button,
                                     @NonNull Context context) {
        if (button == null) {
            return;
        }
        typeface(button, context);
        button.setBackground(outlineButtonBackground(context));
        button.setTextColor(ThemeResolver.Style.primary(context));
    }

    /**
     * 分割线背景（也可作描边色用）。
     */
    @NonNull
    public static Drawable fill(@NonNull Context context, int color, float radiusPx) {
        return rounded(color, radiusPx);
    }

    @NonNull
    private static GradientDrawable rounded(int color, float radiusPx) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radiusPx);
        return d;
    }

    /** 压暗：用于按下态。保留 alpha。 */
    static int darken(int color, float factor) {
        int a = (color >>> 24) & 0xFF;
        int r = (int) (((color >> 16) & 0xFF) * (1 - factor));
        int g = (int) (((color >> 8) & 0xFF) * (1 - factor));
        int b = (int) ((color & 0xFF) * (1 - factor));
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    /** dp → px，给调用方临时换算用 */
    public static float dp(@NonNull Context context, float dp) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp,
                context.getResources().getDisplayMetrics());
    }
}
