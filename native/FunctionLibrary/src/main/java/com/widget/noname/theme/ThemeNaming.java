package com.widget.noname.theme;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import com.alibaba.fastjson.serializer.SerializerFeature;

/**
 * 主题包名字的校验与去重。
 *
 * <p>主题名同时是 {@code files/theme_package/} 下的<b>目录名</b>，
 * 所以不能随便填：带 {@code /} 或 {@code ..} 会写到目录之外去，
 * 重名会覆盖已有主题。这些规则都放这里，新增主题时统一走一遍。
 *
 * <p>纯逻辑，无 Android 依赖，可直接单元测试。
 */
public final class ThemeNaming {

    /** Windows / Android 上都不适合做目录名的字符 */
    private static final String ILLEGAL_CHARS = "\\/:*?\"<>|";

    /** 名字长度上限，避免超出文件系统的单段上限 */
    public static final int MAX_LENGTH = 40;

    private ThemeNaming() {
    }

    /**
     * 校验一个想用的主题名。
     *
     * <p>先交给 so 做权威判定（名字直接当目录名用，是文件系统安全边界），
     * so 不可用时退回下面的 Java 规则 —— 两边的规则必须保持一致，
     * 改动时两边都要改。
     *
     * @return null 表示合法；否则返回不适合做目录名的原因（可直接显示给用户）
     */
    @Nullable
    public static String invalidReason(@Nullable String name) {
        if (name == null || name.trim().isEmpty()) {
            return "名字不能为空";
        }
        String trimmed = name.trim();
        // so 判定：0 合法。so 不可用（单测环境 / 加载失败）时直接走 Java 规则。
        Integer nativeVerdict = nativeCheck(trimmed);
        if (nativeVerdict != null && nativeVerdict != 0) {
            return describeIllegal(trimmed);
        }
        return javaInvalidReason(trimmed);
    }

    /**
     * 交给 so 判定；so 不可用时返回 null。
     *
     * <p>结果缓存「so 是否可用」，避免每个名字都触发一次加载尝试。
     */
    @Nullable
    private static Integer nativeCheck(@NonNull String trimmed) {
        if (!nativeReady()) {
            return null;
        }
        try {
            return new com.widget.noname.nativelib.NativeLib().checkThemeName(trimmed);
        } catch (Throwable t) {
            return null;
        }
    }

    private static volatile Boolean sNativeReady;

    private static boolean nativeReady() {
        if (sNativeReady == null) {
            synchronized (ThemeNaming.class) {
                if (sNativeReady == null) {
                    // so 是否随包提供：lib/<abi>/libnativelib.so
                    try {
                        String mapPath = System.mapLibraryName("nativelib");
                        String abi = android.os.Build.SUPPORTED_ABIS[0];
                        sNativeReady = ThemeNaming.class.getClassLoader() != null
                                && ThemeNaming.class.getClassLoader()
                                .getResource("lib/" + abi + "/" + mapPath) != null;
                    } catch (Throwable t) {
                        sNativeReady = false;
                    }
                }
            }
        }
        return sNativeReady;
    }

    /** 把不合法的名字翻译成具体原因，方便用户改 */
    @NonNull
    private static String describeIllegal(@NonNull String trimmed) {
        if (trimmed.length() > MAX_LENGTH) {
            return "名字最长 " + MAX_LENGTH + " 个字符";
        }
        if (trimmed.equals(".") || trimmed.equals("..")) {
            return "这个名字不能用作目录名";
        }
        for (char c : ILLEGAL_CHARS.toCharArray()) {
            if (trimmed.indexOf(c) >= 0) {
                return "名字里不能包含 \\ / : * ? \" < > | 这些字符";
            }
        }
        if (trimmed.startsWith(".")) {
            return "名字不能以点开头";
        }
        if (trimmed.isEmpty()) {
            return "名字不能为空";
        }
        return "这个名字不能用作目录名";
    }

    /** 纯 Java 规则（与 so 里 theme_guard.cpp 的规则一一对应） */
    @Nullable
    private static String javaInvalidReason(@NonNull String trimmed) {
        if (trimmed.length() > MAX_LENGTH) {
            return "名字最长 " + MAX_LENGTH + " 个字符";
        }
        if (trimmed.equals(".") || trimmed.equals("..")) {
            return "这个名字不能用作目录名";
        }
        for (char c : ILLEGAL_CHARS.toCharArray()) {
            if (trimmed.indexOf(c) >= 0) {
                return "名字里不能包含 \\ / : * ? \" < > | 这些字符";
            }
        }
        if (trimmed.startsWith(".")) {
            // 以点开头会和 ThemeIntegrity 的标记文件混淆
            return "名字不能以点开头";
        }
        return null;
    }

    @NonNull
    public static String sanitize(@NonNull String raw) {
        return raw.trim();
    }

    /**
     * 在已有名字里找一个不冲突的。
     *
     * <p>{@code base} 已存在时依次尝试「base 2」「base 3」…，
     * 不用「(1)」是因为括号在部分文件系统与 shell 里要转义。
     */
    @NonNull
    public static String uniqueName(@NonNull String base, @NonNull java.util.Set<String> existing) {
        String name = sanitize(base);
        if (!existing.contains(name)) {
            return name;
        }
        for (int i = 2; i < 10000; i++) {
            String candidate = name + " " + i;
            if (!existing.contains(candidate)) {
                return candidate;
            }
        }
        return name;
    }

    /**
     * 生成默认的新主题名：{@code <源主题> 副本}，重名时自动加序号。
     */
    @NonNull
    public static String copyNameOf(@NonNull String sourceName, @NonNull java.util.Set<String> existing) {
        return uniqueName(sanitize(sourceName) + " 副本", existing);
    }

    // ------------------------------------------------------------ manifest 改名

    /**
     * 复制主题时同步改掉 manifest 里的 {@code name} 字段。
     *
     * <p>为什么必须改：{@code ThemeSpec} 与界面上看到的名字来自 manifest 的
     * {@code name}，而主题<b>目录名</b>是另一回事。两处不一致时，界面上会出现
     * 两个「默认主题」，或者新复制的主题显示成原名 —— 用户完全分不清哪个是新的。
     *
     * <p>原 manifest 读不出来时（空文件、JSON 坏了）返回一个最小可用的 manifest，
     * 保证新主题至少能被识别成一个主题包。
     */
    @NonNull
    public static String rename(@Nullable String manifestJson, @NonNull String newName) {
        JSONObject root;
        try {
            root = manifestJson == null || manifestJson.trim().isEmpty()
                    ? new JSONObject(true)
                    : JSON.parseObject(manifestJson);
            if (root == null) {
                root = new JSONObject(true);
            }
        } catch (Exception e) {
            root = new JSONObject(true);
        }
        root.put("name", newName);
        return JSON.toJSONString(root, SerializerFeature.PrettyFormat,
                SerializerFeature.WriteMapNullValue);
    }
}
