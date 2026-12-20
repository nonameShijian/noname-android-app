package com.widget.noname.theme;

import android.content.Context;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.util.Log;
import android.util.TypedValue;

import androidx.annotation.ColorInt;
import androidx.annotation.ColorRes;
import androidx.annotation.DimenRes;
import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatDelegate;

import com.widget.noname.Settings;
import com.widget.noname.function.functionlibrary.R;

import java.io.File;
import java.util.HashMap;
import java.util.Map;

/**
 * 主题取值入口：所有「可被主题定制」的界面值都从这里取。
 *
 * <p>使用方式统一是「带 fallback 的查询」：
 * <pre>
 *   cardView.setCardBackgroundColor(ThemeResolver.color(R.color.surface, "surface"));
 *   cardView.setRadius(ThemeResolver.dimen(R.dimen.card_radius, "corner_radius"));
 * </pre>
 * 主题没声明或声明了非法值时拿到的是 fallback，界面不会因为没有主题而出现空白或崩溃。
 *
 * <p>内部三件事：
 * <ol>
 *   <li>读取当前主题包的 {@code manifest.json}，解析成 {@link ThemeSpec} 并缓存；</li>
 *   <li>{@code @primary} 这类引用的解析（由 {@link ThemeSpec} 完成，带循环引用防护）；</li>
 *   <li>值无效时回退默认（本类负责）。</li>
 * </ol>
 *
 * <p>线程约定：{@link #reload()} 会在主线程（切主题）调用，取图等可能碰磁盘的
 * 操作由各自调用方决定是否放到后台；这里只做轻量的 map 查询与磁盘文件存在性检查。
 */
public final class ThemeResolver {

    private static final String TAG = "ThemeResolver";

    /** {@code files/theme_package} 下的相对路径，与 {@link ThemeIntegrity} 保持一致 */
    private static final String THEME_PACKAGE_DIR = ThemeIntegrity.THEME_PACKAGE_DIR;
    private static final String MANIFEST_FILE_NAME = "manifest.json";

    private static final String TYPOGRAPHY_KEY = "typography";

    /** 当前主题的解析结果；null 表示尚未加载，重新加载由 {@link #reload()} 触发 */
    private static ThemeSpec current;
    /**
     * 已应用深色色板后的缓存。与 {@link #current} 分开存：
     * 系统日夜模式切换是高频且随时可能发生的，不能每次都重新解析 JSON 再合并。
     */
    private static ThemeSpec currentDark;
    /** 当前已加载的主题名，用于判断是否需要重新读盘 */
    private static String loadedThemeName;
    private static Typeface themeTypeface;
    private static String loadedFontPath;

    private ThemeResolver() {
    }

    /**
     * 重新读取当前主题（{@link Settings#getCustomTheme()}）的 manifest。
     *
     * <p>在应用启动、以及切换主题后调用。切换主题当前的设计是「重启 Activity」，
     * 所以这里简单重读即可，不需要做热更新。
     */
    public static void reload(@NonNull Context context) {
        String themeName = Settings.getCustomTheme();
        loadedThemeName = themeName;
        loadedFontPath = null;
        themeTypeface = null;
        current = loadSpec(context, themeName);
        currentDark = current != null ? current.withDarkColors() : null;
        Log.d(TAG, "已加载主题: " + themeName + " (" + current.getClass().getSimpleName() + ")");
    }

