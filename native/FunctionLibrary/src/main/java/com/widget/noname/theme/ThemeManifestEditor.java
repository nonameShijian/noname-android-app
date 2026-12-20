package com.widget.noname.theme;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import com.alibaba.fastjson.serializer.SerializerFeature;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 主题编辑器对 manifest 的「读→改→写」。
 *
 * <h3>为什么单独一个类</h3>
 *
 * 编辑器要改的是用户自己的主题包，改坏了很难排查。所以把所有写操作收敛到
 * 一个纯逻辑类里：不碰界面、不碰文件 IO，只处理 JSON 字符串，可以直接单测。
 *
 * <h3>两条硬约束</h3>
 *
 * <ul>
 *   <li><b>只改认识的键，其余原样保留。</b>
 *     用户可能手写了 {@code images} / {@code sounds} / {@code components} /
 *     {@code preview} 等编辑器还不支持的段，保存时绝不能把它们丢掉。</li>
 *   <li><b>删掉某个键就真的删掉。</b>
 *     不能留一个 null 在那儿 —— {@code ThemeSpec} 会把它当成「声明了但值非法」。</li>
 * </ul>
 *
 * <p>纯逻辑，无 Android 依赖，可直接单元测试。
 */
public final class ThemeManifestEditor {

    private ThemeManifestEditor() {
    }

    /** 浅色色板所在段名 */
    public static final String SECTION_COLORS = "colors";
    /** 深色色板所在段名 */
    public static final String SECTION_COLORS_DARK = "colors_dark";
    public static final String SECTION_DIMENS = "dimens";
    public static final String SECTION_TYPOGRAPHY = "typography";
    /** 音效段：键为 click / success / error，值为相对主题包根目录的路径 */
    public static final String SECTION_SOUNDS = "sounds";

    /**
     * 把一次颜色修改写进 manifest 字符串。
     *
     * @param json    原始 manifest（可为 null / 空，会当作空对象）
     * @param section {@link #SECTION_COLORS} 或 {@link #SECTION_COLORS_DARK}
     * @param key     颜色键，如 {@code "primary"}
     * @param argb    新的 ARGB 值；传 null 表示删除该键
     * @return 新的 manifest 文本
     */
    @NonNull
    public static String putColor(@Nullable String json, @NonNull String section,
                                  @NonNull String key, @Nullable Integer argb) {
        JSONObject root = parseOrEmpty(json);
        if (argb == null) {
            removeFromSection(root, section, key);
        } else {
            sectionOf(root, section).put(key, toHex(argb));
        }
        return toText(root);
    }

    /** 修改数值项（dimens / typography），null 表示删除 */
    @NonNull
    public static String putNumber(@Nullable String json, @NonNull String section,
                                   @NonNull String key, @Nullable Number value) {
        JSONObject root = parseOrEmpty(json);
        if (value == null) {
            removeFromSection(root, section, key);
        } else {
            sectionOf(root, section).put(key, value);
        }
        return toText(root);
    }

    /** 修改顶层字符串字段（name / author / version / description / icon） */
    @NonNull
    public static String putText(@Nullable String json, @NonNull String key, @Nullable String value) {
        JSONObject root = parseOrEmpty(json);
        if (value == null) {
            root.remove(key);
        } else {
            root.put(key, value);
        }
        return toText(root);
    }

    /**
     * 修改某个段内的字符串字段（如 {@code sounds.click}）。
     *
     * <p>value 为 null 时删掉该键；段变空时整段一起删掉 ——
     * 留一个空的 {@code "sounds": {}} 没有意义，也容易让人以为配了东西。
     */
    @NonNull
    public static String putSectionText(@Nullable String json, @NonNull String section,
                                        @NonNull String key, @Nullable String value) {
        JSONObject root = parseOrEmpty(json);
        if (value == null) {
            JSONObject sec = root.getJSONObject(section);
            if (sec != null) {
                sec.remove(key);
                if (sec.isEmpty()) {
                    root.remove(section);
                }
            }
        } else {
            sectionOf(root, section).put(key, value);
        }
        return toText(root);
    }

    /**
     * 把 ARGB 写成主题包用的 {@code #RRGGBB} 或 {@code #AARRGGBB}。
     *
     * <p>完全透明时仍要保留 alpha，否则「把某个颜色设成完全透明」会变成不透明黑。
     * 不透明色省掉 alpha 两位，读起来和手写的一致。
     */
    @NonNull
    public static String toHex(int argb) {
        int alpha = (argb >>> 24) & 0xFF;
        if (alpha == 0xFF) {
            return String.format("#%06X", argb & 0xFFFFFF);
        }
        return String.format("#%08X", argb);
    }

    /**
     * 读出当前 manifest 里某个色板的原始文本值（用于编辑器回显）。
     *
     * <p>返回的是<b>原始字符串</b>而不是解析后的颜色：用户可能写的是
     * {@code "@primary"} 这样的引用，编辑框应该原样显示，而不是显示解析结果 ——
     * 否则一保存就把引用改成字面色，失去了联动的意义。
     */
    @Nullable
    public static String rawValue(@Nullable String json, @NonNull String section, @NonNull String key) {
        JSONObject root = parseOrEmpty(json);
        JSONObject sec = root.getJSONObject(section);
        if (sec == null) {
            return null;
        }
        Object v = sec.get(key);
        return v == null ? null : String.valueOf(v);
    }

    /** manifest 顶层字符串字段（name / author / version / description / icon） */
    @Nullable
    public static String topLevelValue(@Nullable String json, @NonNull String key) {
        Object v = parseOrEmpty(json).get(key);
        return v == null ? null : String.valueOf(v);
    }

    /** manifest 里当前声明的全部颜色键（浅色 + 深色），按出现顺序 */
    @NonNull
    public static Map<String, String> rawSection(@Nullable String json, @NonNull String section) {        Map<String, String> out = new LinkedHashMap<>();
        JSONObject sec = parseOrEmpty(json).getJSONObject(section);
        if (sec == null) {
            return out;
        }
        for (String key : sec.keySet()) {
            Object v = sec.get(key);
            if (v != null) {
                out.put(key, String.valueOf(v));
            }
        }
        return out;
    }

    // ---------------------------------------------------------------- 内部

    @NonNull
    private static JSONObject parseOrEmpty(@Nullable String json) {
        if (json == null || json.trim().isEmpty()) {
            return new JSONObject(true);
        }
        try {
            JSONObject parsed = JSON.parseObject(json);
            return parsed != null ? parsed : new JSONObject(true);
        } catch (Exception e) {
            // 原文件坏了也不要把它整个清空：交给上层提示，这里退回空对象避免崩溃
            return new JSONObject(true);
        }
    }

    @NonNull
    private static JSONObject sectionOf(@NonNull JSONObject root, @NonNull String section) {
        JSONObject sec = root.getJSONObject(section);
        if (sec == null) {
            sec = new JSONObject(true);
            root.put(section, sec);
        }
        return sec;
    }

    private static void removeFromSection(@NonNull JSONObject root, @NonNull String section,
                                          @NonNull String key) {
        JSONObject sec = root.getJSONObject(section);
        if (sec == null) {
            return;
        }
        sec.remove(key);
        // 段被删空了就一起去掉，避免留下一个空的 "colors_dark": {}
        if (sec.isEmpty()) {
            root.remove(section);
        }
    }

    @NonNull
    private static String toText(@NonNull JSONObject root) {
        // 用 PrettyFormat 而不是压缩输出：这个文件是给人看和手改的
        return JSON.toJSONString(root, SerializerFeature.PrettyFormat,
                SerializerFeature.WriteMapNullValue);
    }
}
