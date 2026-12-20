package com.widget.noname.util;

import android.content.Context;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.pm.ShortcutManagerCompat;

import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.UUID;

/**
 * 版本桌面快捷方式的公共工具（id 生成 / 失效禁用）。
 *
 * <p>放在 FunctionLibrary 里是因为应用主模块（MainActivity）、
 * LaunchActivity 和版本模块（VersionShortcut）都要用到同一套 id。
 */
public final class VersionShortcutUtil {

    /** 版本快捷方式 id 的前缀，用于识别哪些快捷方式由版本页创建 */
    public static final String SHORTCUT_ID_PREFIX = "ver_";

    private VersionShortcutUtil() {
    }

    /** 同一个版本目录固定同一个 id */
    @NonNull
    public static String shortcutIdForPath(@NonNull String path) {
        return SHORTCUT_ID_PREFIX + UUID.nameUUIDFromBytes(
                ("noname_version:" + path).getBytes(StandardCharsets.UTF_8));
    }

    /**
     * 禁用某个版本对应的固定快捷方式（桌面图标会变灰，点击时提示 disabledMessage）。
     * 固定后的快捷方式只能禁用 / 由用户手动删除，应用无法直接删除。
     */
    public static void disableForPath(@NonNull Context context, @NonNull String path,
                                      @Nullable CharSequence disabledMessage) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return;
        }
        try {
            ShortcutManagerCompat.disableShortcuts(context,
                    Collections.singletonList(shortcutIdForPath(path)), disabledMessage);
        } catch (Throwable ignored) {
        }
    }
}
