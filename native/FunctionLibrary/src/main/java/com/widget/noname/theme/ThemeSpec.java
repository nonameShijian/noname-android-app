package com.widget.noname.theme;

import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 主题包 manifest.json 的「声明式」解析结果。
 *
 * <p>主题包从「约定路径」升级为「声明式规范」：颜色、尺寸、字体、图片、
 * 组件外观都在 {@code manifest.json} 里声明，取值由 {@link ThemeResolver}
 * 统一读取，界面代码不再硬编码颜色。
 *
 * <p>硬限制（不要试图绕开）：Android 的 {@code @color/xxx}、{@code @dimen/xxx}
 * 是编译期资源，运行时改不了，{@code ContextThemeWrapper} 也只能切换编译期
 * 已存在的主题。所以所有可定制项都必须由代码设置、值从主题文件读。
 *
 * <p>三条设计约束：
 * <ul>
 *   <li><b>所有字段可选</b>：缺了走内置默认值，旧主题包继续能用。</li>
 *   <li><b>支持 {@code @xxx} 引用</b>：组件里写 {@code "@primary"} 复用全局颜色，
 *       改一处全部联动；解析时带循环引用防护。</li>
 *   <li><b>值无效就回退</b>：色值格式错、dimen 不是数字、图片文件不存在，
 *       一律回退到调用方给的 fallback，不抛异常、不给界面留空白。</li>
 * </ul>
 *
 * <p>本类只管「解析」，不含任何设备相关逻辑，可直接单元测试。
 */
public final class ThemeSpec {

    private static final String TAG = "ThemeSpec";

    /** 单字段解析的递归上限，用于 @引用（一层套一层） */
    private static final int MAX_REFERENCE_DEPTH = 8;

    /** 全空的主题（「默认主题」或主题包缺失时使用），所有取值都走 fallback */
    private static final ThemeSpec EMPTY = new ThemeSpec();

    private final String name;
    private final String version;
    private final String author;
    private final String description;
    private final long minAppVersion;
    private final String icon;

    private final Map<String, String> colors;
    /** 深色（夜间）色板的覆盖值；空表示主题只声明了一套浅色 */
    private final Map<String, String> darkColors;
    private final Map<String, Float> dimens;
    private final Map<String, String> typography;
    private final Map<String, String> images;
    private final Map<String, String> sounds;
    private final Map<String, Map<String, String>> components;
    private final List<String> previews;
    /** dialogx 段：colors / dimens 两子对象 + baseStyle / buttons 两个字段，原样保存 */
    private final JSONObject dialogX;

    private ThemeSpec() {
        this(null, null, null, null, 0, null,
                new HashMap<>(), new HashMap<>(), new HashMap<>(), new HashMap<>(),
                new HashMap<>(), new HashMap<>(), new HashMap<>(), new java.util.ArrayList<>(),
                null);
    }

    private ThemeSpec(String name, String version, String author, String description,
                      long minAppVersion, String icon,
                      Map<String, String> colors, Map<String, String> darkColors,
                      Map<String, Float> dimens,
                      Map<String, String> typography, Map<String, String> images,
                      Map<String, String> sounds,
                      Map<String, Map<String, String>> components, List<String> previews,
                      JSONObject dialogX) {
        this.name = name;
        this.version = version;
        this.author = author;
        this.description = description;
        this.minAppVersion = minAppVersion;
        this.icon = icon;
        this.colors = colors;
        this.darkColors = darkColors;
        this.dimens = dimens;
        this.typography = typography;
        this.images = images;
        this.sounds = sounds;
        this.components = components;
        this.previews = previews;
        this.dialogX = dialogX;
    }

    @NonNull
    public static ThemeSpec empty() {
        return EMPTY;
    }

    @Nullable
    public static ThemeSpec parse(@Nullable String json) {
        if (json == null || json.trim().isEmpty()) {
            return EMPTY;
        }
        JSONObject root;
        try {
            root = JSONObject.parseObject(json);
        } catch (Exception e) {
            Log.w(TAG, "manifest.json 不是合法 JSON，按无主题处理", e);
            return EMPTY;
        }
        return parse(root);
    }

