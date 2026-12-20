package com.widget.noname.theme;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.widget.noname.nativelib.NativeLib;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * 内置主题的判定。
 *
 * <h3>为什么名单在 so 里</h3>
 *
 * 「哪些主题不允许编辑/删除」是主题功能的硬约束：内置主题随 APK 分发，
 * 用户改了下次更新会覆盖回去，只会看到「改了没用」这种难以自查的现象。
 * 名单如果只放在 Java 里，改 dex 就能把它改空，约束形同虚设。
 * 所以权威名单在 {@code theme_guard.cpp}，这里只是转发 + 一份用于兜底的副本。
 *
 * <h3>兜底为什么还要留</h3>
 *
 * 单元测试跑在 JVM 上，没有 so 可加载；另外 so 加载失败时（比如被换掉）
 * 应用也应该保持保守行为 —— 宁可多判成内置，也不要把内置主题放出去让人改。
 */
public final class BuiltInThemes {

    /**
     * 与 {@code theme_guard.cpp} 里的名单保持一致的副本，仅用于 so 不可用时兜底。
     *
     * <p>改名单时<b>两处都要改</b>；正常运行时以 so 为准。
     */
    private static final List<String> FALLBACK = Collections.unmodifiableList(Arrays.asList(
            "原版主题", "小无主题", "教主主题", "默认主题"));

    /** so 是否可用；null 表示还没探测过 */
    private static volatile Boolean nativeAvailable;

    private BuiltInThemes() {
    }

    @NonNull
    public static List<String> names() {
        String[] fromNative = nativeNames();
        if (fromNative != null && fromNative.length > 0) {
            return Collections.unmodifiableList(Arrays.asList(fromNative));
        }
        return FALLBACK;
    }

    /**
     * 是否为内置主题。
     *
     * <p>内置主题<b>永远不能被编辑</b>：
     * <ul>
     *   <li>它们是随 APK 分发的资源，用户改完之后应用更新时会被覆盖，
     *       改动静默消失，比直接禁止更让人困惑；</li>
     *   <li>用户改坏了默认主题，就等于把整个应用的兜底外观弄坏。</li>
     * </ul>
     * 想改内置主题的样子，应该「新增主题」复制一份出来改。
     */
    public static boolean isBuiltIn(@Nullable String themeName) {
        if (themeName == null || themeName.isEmpty()) {
            return false;
        }
        NativeLib lib = nativeLib();
        if (lib != null) {
            try {
                return lib.isBuiltInTheme(themeName);
            } catch (Throwable ignored) {
                // so 出错时不要放行，落到下面的副本判定
            }
        }
        return FALLBACK.contains(themeName);
    }

    /** 是否允许编辑 / 修改该主题 */
    public static boolean isEditable(@Nullable String themeName) {
        return themeName != null && !themeName.isEmpty() && !isBuiltIn(themeName);
    }

    @Nullable
    private static String[] nativeNames() {
        NativeLib lib = nativeLib();
        if (lib == null) {
            return null;
        }
        try {
            return lib.builtInThemeNames();
        } catch (Throwable ignored) {
            return null;
        }
    }

    /**
     * 取 NativeLib 实例；so 没加载成功时返回 null。
     *
     * <p>⚠️ {@code NativeLib} 的静态块里是 {@code System.loadLibrary}，
     * so 缺失时会抛 {@code UnsatisfiedLinkError} —— 那是 Error 不是 Exception，
     * 在部分路径上 catch 不住会导致崩溃。所以这里先检查库是否真的在 APK 里，
     * 确认存在再触发加载，把「没 so」变成可控的分支而不是异常。
     *
     * <p>结果缓存，避免每次判定都重复探测。
     */
    @Nullable
    private static NativeLib nativeLib() {
        if (nativeAvailable == null) {
            synchronized (BuiltInThemes.class) {
                if (nativeAvailable == null) {
                    nativeAvailable = hasNativeLibrary() && tryLoad();
                }
            }
        }
        if (!nativeAvailable) {
            return null;
        }
        try {
            return new NativeLib();
        } catch (Throwable t) {
            nativeAvailable = false;
            return null;
        }
    }

    /** so 是否随 APK 提供（不能直接 load，先探路） */
    private static boolean hasNativeLibrary() {
        try {
            String mapPath = System.mapLibraryName("nativelib");
            return BuiltInThemes.class.getClassLoader() != null
                    && BuiltInThemes.class.getClassLoader().getResource(
                    "lib/" + android.os.Build.SUPPORTED_ABIS[0] + "/" + mapPath) != null;
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean tryLoad() {
        try {
            new NativeLib();
            return true;
        } catch (Throwable t) {
            // UnsatisfiedLinkError 也在这里被接住
            return false;
        }
    }
}
