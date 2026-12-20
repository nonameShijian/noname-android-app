package com.widget.noname.theme;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * 主题元信息（描述 / 作者 / 版本号）的校验。
 *
 * <p>这些字段会显示在主题列表和详情页里，长度失控会把卡片撑坏，
 * 版本号格式不对则语义混乱。规则放这里便于单测，也方便以后统一调整。
 */
public final class ThemeMeta {

    /** 描述最多字符数 */
    public static final int MAX_DESCRIPTION = 200;

    /** 作者最多字符数 */
    public static final int MAX_AUTHOR = 40;

    /** 版本号最多字符数 */
    public static final int MAX_VERSION = 20;

    private ThemeMeta() {
    }

    @Nullable
    public static String descriptionError(@Nullable String value) {
        return lengthError(value, MAX_DESCRIPTION, "描述");
    }

    @Nullable
    public static String authorError(@Nullable String value) {
        return lengthError(value, MAX_AUTHOR, "作者");
    }

    /**
     * 版本号校验：允许字母、数字、点、连字符、下划线、加号。
     *
     * <p>不强制语义化版本（{@code 1.2.3}）—— 现有内置主题里就有 {@code 1.0}
     * 这种写法，强制会打断已有主题包。只拦明显不合法的输入（空格、中文标点等），
     * 因为版本号会被拼进更新检查与日志里。
     */
    @Nullable
    public static String versionError(@Nullable String value) {
        if (value == null || value.trim().isEmpty()) {
            return null; // 允许为空：不填就不显示版本
        }
        String v = value.trim();
        if (v.length() > MAX_VERSION) {
            return "版本号最长 " + MAX_VERSION + " 个字符";
        }
        for (char c : v.toCharArray()) {
            boolean ok = (c >= '0' && c <= '9')
                    || (c >= 'a' && c <= 'z')
                    || (c >= 'A' && c <= 'Z')
                    || c == '.' || c == '-' || c == '_' || c == '+';
            if (!ok) {
                return "版本号只能包含字母、数字与 . - _ +";
            }
        }
        return null;
    }

    @Nullable
    private static String lengthError(@Nullable String value, int max, @NonNull String label) {
        if (value == null) {
            return null;
        }
        if (value.length() > max) {
            return label + "最长 " + max + " 个字符";
        }
        return null;
    }

    /** 去掉首尾空白；null 安全 */
    @Nullable
    public static String trimOrNull(@Nullable String v) {
        if (v == null) {
            return null;
        }
        String t = v.trim();
        return t.isEmpty() ? null : t;
    }

    // ------------------------------------------------------ 版本号比较
    /**
     * 比较两个版本号（如 {@code 1.3.1}）。
     *
     * <p>为什么不继续用 {@code minAppVersion} 那个整数：versionCode 会随平台
     * （不同渠道 / 不同构建）变化，主题作者没法知道自己该填多少；
     * 而 versionName 是给人看的、也稳定，写 {@code 1.3.1} 一看就懂。
     *
     * <p>比较规则：按 {@code .} 分段，逐段比较数字；某段不是数字时按字符串比。
     * 段数不同时缺的段当 0（{@code 1.3} 等价于 {@code 1.3.0}）。
     *
     * @return 负数表示 a 比 b 旧，0 表示相同，正数表示 a 比 b 新。
     *         a 为 null 视为「未声明」，返回 0（不做限制）。
     */
    public static int compareVersion(@Nullable String a, @Nullable String b) {
        if (a == null || a.trim().isEmpty()) {
            return 0;
        }
        if (b == null || b.trim().isEmpty()) {
            return 1;
        }
        String[] pa = a.trim().split("\\.");
        String[] pb = b.trim().split("\\.");
        int len = Math.max(pa.length, pb.length);
        for (int i = 0; i < len; i++) {
            String sa = i < pa.length ? pa[i] : "0";
            String sb = i < pb.length ? pb[i] : "0";
            int cmp;
            try {
                cmp = Long.compare(Long.parseLong(sa), Long.parseLong(sb));
            } catch (NumberFormatException e) {
                // 有非数字段（如 1.0-beta）时按字符串比较，避免直接崩溃
                cmp = sa.compareTo(sb);
            }
            if (cmp != 0) {
                return cmp;
            }
        }
        return 0;
    }

    /**
     * 主题要求的应用版本是否已满足。
     *
     * @param required 主题声明的 minVersionName，null 表示不限制
     * @param current  当前应用的 versionName
     * @return true 表示可以正常使用
     */
    public static boolean isAppVersionSufficient(@Nullable String required, @Nullable String current) {
        return compareVersion(required, current) <= 0;
    }
}
