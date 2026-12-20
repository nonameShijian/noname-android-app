package com.widget.noname.theme;

import android.content.Context;
import android.util.DisplayMetrics;
import android.util.Log;
import android.util.TypedValue;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.kongzue.dialogx.DialogX;
import com.kongzue.dialogx.interfaces.DialogXStyle;
import com.kongzue.dialogx.style.MaterialStyle;
import com.kongzue.dialogx.util.TextInfo;
import com.widget.noname.Settings;
import com.widget.noname.function.functionlibrary.R;

/**
 * 把主题包里的 {@code dialogx} 段应用到 DialogX 全局。
 *
 * <h3>为什么走「全局覆盖」而不是继承 DialogXStyle</h3>
 *
 * 原计划是写一个 {@code ThemedDialogXStyle extends DialogXStyle} 装饰器，逐方法
 * 委托给基底样式。实测 DialogX 0.0.50 的 {@code DialogXStyle} 是纯取值抽象类，
 * 只有 layout / 动画 / 按钮顺序 / 分隔线 / 各种 {@code override*Res}，没有任何
 * 「修改图标色、文字色」的入口；而对话框真正用到的颜色、字号都在
 * {@link DialogX} 的静态字段里：
 *
 * <pre>
 *   DialogX.backgroundColor        对话框背景（实例未设置时取这里）
 *   DialogX.titleTextInfo         标题文字（颜色 + 字号）
 *   DialogX.messageTextInfo       正文文字
 *   DialogX.buttonTextInfo        按钮文字（通用）
 *   DialogX.okButtonTextInfo      确定按钮
 *   DialogX.*DialogBackgroundRadius  各种对话框圆角
 * </pre>
 *
 * 所以主题包能控制的只是「取值」，不需要也不能换样式类。{@code baseStyle}
 * 只用于选择图标 / 布局这类需要整体替换的资源，对全局覆盖没有影响。
 *
 * <h3>能力边界（写进文档，避免期待落空）</h3>
 * 能覆盖：背景色、标题/正文/提示/按钮文字色、字号、对话框与菜单圆角、遮罩色。
 * 不能覆盖：布局结构、动画曲线、换一套控件、对话框出现位置。
 *
 * <p>所有取值都是「主题声明了才覆盖」，没声明就<b>不动</b> DialogX 的全局字段，
 * 保持预置样式原样 —— 这也是「不跟随主题」时行为与以前完全一致的原因。
 */
public final class DialogThemeResolver {

    private static final String TAG = "DialogTheme";

    private DialogThemeResolver() {
    }

    /**
     * 按当前设置决定 DialogX 全局样式。
     *
     * <ol>
     *   <li>加载 {@link Settings#getDialogTheme()} 指定的预置样式（失败回退 Material）</li>
     *   <li>若设置为「跟随主题」且主题包声明了 {@code dialogx} 段，再叠加覆盖值</li>
     * </ol>
     *
     * @return true 表示预置样式加载成功；false 表示已回退到 MaterialStyle
     */
    public static boolean apply(@NonNull Context context) {
        boolean presetLoaded = applyPresetStyle();

        // ===== 临时实验：关闭 DialogX 的主题化，观察原生表现 =====
        // 目的：确认「深色模式下 DialogX 的原始行为」到底是什么样，
        // 以便判断我们自己那层覆盖是必要的，还是在重复造轮子。
        //
        // 关掉的是这三处：
        //   1. DialogX.globalTheme / tipTheme = THEME.AUTO（跟随日夜模式）
        //   2. 主题包 dialogx 段的颜色 / 字号覆盖（applyOverrides）
        //   3. 按钮排列包装（applyButtonOrder）
        //
        // 恢复时把下面整段取消注释即可。
        //
        // // 跟随 Android 的日夜模式。
        // //
        // // 这是「深色主题下一堆黑字」的根治办法：DialogX 的预置样式里
        // // 文字、分割线、菜单项等一整套颜色都是硬编码的浅色版取值
        // // （isLightTheme() == true 时走的那套）。逐个用 DialogX.xxxTextInfo
        // // 去覆盖，永远会漏 —— 而且每次 DialogX 新增控件就又多一处漏网。
        // //
        // // THEME.AUTO 让 DialogX 自己按系统 uiMode 在浅色/深色两套内建取值间切换，
        // // 我们在上面只加强调色（主色按钮等）。主题包不需要、也不应该
        // // 再重复声明一套完整的深色文字色。
        // DialogX.globalTheme = DialogX.THEME.AUTO;
        // DialogX.tipTheme = DialogX.THEME.AUTO;
        //
        // if (Settings.isDialogStyleFollowTheme()) {
        //     ThemeSpec spec = ThemeSpec.parse(readManifest(context));
        //     DialogThemeConfig config = DialogThemeConfig.from(spec);
        //     if (config.isDeclared()) {
        //         applyOverrides(context, config);
        //         applyButtonOrder(config);
        //     }
        // }

        return presetLoaded;
    }

