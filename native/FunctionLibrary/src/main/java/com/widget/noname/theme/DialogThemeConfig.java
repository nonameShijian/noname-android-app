package com.widget.noname.theme;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Map;

/**
 * 主题包里 {@code dialogx} 段的解析结果。
 *
 * <p>主题包在 {@code manifest.json} 里声明一段 {@code dialogx}，取值范围见
 * {@link #KEYS}；没声明的项继承 {@code baseStyle} 指定的预置 DialogX 样式。
 *
 * <pre>
 * "dialogx": {
 *   "baseStyle": "material",
 *   "colors":  { "background": "@surface", "text": "@on_surface", ... },
 *   "dimens":  { "radius": 12, "titleSize": 17, ... },
 *   "buttons": "horizontal"
 * }
 * </pre>
 *
 * <p>为什么只做「取值」而不是继承 {@code MaterialStyle} 造一个新样式类：
 * DialogX 的样式取值全是 {@code int}，而且都在实例创建时就固定下来；用
 * 全局覆盖（见 {@link com.widget.noname.MyApplication#applyDialogTheme()}）
 * 的方式不需要继承任何预置样式类，{@code baseStyle} 选哪个都不影响这里。
 *
 * <p>纯解析，无 Android 依赖，可直接单元测试。
 */
public final class DialogThemeConfig {

    /** baseStyle 可选值 */
    public static final String BASE_MATERIAL = "material";
    public static final String BASE_IOS = "ios";
    public static final String BASE_MIUI = "miui";

    public static final String BUTTONS_HORIZONTAL = "horizontal";
    public static final String BUTTONS_VERTICAL = "vertical";

    /** 允许的颜色键。值与 {@link DialogThemeResolver} 的取色顺序一一对应 */
    public static final String COLOR_BACKGROUND = "background";
    public static final String COLOR_TEXT = "text";
    public static final String COLOR_TITLE = "title";
    public static final String COLOR_TIP = "tip";
    public static final String COLOR_OK = "ok";
    public static final String COLOR_CANCEL = "cancel";
    public static final String COLOR_SPLIT = "split";
    public static final String COLOR_DIVIDER = "divider";
    public static final String COLOR_MASK = "mask";

    /** 允许的尺寸键（dp / sp 数值部分） */
    public static final String DIMEN_RADIUS = "radius";
    public static final String DIMEN_TITLE_SIZE = "titleSize";
    public static final String DIMEN_BODY_SIZE = "bodySize";
    public static final String DIMEN_BUTTON_SIZE = "buttonSize";

    private static final DialogThemeConfig EMPTY = new DialogThemeConfig(null);

    private final String baseStyle;
    private final String buttons;
    private final Integer background;
    private final Integer textColor;
    private final Integer titleColor;
    private final Integer tipColor;
    private final Integer okColor;
    private final Integer cancelColor;
    private final Integer splitColor;
    private final Integer dividerColor;
    private final Integer maskColor;
    private final Float radius;
    private final Float titleSize;
    private final Float bodySize;
    private final Float buttonSize;
    private final boolean declared;

    private DialogThemeConfig(@Nullable ThemeSpec spec) {
        if (spec == null || !spec.hasDialogX()) {
            baseStyle = null;
            buttons = null;
            background = textColor = titleColor = tipColor = null;
            okColor = cancelColor = splitColor = dividerColor = maskColor = null;
            radius = titleSize = bodySize = buttonSize = null;
            declared = false;
            return;
        }
        baseStyle = spec.dialogXText("baseStyle");
        buttons = spec.dialogXText("buttons");
        background = spec.dialogXColor(COLOR_BACKGROUND);
        textColor = spec.dialogXColor(COLOR_TEXT);
        titleColor = spec.dialogXColor(COLOR_TITLE);
        tipColor = spec.dialogXColor(COLOR_TIP);
        okColor = spec.dialogXColor(COLOR_OK);
        cancelColor = spec.dialogXColor(COLOR_CANCEL);
        splitColor = spec.dialogXColor(COLOR_SPLIT);
        dividerColor = spec.dialogXColor(COLOR_DIVIDER);
        maskColor = spec.dialogXColor(COLOR_MASK);
        radius = spec.dialogXDimen(DIMEN_RADIUS);
        titleSize = spec.dialogXDimen(DIMEN_TITLE_SIZE);
        bodySize = spec.dialogXDimen(DIMEN_BODY_SIZE);
        buttonSize = spec.dialogXDimen(DIMEN_BUTTON_SIZE);
        declared = true;
    }