    /**
     * 当前是否处于夜间模式。
     *
     * <p>直接读资源限定符而不是读 {@code Configuration.uiMode}：
     * 前者会考虑 {@code AppCompatDelegate} 对「跟随系统 / 强制浅色 / 强制深色」
     * 的处理结果（见 {@link AppCompatDelegate#setDefaultNightMode}），
     * 用户手动切换日夜模式时也准确。
     */
    public static boolean isNight(@NonNull Context context) {
        return (context.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    /** 当前应使用的色板：夜间且有深色色板时用合并后的深色版 */
    @NonNull
    private static ThemeSpec activeSpec(@NonNull Context context) {
        ThemeSpec base = spec(context);
        if (!isNight(context)) {
            return base;
        }
        if (currentDark == null) {
            currentDark = base.withDarkColors();
        }
        return base.hasDarkColors() ? currentDark : base;
    }

    /** 保证已加载；首次访问时惰性读取（未调用过 {@link #reload} 的模块可以直接用） */
    @NonNull
    private static ThemeSpec spec(@NonNull Context context) {
        String themeName = Settings.getCustomTheme();
        if (current == null || !themeName.equals(loadedThemeName)) {
            reload(context);
        }
        return current != null ? current : ThemeSpec.empty();
    }

    @NonNull
    private static ThemeSpec loadSpec(@NonNull Context context, @NonNull String themeName) {
        File manifest = new File(new File(context.getFilesDir(), THEME_PACKAGE_DIR),
                themeName + File.separator + MANIFEST_FILE_NAME);
        if (!manifest.isFile()) {
            // 默认主题、或主题包还没释放完 —— 都属于正常情况，静默走 fallback
            return ThemeSpec.empty();
        }
        try {
            String json = new String(java.nio.file.Files.readAllBytes(manifest.toPath()),
                    java.nio.charset.StandardCharsets.UTF_8);
            warnIfAppTooOld(json, themeName);
            return ThemeSpec.parse(json);
        } catch (Exception e) {
            Log.w(TAG, "读取主题 manifest 失败: " + manifest, e);
            return ThemeSpec.empty();
        }
    }

    /**
     * 主题声明了 {@code minVersionName} 而当前应用版本不够时，记一条日志。
     *
     * <p>这里<b>不拦截</b>：主题照样加载，只是可能缺少新版本才支持的能力。
     * 拦下来会让用户莫名其妙打不开主题；记日志 + 让主题详情页能读到这个值
     * 是更合适的处理。
     *
     * <p>用 versionName 而不是 versionCode：后者会随平台/渠道变化，
     * 主题作者没法知道自己该填多少。
     */
    private static void warnIfAppTooOld(@NonNull String json, @NonNull String themeName) {
        try {
            String required = ThemeManifestEditor.topLevelValue(json, "minVersionName");
            if (required == null) {
                return;
            }
            String current = appVersionName();
            if (!ThemeMeta.isAppVersionSufficient(required, current)) {
                Log.w(TAG, "主题「" + themeName + "」要求应用版本 ≥ " + required
                        + "，当前为 " + current + "，部分效果可能不生效");
            }
        } catch (Exception ignored) {
            // 校验失败不应影响主题正常加载
        }
    }

    /** 当前应用的 versionName */
    @NonNull
    private static String appVersionName() {
        try {
            android.content.Context ctx = com.widget.noname.MyApplication.getContext();
            if (ctx == null) {
                return "";
            }
            return ctx.getPackageManager()
                    .getPackageInfo(ctx.getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "";
        }
    }

    // ------------------------------------------------------------------ 颜色

    /**
     * 取主题颜色。
     *
     * <p>夜间模式下会自动改用主题的 {@code colors_dark} 色板（见 {@link #activeSpec}），
     * 所以调用方不需要关心日夜模式 —— 这是「主题跟随 Android 日夜模式」的落点。
     *
     * @param fallback 主题未声明该键时使用的默认颜色资源
     * @param key      manifest 的 {@code colors} 里的键名，如 {@code "surface"}
     */
    @ColorInt
    public static int color(@NonNull Context context, @ColorRes int fallback, @Nullable String key) {
        Integer value = activeSpec(context).color(key);
        return value != null ? value : context.getResources().getColor(fallback, null);
    }

    /**
     * 同 {@link #color(Context, int, String)}，但用字面颜色作兜底，
     * 适合没有对应 {@code R.color} 的临时取值。
     */
    @ColorInt
    public static int colorOr(@NonNull Context context, @ColorInt int fallback, @Nullable String key) {
        Integer value = activeSpec(context).color(key);
        return value != null ? value : fallback;
    }

    /** 主题是否声明了某个颜色键；未声明返回 null（用于「声明了才覆盖」的场景） */
    @Nullable
    public static Integer colorOrNull(@NonNull Context context, @Nullable String key) {
        return activeSpec(context).color(key);
    }

    /** 组件颜色属性，如 {@code componentColor(ctx, R.color.primary, "button", "bg")} */
    @ColorInt
    public static int componentColor(@NonNull Context context, @ColorRes int fallback,
                                     @NonNull String component, @NonNull String property) {
        Integer value = spec(context).componentColor(component, property);
        return value != null ? value : context.getResources().getColor(fallback, null);
    }

    // ------------------------------------------------------------------ 尺寸

    /**
     * 取主题尺寸，返回 dp（或 sp，取决于调用方如何使用）数值。
     *
     * @param fallback 主题未声明时的默认尺寸资源
     * @param key      manifest 的 {@code dimens} 里的键名，如 {@code "corner_radius"}
     */
    public static float dimen(@NonNull Context context, @DimenRes int fallback, @Nullable String key) {
        return dimen(context, fallback, key, false);
    }

    /** 取主题尺寸并按 sp 换算，适合字号 */
    public static float sp(@NonNull Context context, @DimenRes int fallback, @Nullable String key) {
        return dimen(context, fallback, key, true);
    }

    private static float dimen(@NonNull Context context, @DimenRes int fallback,
                               @Nullable String key, boolean asSp) {
        Float value = spec(context).dimen(key);
        if (value == null) {
            // 资源本身已经做过适配，这里按资源原值返回
            TypedValue tv = new TypedValue();
            context.getResources().getValue(fallback, tv, true);
            return TypedValue.complexToFloat(tv.data);
        }
        Resources r = context.getResources();
        return asSp ? TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value,
                r.getDisplayMetrics())
                : TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                r.getDisplayMetrics());
    }

    /** 组件尺寸属性 */
    public static float componentDp(@NonNull Context context, @DimenRes int fallback,
                                    @NonNull String component, @NonNull String property) {
        Float value = spec(context).componentDimen(component, property);
        if (value == null) {
            TypedValue tv = new TypedValue();
            context.getResources().getValue(fallback, tv, true);
            return TypedValue.complexToFloat(tv.data);
        }
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                context.getResources().getDisplayMetrics());
    }