    @NonNull
    public static ThemeSpec parse(@Nullable JSONObject root) {
        if (root == null) {
            return EMPTY;
        }
        // 色值与尺寸可以先放原始字符串，引用解析在读取时才做（见 valueOf）
        Map<String, String> colors = toStringMap(root.getJSONObject("colors"));
        Map<String, String> darkColors = toStringMap(root.getJSONObject("colors_dark"));
        Map<String, Float> dimens = new HashMap<>();
        addDimens(dimens, root.getJSONObject("dimens"), "");
        Map<String, String> typography = toStringMap(root.getJSONObject("typography"));
        Map<String, String> images = toStringMap(root.getJSONObject("images"));
        Map<String, String> sounds = toStringMap(root.getJSONObject("sounds"));
        Map<String, Map<String, String>> components = new HashMap<>();
        JSONObject rawComponents = root.getJSONObject("components");
        if (rawComponents != null) {
            for (String key : rawComponents.keySet()) {
                components.put(key, toStringMap(rawComponents.getJSONObject(key)));
            }
        }
        return new ThemeSpec(
                root.getString("name"),
                root.getString("version"),
                root.getString("author"),
                root.getString("description"),
                root.getLongValue("minAppVersion"),
                root.getString("icon"),
                colors, darkColors, dimens, typography, images, sounds, components,
                toStringList(root.getJSONArray("preview")),
                root.getJSONObject("dialogx"));
    }

    // ---------------------------------------------------------------- 元信息

    @Nullable
    public String getName() {
        return name;
    }

    @Nullable
    public String getVersion() {
        return version;
    }

    @Nullable
    public String getAuthor() {
        return author;
    }

    @Nullable
    public String getDescription() {
        return description;
    }

    /**
     * 主题要求的应用最小版本号。大于当前应用版本时，说明主题在旧版本上
     * 可能出现元素缺失，界面应给出提示；这里只提供判断依据，不主动拦截。
     */
    public long getMinAppVersion() {
        return minAppVersion;
    }

    /**
     * manifest 里声明的图标资源名。图标是通过 {@code setComponentEnabledSetting}
     * 切换的预置图标，因此是资源名而不是文件路径。
     */
    @Nullable
    public String getIcon() {
        return icon;
    }

    @NonNull
    public List<String> getPreviews() {
        return previews;
    }

    public boolean isEmpty() {
        return colors.isEmpty() && dimens.isEmpty() && typography.isEmpty()
                && images.isEmpty() && sounds.isEmpty() && components.isEmpty();
    }

    // ------------------------------------------------------------ 日夜模式

    /**
     * 切换到深色（夜间）色板。
     *
     * <p>主题包可以同时声明 {@code colors}（浅色）与 {@code colors_dark}（深色）：
     * <pre>
     * "colors":      { "surface": "#FFFFFF", "on_surface": "#DE000000" },
     * "colors_dark": { "surface": "#1E1E1E", "on_surface": "#F0F0F0" }
     * </pre>
     *
     * <p>合并规则是<b>逐键覆盖</b>而不是整体替换：{@code colors_dark} 里没写的键
     * 继续沿用 {@code colors}。这样主题作者只补「夜间需要变的那几个颜色」即可，
     * 不必把整份色板抄一遍 —— 少写就容易少错，也不会因为漏写一个键
     * 导致夜间继承到浅色值。
     *
     * <p>返回新的实例而不是就地修改：{@link ThemeResolver} 会把浅色/深色两份
     * 都缓存着，随系统 uiMode 切换取用，不能互相污染。
     */
    @NonNull
    public ThemeSpec withDarkColors() {
        if (darkColors.isEmpty()) {
            return this;
        }
        Map<String, String> merged = new HashMap<>(colors);
        merged.putAll(darkColors);
        return new ThemeSpec(name, version, author, description, minAppVersion, icon,
                merged, darkColors, dimens, typography, images, sounds, components, previews, dialogX);
    }

    /** 主题是否声明了独立的深色色板 */
    public boolean hasDarkColors() {
        return !darkColors.isEmpty();
    }

    // ------------------------------------------------------------ 颜色查询

    /**
     * 取颜色，支持 {@code @xxx} 引用。
     *
     * @return 解析出的 ARGB；键不存在、引用断裂或格式非法时返回 null
     */
    @Nullable
    public Integer color(@Nullable String key) {
        if (key == null) {
            return null;
        }
        return resolveColor(key);
    }

    /** 取颜色。{@code key} 可为普通键名或 {@code @引用}，也可以直接是字面色值（如 {@code "#333333"}） */
    @Nullable
    public Integer colorValue(@Nullable String value) {
        if (value == null) {
            return null;
        }
        if (value.startsWith("#")) {
            return parseColor(value);
        }
        String key = value.startsWith("@") ? value.substring(1) : value;
        return color(key);
    }

