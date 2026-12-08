package com.widget.noname.common.util;

import androidx.annotation.Nullable;

import com.tencent.mmkv.MMKV;

import java.io.File;

/**
 * 记录「某个本体刚导入了哪个扩展」，供下次启动时注入
 * {@code ?importExtensionName=<名字>}。
 *
 * <p><b>为什么需要：</b>
 * 导入「无名杀·扩展包」只是把文件解压到 {@code extension/<名字>/}。
 * 游戏要真正启用一个扩展，必须在启动时把名字通过 query 传进去 —— 见
 * {@code noname/init/index.js}：
 * <pre>
 * } else if (searchParamsImportExtension) {
 *     extensions.push(searchParamsImportExtension);
 *     if (!has(`extension_${name}_enable`)) {
 *         await game.promises.saveConfig(`extension_${name}_enable`, true);
 *     }
 *     await game.promises.saveConfig("extensions", extensions);
 * }
 * </pre>
 * 不带这个参数，扩展文件虽然存在，但游戏不会把它登记进
 * {@code lib.config.extensions}，界面上也就看不到、用不了。
 *
 * <p><b>按本体分别记录：</b>
 * 键是 {@code pending_import_ext:<本体目录>}，一个本体最多一条。
 * 这样在不同本体下导入了不同扩展时互不干扰；切换本体也不会把 A 的扩展名
 * 塞给 B。
 *
 * <p><b>取用时校验：</b>启动时除了比对本体目录，还要确认
 * {@code extension/<名字>/} 目录仍然存在 —— 用户可能已经把它删了。
 * 目录不在就丢弃记录，不再注入。
 */
public final class PendingExtensionImport {

    private static final String TAG = "PendingExtensionImport";

    /** 键前缀 + 本体目录 -> 扩展名。 */
    private static final String KEY_PREFIX = "pending_import_ext:";

    private PendingExtensionImport() {
    }

    /**
     * 记录某个本体刚导入的扩展。
     *
     * @param gameDir       导入时所处的本体目录
     * @param extensionName 扩展名（{@code extension/} 下的目录名）
     */
    public static void record(@Nullable String gameDir, @Nullable String extensionName) {
        if (gameDir == null || gameDir.isEmpty() || extensionName == null || extensionName.isEmpty()) {
            return;
        }
        MMKV.defaultMMKV().putString(KEY_PREFIX + normalize(gameDir), extensionName);
    }

    /**
     * 取本次启动要注入的扩展名，并清掉记录。
     *
     * <p>以下任一情况都会丢弃记录并返回 null：
     * <ul>
     *   <li>该本体没有记录</li>
     *   <li>扩展目录已不存在（用户删了，或本体被换掉）</li>
     * </ul>
     *
     * @param currentGameDir 当前本体目录
     * @return 要注入的扩展名，或 null
     */
    @Nullable
    public static String take(@Nullable String currentGameDir) {
        String extName = peek(currentGameDir);
        if (extName == null) {
            return null;
        }
        // 消费掉：只注入一次
        clear(currentGameDir);
        return extName;
    }

    /**
     * 查看当前本体待注入的扩展名，不做消费。
     *
     * <p>扩展目录已不存在时会顺手清掉记录并返回 null。
     */
    @Nullable
    public static String peek(@Nullable String currentGameDir) {
        if (currentGameDir == null || currentGameDir.isEmpty()) {
            return null;
        }
        MMKV kv = MMKV.defaultMMKV();
        String key = KEY_PREFIX + normalize(currentGameDir);
        String extName = kv.getString(key, null);
        if (extName == null || extName.isEmpty()) {
            return null;
        }
        // 扩展目录没了就作废：否则会把一个不存在的扩展名塞给游戏
        if (!extensionDirExists(currentGameDir, extName)) {
            android.util.Log.i(TAG, "扩展目录已不存在，丢弃待注入记录: " + extName);
            kv.remove(key);
            return null;
        }
        return extName;
    }

    /** 清除某个本体的待注入记录。 */
    public static void clear(@Nullable String gameDir) {
        if (gameDir == null || gameDir.isEmpty()) {
            return;
        }
        MMKV.defaultMMKV().remove(KEY_PREFIX + normalize(gameDir));
    }

    /** 判定 {@code <gameDir>/extension/<extName>/} 是否存在。 */
    public static boolean extensionDirExists(@Nullable String gameDir, @Nullable String extName) {
        if (gameDir == null || gameDir.isEmpty() || extName == null || extName.isEmpty()) {
            return false;
        }
        return new File(new File(new File(gameDir), "extension"), extName).isDirectory();
    }

    /** 路径归一化：统一分隔符、去掉末尾斜杠。 */
    private static String normalize(String dir) {
        String r = dir.replace('\\', '/');
        while (r.endsWith("/")) {
            r = r.substring(0, r.length() - 1);
        }
        return r;
    }

    /**
     * 清掉早期版本用过的两个键。
     *
     * <p>那时只支持「全局一条记录」（不分本体），键名是
     * {@code pending_import_extension_name} / {@code pending_import_extension_game_dir}。
     * 现在改成按本体分别记录，这两个键已无人读取，升级后清掉以免误导排查。
     */
    public static void purgeLegacyKeys() {
        try {
            MMKV kv = MMKV.defaultMMKV();
            kv.remove("pending_import_extension_name");
            kv.remove("pending_import_extension_game_dir");
        } catch (Throwable ignored) {
            // 忽略
        }
    }
}