    // ------------------------------------------------------------------ 字体

    /**
     * 取主题声明的字号原值；没声明时返回 null。
     *
     * <p>调用方靠它区分「主题没配这个字号」和「配了但是默认值」——
     * 前者应该保持布局里原本的 sp，后者才需要覆盖。
     */
    @Nullable
    public static String typographyOrNull(@NonNull Context context, @NonNull String key) {
        return spec(context).typography(key);
    }

    /**
     * 主题字体。
     *
     * <p>主题没声明 {@code typography.font_file}、或字体加载失败时返回 null，
     * 由调用方决定回退到什么 —— 这里<b>不能</b>直接回退到
     * {@code MyApplication.getTypeface()}：那边又会调回本方法，形成死循环。
     */
    @Nullable
    public static Typeface typeface(@NonNull Context context) {
        ThemeSpec s = spec(context);
        String fontFile = s.fontFile();
        if (fontFile == null) {
            return null;
        }
        if (fontFile.equals(loadedFontPath) && themeTypeface != null) {
            return themeTypeface;
        }
        File file = new File(themeDir(context), fontFile);
        if (!file.isFile()) {
            Log.w(TAG, "主题字体文件不存在: " + file);
            return null;
        }
        try {
            Typeface tf = Typeface.createFromFile(file);
            themeTypeface = tf;
            loadedFontPath = fontFile;
            return tf;
        } catch (Exception e) {
            Log.w(TAG, "主题字体加载失败: " + file, e);
            return null;
        }
    }

    @Nullable
    private static Typeface fallbackTypeface() {
        try {
            return com.widget.noname.MyApplication.getTypeface();
        } catch (Throwable e) {
            // 单元测试或极早期启动时 Application 还没初始化
            return null;
        }
    }