    @Nullable
    private Integer resolveColor(String key) {
        return resolveColorAt(key, 0);
    }

    /**
     * 沿 {@code @引用} 往下找字面色值。{@code depth} 限制层数，
     * 防止 {@code a -> b -> a} 这种循环引用把线程卡死。
     */
    @Nullable
    private Integer resolveColorAt(String key, int depth) {
        if (depth > MAX_REFERENCE_DEPTH) {
            Log.w(TAG, "颜色引用层级过深（疑似循环引用）: " + key);
            return null;
        }
        String raw = colors.get(key);
        if (raw == null) {
            if (depth > 0) {
                Log.d(TAG, "颜色引用断裂: @" + key);
            }
            return null;
        }
        if (raw.startsWith("#")) {
            return parseColor(raw);
        }
        if (raw.startsWith("@")) {
            return resolveColorAt(raw.substring(1), depth + 1);
        }
        Log.d(TAG, "无法识别的色值: " + key + " = " + raw);
        return null;
    }

    /**
     * 解析 {@code #RGB} / {@code #ARGB} / {@code #RRGGBB} / {@code #AARRGGBB}。
     * 不接受 CSS 语法之外的东西，宁可回退也不猜。
     */
    @Nullable
    static Integer parseColor(@NonNull String value) {
        String hex = value.startsWith("#") ? value.substring(1) : value;
        try {
            switch (hex.length()) {
                case 3: { // #RGB，A 恒为不透明
                    int r = Integer.parseInt(hex.substring(0, 1), 16) * 17;
                    int g = Integer.parseInt(hex.substring(1, 2), 16) * 17;
                    int b = Integer.parseInt(hex.substring(2, 3), 16) * 17;
                    return 0xFF000000 | ((r << 16) | (g << 8) | b);
                }
                case 4: { // #ARGB，A 是「不透明度」，0xF = 不透明
                    int a = Integer.parseInt(hex.substring(0, 1), 16) * 17;
                    int r = Integer.parseInt(hex.substring(1, 2), 16) * 17;
                    int g = Integer.parseInt(hex.substring(2, 3), 16) * 17;
                    int b = Integer.parseInt(hex.substring(3, 4), 16) * 17;
                    return (a << 24) | (r << 16) | (g << 8) | b;
                }
                case 6: // #RRGGBB
                    return 0xFF000000 | Integer.parseInt(hex, 16);
                case 8: // #AARRGGBB
                    // 十六进制补码：parseLong 得正数，强转 int 得到正确的负数 ARGB
                    return (int) Long.parseLong(hex, 16);
                default:
                    Log.d(TAG, "色值长度不合法: " + value);
                    return null;
            }
        } catch (NumberFormatException e) {
            Log.d(TAG, "色值解析失败: " + value, e);
            return null;
        }
    }

    // ------------------------------------------------------------ 尺寸查询

    /**
     * 取尺寸（dp 或 sp 的数值部分，即资源里的原始值）。
     *
     * @return 数值；键不存在或引用断裂时返回 null
     */
    @Nullable
    public Float dimen(@Nullable String key) {
        if (key == null) {
            return null;
        }
        return dimens.get(key);
    }

    /** 取尺寸，{@code value} 可为键名、{@code @引用} 或字面数字（如 {@code "12"}） */
    @Nullable
    public Float dimenValue(@Nullable String value) {
        if (value == null) {
            return null;
        }
        if (value.startsWith("@")) {
            return dimen(value.substring(1));
        }
        try {
            return Float.parseFloat(value);
        } catch (NumberFormatException e) {
            return dimen(value);
        }
    }

    // ------------------------------------------------------ 字体 / 图片 / 音效

    @Nullable
    public String typography(@Nullable String key) {
        return key == null ? null : typography.get(key);
    }

    /**
     * 字体文件相对主题包根目录的路径（如 {@code fonts/xxx.ttf}）。
     * 是否能加载由调用方判断，本类只负责给路径。
     */
    @Nullable
    public String fontFile() {
        return typography.get("font_file");
    }

    @Nullable
    public String image(@Nullable String key) {
        return key == null ? null : images.get(key);
    }

    @Nullable
    public String sound(@Nullable String key) {
        return key == null ? null : sounds.get(key);
    }

    // ------------------------------------------------------------ 组件外观