    /**
     * 从主题解析结果里取出 dialogx 段。
     *
     * @param spec 当前主题；为 null 或没有 dialogx 段时返回 {@link #none()}
     */
    @NonNull
    public static DialogThemeConfig from(@Nullable ThemeSpec spec) {
        if (spec == null || !spec.hasDialogX()) {
            return EMPTY;
        }
        return new DialogThemeConfig(spec);
    }

    /** 空配置：主题什么都没声明，全部取预置样式 */
    @NonNull
    public static DialogThemeConfig none() {
        return EMPTY;
    }

    /** 主题是否声明了 dialogx 段 */
    public boolean isDeclared() {
        return declared;
    }

    /** 主题声明的基底样式；null 表示用默认的 Material */
    @Nullable
    public String baseStyle() {
        return baseStyle;
    }

    /**
     * 按钮排列：{@link #BUTTONS_HORIZONTAL} / {@link #BUTTONS_VERTICAL}；
     * null 表示用基底样式的默认排列。
     */
    @Nullable
    public String buttons() {
        if (BUTTONS_HORIZONTAL.equals(buttons) || BUTTONS_VERTICAL.equals(buttons)) {
            return buttons;
        }
        return null;
    }

    @Nullable
    public Integer background() {
        return background;
    }

    @Nullable
    public Integer text() {
        return textColor;
    }

    @Nullable
    public Integer title() {
        return titleColor;
    }

    @Nullable
    public Integer tip() {
        return tipColor;
    }

    @Nullable
    public Integer ok() {
        return okColor;
    }

    @Nullable
    public Integer cancel() {
        return cancelColor;
    }

    @Nullable
    public Integer split() {
        return splitColor;
    }

    @Nullable
    public Integer divider() {
        return dividerColor;
    }

    @Nullable
    public Integer mask() {
        return maskColor;
    }

    @Nullable
    public Float radius() {
        return radius;
    }

    @Nullable
    public Float titleSize() {
        return titleSize;
    }

    @Nullable
    public Float bodySize() {
        return bodySize;
    }

    @Nullable
    public Float buttonSize() {
        return buttonSize;
    }

    /** 是否有任何非默认取值的字段，用于日志 / 调试 */
    public boolean hasOverrides() {
        return background != null || textColor != null || titleColor != null || tipColor != null
                || okColor != null || cancelColor != null || splitColor != null
                || dividerColor != null || maskColor != null
                || radius != null || titleSize != null || bodySize != null || buttonSize != null
                || baseStyle != null || buttons() != null;
    }

    /** 主题声明了哪些颜色键（调试 / 主题编辑器用） */
    @NonNull
    public static Map<String, String> knownColorKeys() {
        return java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<String, String>() {{
            put(COLOR_BACKGROUND, "对话框背景色");
            put(COLOR_TEXT, "正文文字色");
            put(COLOR_TITLE, "标题文字色");
            put(COLOR_TIP, "提示文字色");
            put(COLOR_OK, "确定按钮文字色");
            put(COLOR_CANCEL, "取消按钮文字色");
            put(COLOR_SPLIT, "按钮分隔线");
            put(COLOR_DIVIDER, "菜单分隔线");
            put(COLOR_MASK, "遮罩");
        }});
    }
}
