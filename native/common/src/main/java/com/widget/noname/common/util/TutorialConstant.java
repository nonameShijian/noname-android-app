package com.widget.noname.common.util;

import android.content.Context;
import android.content.SharedPreferences;
import androidx.annotation.NonNull;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

// 教程常量
public class TutorialConstant {
    // 主页面
    public static final String TUTORIAL_IN_LAUNCH_ACTIVITY = "readTutorialInLaunchActivity";
    // 开始游戏
    public static final String TUTORIAL_IN_FUNCTION_GAME_SHELL = "readTutorialInFunctionGameShell";
    // 导入
    public static final String TUTORIAL_IN_FUNCTION_IMPORT_IMPORT_FILE_FRAGMENT = "readTutorialInImportFileFragment";
    public static final String TUTORIAL_IN_FUNCTION_IMPORT_MANUAL_DIRECTORY_SELECT_FRAGMENT = "readTutorialInManualDirectorySelectFragment";
    public static final String TUTORIAL_IN_FUNCTION_IMPORT_MIGRATION_FRAGMENT = "readTutorialInMigrationFragment";
    // 版本
    public static final String TUTORIAL_IN_FUNCTION_VERSION_ASSET_FRAGMENT = "readTutorialInAssetFragment";
    public static final String TUTORIAL_IN_FUNCTION_VERSION_UPDATE_SOURCE_FRAGMENT = "readTutorialInUpdateSourceFragment";
    // 1.3.2 版本页新增图标 / 版本号 / 快捷方式后使用新 key，让已读过旧教程的用户也能看到新内容
    public static final String TUTORIAL_IN_FUNCTION_VERSION_VERSION_CONTROL_FRAGMENT = "readTutorialInVersionControlFragmentV2";
    public static final String TUTORIAL_IN_FUNCTION_VERSION_VERSION_EXT_MANAGE_FRAGMENT = "readTutorialInExtManageFragment";
    // 联机
    public static final String TUTORIAL_IN_FUNCTION_SERVER = "readTutorialInFunctionServer";
    // 主题
    public static final String TUTORIAL_IN_FUNCTION_THEME_THEME_SWITCH_FRAGMENT = "readTutorialInThemeSwitchFragment";
    public static final String TUTORIAL_IN_FUNCTION_THEME_THEME_EDITOR = "readTutorialInThemeEditorFragment";

    // 所有有效的键集合
    private static final Set<String> VALID_KEYS = new HashSet<>(Arrays.asList(
            TUTORIAL_IN_LAUNCH_ACTIVITY,
            TUTORIAL_IN_FUNCTION_GAME_SHELL,
            TUTORIAL_IN_FUNCTION_IMPORT_IMPORT_FILE_FRAGMENT,
            TUTORIAL_IN_FUNCTION_IMPORT_MANUAL_DIRECTORY_SELECT_FRAGMENT,
            TUTORIAL_IN_FUNCTION_IMPORT_MIGRATION_FRAGMENT,
            TUTORIAL_IN_FUNCTION_VERSION_ASSET_FRAGMENT,
            TUTORIAL_IN_FUNCTION_VERSION_UPDATE_SOURCE_FRAGMENT,
            TUTORIAL_IN_FUNCTION_VERSION_VERSION_CONTROL_FRAGMENT,
            TUTORIAL_IN_FUNCTION_VERSION_VERSION_EXT_MANAGE_FRAGMENT,
            TUTORIAL_IN_FUNCTION_SERVER,
            TUTORIAL_IN_FUNCTION_THEME_THEME_SWITCH_FRAGMENT
    ));

    /**
     * 重置教程状态。
     *
     * <p>⚠️ 历史上教程状态有两套存储：本方法写的是不带版本号的 key，
     * 而 {@code TutorialDirector} 读取的是带版本号的 key（{@code key + "_v" + 版本}），
     * 所以从这里重置对联机、主题等新教程无效。
     * 新代码请调用 {@code TutorialDirector.reset(context, key)}，
     * {@code SettingsFragment} 已经同时调用两套以兼容历史数据。
     *
     * @param key 必须是 TutorialConstant 中定义的常量之一
     * @param context Context 对象
     * @throws IllegalArgumentException 如果传入的键无效
     */
    public static void resetTutorial(@NonNull String key, @NonNull Context context) {
        if (!VALID_KEYS.contains(key)) {
            throw new IllegalArgumentException("Invalid tutorial key: " + key +
                    ". Must be one of the TutorialConstant fields.");
        }
        SharedPreferences prefs = context.getSharedPreferences(FileConstant.PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit().putBoolean(key, false).apply();
    }
}