    /**
     * 组件属性查询，例如 {@code component("button", "bg")}。
     * 返回值可能是 {@code @primary} 这类引用，需要再经 {@link #colorValue} /
     * {@link #dimenValue} 解析。
     */
    @Nullable
    public String component(@Nullable String component, @Nullable String property) {
        if (component == null || property == null) {
            return null;
        }
        Map<String, String> attrs = components.get(component);
        return attrs == null ? null : attrs.get(property);
    }

    /** 组件颜色属性，一步到位解析引用；没声明则返回 null */
    @Nullable
    public Integer componentColor(@Nullable String component, @Nullable String property) {
        return colorValue(component(component, property));
    }

    /** 组件尺寸属性，一步到位解析引用；没声明则返回 null */
    @Nullable
    public Float componentDimen(@Nullable String component, @Nullable String property) {
        return dimenValue(component(component, property));
    }

    /**
     * 列出所有已声明的颜色键，供设置页 / 主题编辑器展示与调试。
     */
    @NonNull
    public Map<String, String> colors() {
        return new HashMap<>(colors);
    }

    // ------------------------------------------------------------ DialogX

    /** 主题包是否声明了 {@code dialogx} 段 */
    public boolean hasDialogX() {
        return dialogX != null && !dialogX.isEmpty();
    }

    /**
     * 取 {@code dialogx} 段里的顶层文本字段，如 {@code baseStyle} / {@code buttons}。
     * 注意 {@code colors} / {@code dimens} 是子对象，不走这里。
     */
    @Nullable
    public String dialogXText(@Nullable String field) {
        if (dialogX == null || field == null) {
            return null;
        }
        Object v = dialogX.get(field);
        return v instanceof String ? (String) v : null;
    }

    /**
     * 取 {@code dialogx.colors} 里的一项，支持 {@code @primary} 这类引用。
     *
     * @return 解析后的 ARGB；未声明或引用断裂返回 null
     */
    @Nullable
    public Integer dialogXColor(@Nullable String key) {
        if (dialogX == null || key == null) {
            return null;
        }
        JSONObject dialogColors = dialogX.getJSONObject("colors");
        if (dialogColors == null) {
            return null;
        }
        Object raw = dialogColors.get(key);
        if (raw == null) {
            return null;
        }
        return colorValue(String.valueOf(raw));
    }

    /** 取 {@code dialogx.dimens} 里的一项，支持 {@code @corner_radius} 这类引用 */
    @Nullable
    public Float dialogXDimen(@Nullable String key) {
        if (dialogX == null || key == null) {
            return null;
        }
        JSONObject dialogDimens = dialogX.getJSONObject("dimens");
        if (dialogDimens == null) {
            return null;
        }
        Object raw = dialogDimens.get(key);
        if (raw == null) {
            return null;
        }
        String text = String.valueOf(raw);
        if (text.startsWith("@")) {
            return dimen(text.substring(1));
        }
        return toFloat(raw);
    }

    // ------------------------------------------------------------ 辅助方法

    private static Map<String, String> toStringMap(@Nullable JSONObject object) {
        Map<String, String> out = new HashMap<>();
        if (object == null) {
            return out;
        }
        for (String key : object.keySet()) {
            Object v = object.get(key);
            if (v != null) {
                out.put(key, String.valueOf(v));
            }
        }
        return out;
    }

    /**
     * dimen 段允许嵌套（{@code components.button.corner} 这种写法并不存在，
     * 但允许 {@code dimens} 里套一层分组以保持可读），这里展平成
     * {@code 组名.键名}。
     */
    private static void addDimens(Map<String, Float> out, @Nullable JSONObject object, String prefix) {
        if (object == null) {
            return;
        }
        for (String key : object.keySet()) {
            Object v = object.get(key);
            if (v instanceof JSONObject) {
                addDimens(out, (JSONObject) v, prefix + key + ".");
                continue;
            }
            Float f = toFloat(v);
            if (f == null) {
                Log.d(TAG, "dimen 不是数字，已忽略: " + prefix + key + " = " + v);
                continue;
            }
            out.put(prefix + key, f);
        }
    }

    @Nullable
    private static Float toFloat(@Nullable Object v) {
        if (v instanceof Number) {
            return ((Number) v).floatValue();
        }
        try {
            return Float.parseFloat(String.valueOf(v));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static List<String> toStringList(@Nullable JSONArray array) {
        List<String> out = new java.util.ArrayList<>();
        if (array == null) {
            return out;
        }
        for (int i = 0; i < array.size(); i++) {
            String s = array.getString(i);
            if (s != null) {
                out.add(s);
            }
        }
        return out;
    }
}