    /**
     * 按钮排列。DialogX 没有全局开关，只能把 {@code globalStyle} 包一层，
     * 覆盖 {@code horizontalButtonOrder} / {@code verticalButtonOrder}；
     * 其余方法原样委托给当前预置样式，见 {@link DialogStyleProxy}。
     */
    private static void applyButtonOrder(@NonNull DialogThemeConfig config) {
        DialogXStyle base = DialogX.globalStyle;
        if (base == null) {
            // 还没加载过预置样式，先让 applyPresetStyle 负责
            return;
        }
        if (base instanceof DialogStyleProxy) {
            base = ((DialogStyleProxy) base).base();
        }
        DialogX.globalStyle = DialogStyleProxy.wrap(base, config.buttons());
    }

    /**
     * 只做预置样式加载，这是引入主题系统之前的行为，保持一条独立路径方便排查。
     */
    public static boolean applyPresetStyle() {
        try {
            DialogX.globalStyle = (DialogXStyle) Class.forName(Settings.getDialogTheme())
                    .getMethod("style").invoke(null);
            return true;
        } catch (Exception e) {
            Log.w(TAG, "加载对话框预置样式失败，回退 Material: " + Settings.getDialogTheme(), e);
            DialogX.globalStyle = MaterialStyle.style();
            return false;
        }
    }

    /**
     * 把主题包的覆盖值写进 DialogX 全局字段。
     *
     * <p>每次应用前先把可能被上一个主题改过的字段复位为 null，避免「换到没有
     * dialogx 段的主题后，还留着上一个主题的颜色」。
     */
    public static void applyOverrides(@NonNull Context context, @NonNull DialogThemeConfig config) {
        resetGlobalOverrides();

        // 背景色即使主题没写 dialogx 段也要设：
        // 弹窗叠在半透明面板上，若和面板同色就完全看不出边界。
        // ThemeResolver.Style.dialogBackground 会在主题未声明时，
        // 从面板色推导出一个明暗分得开的颜色。
        DialogX.backgroundColor = config.background() != null
                ? config.background()
                : ThemeResolver.Style.dialogBackground(context);

        if (!config.hasOverrides()) {
            return;
        }

        // 核对过 DialogX 0.0.50 的实际读取链路（见反汇编）：
        //   MessageDialog  <- DialogX.titleTextInfo / messageTextInfo / buttonTextInfo
        //   PopTip        <- DialogX.popTextInfo（不是 tipTextInfo！）
        //   TipDialog     <- DialogX.tipTextInfo
        // 之前只设了 tipTextInfo，导致暗色主题下 PopTip 仍是黑字。
        DialogX.titleTextInfo = textInfo(
                colorOr(context, R.color.theme_on_surface, config.title()),
                context, R.dimen.theme_text_title, config.titleSize());
        DialogX.messageTextInfo = textInfo(
                colorOr(context, R.color.theme_on_surface, config.text()),
                context, R.dimen.theme_text_body, config.bodySize());
        // 对话框类提示（TipDialog）
        DialogX.tipTextInfo = config.text() != null
                ? textInfo(config.text(), context, R.dimen.theme_text_body, config.bodySize())
                : null;
        // 浮层类提示（PopTip）—— 必须单独设，否则沿用预置样式的深色文字
        DialogX.popTextInfo = config.text() != null
                ? textInfo(config.text(), context, R.dimen.theme_text_body, config.bodySize())
                : null;

        // 按钮文字：ok / cancel 分开设。
        // buttonTextInfo 是通用兜底，okButtonTextInfo 是确定按钮的专用覆盖；
        // 取消按钮没有专属字段，只能靠 buttonTextInfo —— 所以只有主题显式声明
        // cancel 时才去动 buttonTextInfo，避免把确定按钮的颜色也拖下水。
        DialogX.buttonTextInfo = config.cancel() != null
                ? textInfo(config.cancel(), context, R.dimen.theme_text_button, config.buttonSize())
                : (config.ok() != null
                        ? textInfo(config.ok(), context, R.dimen.theme_text_button, config.buttonSize())
                        : null);
        DialogX.okButtonTextInfo = config.ok() != null
                ? textInfo(config.ok(), context, R.dimen.theme_text_button, config.buttonSize())
                : null;

        applyRadius(context, config);
    }