    /**
     * 取文字尺寸。顺带支持 {@code typography} 里的 {@code title_size} / {@code body_size}
     * / {@code caption_size}，返回 px，未声明时使用 fallback 资源的原值。
     */
    public static float textSize(@NonNull Context context, @DimenRes int fallback, @NonNull String key) {
        String raw = spec(context).typography(key);
        if (raw == null) {
            TypedValue tv = new TypedValue();
            context.getResources().getValue(fallback, tv, true);
            return TypedValue.complexToFloat(tv.data);
        }
        try {
            return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP,
                    Float.parseFloat(raw), context.getResources().getDisplayMetrics());
        } catch (NumberFormatException e) {
            TypedValue tv = new TypedValue();
            context.getResources().getValue(fallback, tv, true);
            return TypedValue.complexToFloat(tv.data);
        }
    }

    // ------------------------------------------------------------------ 图片

    /**
     * 取主题图片。
     *
     * @param fallback 主题未声明时的默认图片
     * @param key      manifest 的 {@code images} 里的键名，如 {@code "background"}
     */
    @NonNull
    public static Drawable drawable(@NonNull Context context, @DrawableRes int fallback, @Nullable String key) {
        File file = imageFile(context, key);
        if (file != null) {
            try {
                Drawable d = Drawable.createFromPath(file.getAbsolutePath());
                if (d != null) {
                    return d;
                }
            } catch (Exception e) {
                Log.w(TAG, "主题图片加载失败: " + file, e);
            }
        }
        return context.getResources().getDrawable(fallback, null);
    }

    /**
     * 图片的文件路径，找不到返回 null。给需要自己用 Glide / ExoPlayer
     * 之类的库加载的地方用（它们不该拿 Drawable）。
     */
    @Nullable
    public static File imageFile(@NonNull Context context, @Nullable String key) {
        String rel = spec(context).image(key);
        if (rel == null) {
            return null;
        }
        File file = new File(themeDir(context), rel);
        return file.isFile() ? file : null;
    }

    // -------------------------------------------------------------- 音效 / 元信息

    /** 音效文件路径，未声明或不存在返回 null */
    @Nullable
    public static File soundFile(@NonNull Context context, @Nullable String key) {
        String rel = spec(context).sound(key);
        if (rel == null) {
            return null;
        }
        File file = new File(themeDir(context), rel);
        return file.isFile() ? file : null;
    }

    /** 当前主题的完整解析结果，只读 */
    @NonNull
    public static ThemeSpec current(@NonNull Context context) {
        return spec(context);
    }

    /** 主题包里所有已声明的颜色路径，给主题编辑器 / 调试用 */
    @NonNull
    public static Map<String, String> palette(@NonNull Context context) {
        return new HashMap<>(spec(context).colors());
    }

    @NonNull
    private static File themeDir(@NonNull Context context) {
        return new File(new File(context.getFilesDir(), THEME_PACKAGE_DIR), Settings.getCustomTheme());
    }

    // -------------------------------------------------------------- 全局元素

    /**
     * 「主题化」的全局元素样式：主色调、卡片背景、文字层级、分割线、圆角。
     *
     * <p>为什么放在代码里而不是布局里：Android 的 {@code @color/xxx} 是编译期资源，
     * 运行时改不了（见 {@code ThemeSpec} 类注释里的硬限制）。所以想变的元素只能
     * 在代码里 {@code setBackground} / {@code setTextColor}。具体控件用
     * {@link ThemedStyler} 一键套用，这里是取值的唯一入口。
     *
     * <p>所有值都是「主题声明了才用主题的，否则用内置默认」。
     */
    public static final class Style {

        private Style() {
        }

        /** 主色调：按钮、强调元素 */
        @ColorInt
        public static int primary(@NonNull Context c) {
            return color(c, R.color.theme_primary, "primary");
        }

        /** 主色调上的文字色 */
        @ColorInt
        public static int onPrimary(@NonNull Context c) {
            return color(c, R.color.theme_on_primary, "on_primary");
        }

        /** 页面背景 */
        @ColorInt
        public static int background(@NonNull Context c) {
            return color(c, R.color.theme_background, "background");
        }

        /** 卡片 / 面板 / 信息区背景 */
        @ColorInt
        public static int surface(@NonNull Context c) {
            return color(c, R.color.theme_surface, "surface");
        }

        /**
         * 浮在背景图之上的面板色（半透明）。
         *
         * <p>功能页容器是盖在用户背景图上的，必须半透明才能看到背景。
         * 主题没声明 {@code surface_panel} 时沿用内置的半透明黑 —— 这和
         * 引入主题系统之前的表现一致。
         */
        @ColorInt
        public static int surfacePanel(@NonNull Context c) {
            return color(c, R.color.theme_surface_panel, "surface_panel");
        }

        /** 主要文字 */
        @ColorInt
        public static int textPrimary(@NonNull Context c) {
            return color(c, R.color.theme_on_surface, "on_surface");
        }

        /** 次要文字（作者、版本、说明） */
        @ColorInt
        public static int textSecondary(@NonNull Context c) {
            return color(c, R.color.theme_on_surface_dim, "on_surface_dim");
        }

        /** 分割线 / 描边 */
        @ColorInt
        public static int divider(@NonNull Context c) {
            return color(c, R.color.theme_divider, "divider");
        }

        /**
         * 弹窗（DialogX）背景色。
         *
         * <p>主题声明了 {@code dialogx.colors.background} 时直接用；
         * 否则从 {@link #surfacePanel} 推导，而不是简单取 {@code surface}。
         *
         * <p>为什么必须推导：弹窗是叠在半透明面板上弹出来的。面板本身
         * 透出的是用户背景图，如果弹窗颜色和面板几乎一样（暗色主题下
         * 面板 #CC1E1E1E、surface #1E1E1E），弹窗边界就完全看不出来了 ——
         * 用户看到的就是「一整块糊在一起」。
         *
         * <p>推导规则：按面板是深是浅，把弹窗往反方向推开約 12% 的亮度，
         * 保证两者之间有肉眼可见的层次差，同时保持同一个色系。
         */
        @ColorInt
        public static int dialogBackground(@NonNull Context c) {
            Integer declared = colorOrNull(c, "dialogx_background");
            if (declared != null) {
                return declared;
            }
            int panel = surfacePanel(c);
            return ContrastColors.separate(panel, 0.12f);
        }

        // ---------------------------------------------------- 半透明面板上的取值

        /**
         * 半透明面板上的主要文字（功能页 / 设置页 / 主题页）。
         *
         * <p>为什么要和 {@link #textPrimary} 分开：面板本身是半透明深色，
         * 透出的是用户背景图。用白底的深色文字（{@code on_surface}）会变成
         * 「黑字压在半透明深色底上」—— 默认主题下就把 Tab 文字弄没了。
         *
         * <p>默认值是白色，与引入主题系统前的布局一致。
         */
        @ColorInt
        public static int textOnPanel(@NonNull Context c) {
            return color(c, R.color.theme_on_panel, "on_panel");
        }

        /** 半透明面板上的次要文字（未选中的 Tab 文字、说明文字） */
        @ColorInt
        public static int textOnPanelDim(@NonNull Context c) {
            return color(c, R.color.theme_on_panel_dim, "on_panel_dim");
        }

        /** 半透明面板上的分割线 / 指示器底色 */
        @ColorInt
        public static int dividerOnPanel(@NonNull Context c) {
            return color(c, R.color.theme_divider_on_panel, "divider_on_panel");
        }

        // ------------------------------------------------------- 状态色
        //
        // 这三个键此前一直是「声明了但没人读」的状态。补上不是为了凑数：
        // 项目里有 100 多处 iconSuccess / iconError 提示，
        // 「主题能不能改提示色」是这个主题系统该回答的问题。
        // DialogX 的 PopTip 不接受单独配色，所以状态色用在自绘的
        // 提示条与状态标签上（见 ThemedStyler.status*）。

        /** 成功色（保存成功、导入成功等提示的强调色） */
        @ColorInt
        public static int success(@NonNull Context c) {
            return color(c, R.color.theme_success, "success");
        }

        /** 警告色 */
        @ColorInt
        public static int warning(@NonNull Context c) {
            return color(c, R.color.theme_warning, "warning");
        }

        /** 错误色 */
        @ColorInt
        public static int error(@NonNull Context c) {
            return color(c, R.color.theme_error, "error");
        }

        /**
         * 强调色。默认回落到主色 —— accent 没配的时候，
         * 「强调」用主色是合理的，总比用一个突兀的洋红好。
         */
        @ColorInt
        public static int accent(@NonNull Context c) {
            return color(c, R.color.theme_primary, "accent");
        }

        /** 卡片上被禁用控件的文字 */
        @ColorInt
        public static int textDisabled(@NonNull Context c) {
            return color(c, R.color.theme_on_surface_disabled, "on_surface_disabled");
        }

        // ------------------------------------------------------- 尺寸

        /** 卡片阴影高度（px） */
        public static float cardElevationPx(@NonNull Context c) {
            return dimen(c, R.dimen.theme_card_elevation, "card_elevation");
        }

        /** 通用间距基准（px） */
        public static float spacingUnitPx(@NonNull Context c) {
            return dimen(c, R.dimen.theme_spacing_unit, "spacing_unit");
        }

        /** 图标尺寸（px） */
        public static float iconSizePx(@NonNull Context c) {
            return dimen(c, R.dimen.theme_icon_size, "icon_size");
        }

        /** 卡片圆角（px） */
        public static float cornerRadiusPx(@NonNull Context c) {
            return dimen(c, R.dimen.theme_corner_radius, "corner_radius");
        }

        /** 小圆角（按钮、标签等，px） */
        public static float cornerRadiusSmallPx(@NonNull Context c) {
            return dimen(c, R.dimen.theme_corner_radius_small, "corner_radius_small");
        }
    }
}