    /**
     * 复位主题可能改过的全局字段。
     *
     * <p>注意：这些字段在 {@code MyApplication.initDialogX} 之前都是 null，
     * 所以启动时调用本方法等价于「保持预置样式默认值」。
     */
    public static void resetGlobalOverrides() {
        DialogX.backgroundColor = null;
        DialogX.tipBackgroundColor = null;
        DialogX.tipProgressColor = null;
        DialogX.titleTextInfo = null;
        DialogX.messageTextInfo = null;
        DialogX.buttonTextInfo = null;
        // ⚠️ okButtonTextInfo 必须一起复位。
        // 它优先级高于 buttonTextInfo，漏掉的话会一直沿用上一个主题给的值，
        // 于是「新主题只声明了 cancel」时确定按钮仍是旧颜色 ——
        // 这正是教程弹窗右下按钮看不清的原因之一。
        DialogX.okButtonTextInfo = null;
        DialogX.tipTextInfo = null;
        DialogX.popTextInfo = null;
        DialogX.defaultMessageDialogBackgroundRadius = 0;
        DialogX.defaultBottomDialogBackgroundRadius = 0;
        DialogX.defaultFullScreenDialogBackgroundRadius = 0;
        DialogX.defaultWaitAndTipDialogBackgroundRadius = 0;
        DialogX.defaultPopMenuBackgroundRadius = 0;
        DialogX.defaultPopTipBackgroundRadius = 0;
        DialogX.defaultPopNotificationBackgroundRadius = 0;
    }

    /**
     * 圆角。DialogX 的圆角字段是像素，主题里写 dp，这里换算。
     * 未声明 {@code radius} 时不改（保持预置样式的默认圆角）。
     */
    private static void applyRadius(@NonNull Context context, @NonNull DialogThemeConfig config) {
        Float radiusDp = config.radius();
        if (radiusDp == null) {
            return;
        }
        int px = Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, radiusDp,
                context.getResources().getDisplayMetrics()));
        DialogX.defaultMessageDialogBackgroundRadius = px;
        DialogX.defaultBottomDialogBackgroundRadius = px;
        DialogX.defaultFullScreenDialogBackgroundRadius = px;
        DialogX.defaultWaitAndTipDialogBackgroundRadius = px;
        DialogX.defaultPopMenuBackgroundRadius = px;
        DialogX.defaultPopTipBackgroundRadius = px;
        DialogX.defaultPopNotificationBackgroundRadius = px;
    }

    // ------------------------------------------------------------------ 工具

    @Nullable
    private static TextInfo textInfo(@Nullable Integer color, @NonNull Context context,
                                     int fallbackSizeRes, @Nullable Float sizeDpOrSp) {
        if (color == null && sizeDpOrSp == null) {
            return null;
        }
        TextInfo info = new TextInfo();
        if (color != null) {
            info.setFontColor(color);
        }
        info.setFontSize(resolveFontSizePx(context, fallbackSizeRes, sizeDpOrSp));
        info.setFontSizeUnit(TextInfo.FONT_SIZE_UNIT.PX);
        return info;
    }

    /**
     * 算出字号对应的像素值。
     *
     * <p>⚠️ 这里踩过一个坑：{@code TypedValue.complexToFloat(dimen.data)} 返回的
     * 是 dimen 的「数值部分」（比如 15sp 得到 15），**不是像素**。直接把它当 PX
     * 传给 DialogX，在 3.5x 密度屏上就是 15px —— 只有正常字号的 3.5 分之一，
     * 表现为「弹窗按钮文字小到看不清」。
     *
     * <p>正确做法：sp 走 {@code applyDimension(COMPLEX_UNIT_SP)}（带上系统字体缩放），
     * 主题里显式写的数值也按 sp 处理（与人视觉预期一致）。
     */
    private static int resolveFontSizePx(@NonNull Context context, int fallbackSizeRes,
                                         @Nullable Float sizeSp) {
        DisplayMetrics dm = context.getResources().getDisplayMetrics();
        if (sizeSp != null) {
            return Math.round(TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_SP, sizeSp, dm));
        }
        // fallback 是资源里的 dimen（单位 sp）：complexToFloat 只取数值部分，
        // 必须再按 SP 换算成像素，否则又会退化成「15px」这种极小字号。
        TypedValue tv = new TypedValue();
        context.getResources().getValue(fallbackSizeRes, tv, true);
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_SP, TypedValue.complexToFloat(tv.data), dm));
    }

    private static int colorOr(@NonNull Context context, int res, @Nullable Integer override) {
        if (override != null) {
            return override;
        }
        return context.getResources().getColor(res, null);
    }

    /** 读当前主题的 manifest.json；读不到返回 null（调用方按「未声明」处理） */
    @Nullable
    private static String readManifest(@NonNull Context context) {
        java.io.File file = new Settings.ThemeSettings().getThemeManifestFile();
        if (!file.isFile()) {
            return null;
        }
        try {
            return new String(java.nio.file.Files.readAllBytes(file.toPath()),
                    java.nio.charset.StandardCharsets.UTF_8);
        } catch (Exception e) {
            Log.w(TAG, "读取主题 manifest 失败: " + file, e);
            return null;
        }
    }

    /** 主题是否声明了 dialogx 段（用于设置页提示 / 调试） */
    public static boolean currentThemeDeclaresDialogX(@NonNull Context context) {
        return ThemeSpec.parse(readManifest(context)).hasDialogX();
    }
}
