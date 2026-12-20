package com.widget.noname;

import static com.kongzue.dialogx.dialogs.PopTip.tip;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.util.Log;
import android.view.View;

import com.kongzue.dialogx.dialogs.MessageDialog;
import com.kongzue.dialogx.dialogs.MessageMenu;
import com.kongzue.dialogx.interfaces.OnMenuButtonClickListener;
import com.kongzue.dialogx.interfaces.OnMenuItemSelectListener;
import com.tencent.mmkv.MMKV;
import com.widget.noname.eventbus.SettingsChangeEvent;
import com.widget.noname.function.functionlibrary.R;
import com.widget.noname.common.util.DialogXUtil;

import org.greenrobot.eventbus.EventBus;

import java.lang.reflect.Method;
import java.io.File;
import java.util.ArrayList;

public class Settings {
    @SuppressLint("StaticFieldLeak")
    private static final Context context;

    static {
        context = MyApplication.getContext();
    }

    private static final String TAG = "Settings";
    private static final String SETTINGS_MMKV_ID = "app_settings";
    private static final MMKV mmkv = MMKV.mmkvWithID(SETTINGS_MMKV_ID);

    // 更新相关
    public static final String KEY_PRE_UPDATE = "pre_update";

    // webview相关
    public static final String KEY_PROTOCOL = "protocol";
    public static final String KEY_HOSTNAME = "hostname";
    public static final String KEY_DISABLE_LOAD_ASSETS = "disable_load_assets";
    public static final String KEY_DEBUG_MODE = "debug_mode";
    public static final String KEY_FONT_SIZE = "font_size";
    public static final String KEY_WEBVIEW_UPGRADE = "webview_upgrade";
    public static final String KEY_WEBVIEW_CHECK_UPDATE = "webview_check_update";

    // 网络相关
    public static final String KEY_GITHUB_ACCELERATION = "github_acceleration";
    public static final String KEY_GITHUB_DOWNLOAD_ACCELERATION = "github_download_acceleration";

    // 功能相关
    public static final String KEY_AUTO_START = "auto_start";
    public static final String KEY_SPLASH_SCREEN = "splash_screen";

    // 主题相关
    public static final String KEY_APP_ICON = "app_icon";
    public static final String KEY_DIALOG_THEME = "dialog_theme";

    /**
     * 对话框样式来源：
     * <ul>
     *   <li>{@code preset}（默认）：使用 {@link #KEY_DIALOG_THEME} 指定的预置 DialogX 样式，
     *       行为与引入主题系统之前完全一致</li>
     *   <li>{@code theme}：跟随当前主题包 manifest.json 里的 {@code dialogx} 段，
     *       没覆盖的项继承 {@code baseStyle} 指定的预置样式</li>
     * </ul>
     */
    public static final String KEY_DIALOG_STYLE_SOURCE = "dialog_style_source";

    // ---------------- 日夜模式 ----------------
    //
    // 主题的浅色/深色两套色板跟随这个设置（默认跟随系统）。
    // 取值就是 AppCompatDelegate 的三档，方便直接映射过去。

    public static final String KEY_NIGHT_MODE = "night_mode";
    public static final String NIGHT_MODE_FOLLOW_SYSTEM = "follow_system";
    public static final String NIGHT_MODE_LIGHT = "light";
    public static final String NIGHT_MODE_DARK = "dark";
    public static final String DIALOG_STYLE_SOURCE_PRESET = "preset";
    public static final String DIALOG_STYLE_SOURCE_THEME = "theme";

    /** 界面音效开关（点击 / 成功 / 错误），见 SoundEffects */
    public static final String KEY_SOUND_EFFECTS = "sound_effects";

    // 自定义主题
    public static final String KEY_CUSTOM_THEMES = "custom_themes";
    public static final String KEY_CUSTOM_THEME = "custom_theme";
    public static final String KEY_CUSTOM_VIDEO_PATH = "custom_video_path";
    public static final String KEY_CUSTOM_BACKGROUND_PATH = "custom_background_path";

    // 下载/更新
    public static final String KEY_GIT_CONFIG_NAME = "git_config_name";
    public static final String KEY_GIT_USERNAME = "git_username";
    public static final String KEY_GIT_REPO = "git_repo";
    public static final String KEY_GIT_BRANCH = "git_branch";
    public static final String KEY_GIT_DOWNLOAD_FILE_NAME = "git_download_file_name";

    public static final String DEFAULT_GIT_CONFIG_NAME = "libnoname/noname";
    public static final String DEFAULT_GIT_USERNAME = "libnoname";
    public static final String DEFAULT_GIT_REPO = "noname";
    public static final String DEFAULT_GIT_BRANCH = "build-output";
    public static final String DEFAULT_GIT_DOWNLOAD_FILE_NAME = "noname.full.zip";

    // 关于
    public static final String KEY_PRIVACY_POLICY = "privacy_policy";

    // 联机
    public static final String KEY_ONLINE_PORT = "online_port";

    // 扩展管理相关
    public static final String KEY_EXTENSION_SORT_TYPE = "extension_sort_type";

    public static int getOnlinePort() {
        return mmkv.getInt(KEY_ONLINE_PORT, 8080);
    }

    public static void setOnlinePort(int port) {
        mmkv.putInt(KEY_ONLINE_PORT, port);
        EventBus.getDefault().post(new SettingsChangeEvent(KEY_ONLINE_PORT));
    }

    public static boolean getPreUpdate() {
        return mmkv.getBoolean(KEY_PRE_UPDATE, false);
    }

    public static void setPreUpdate(boolean preUpdate) {
        mmkv.putBoolean(KEY_PRE_UPDATE, preUpdate);
        EventBus.getDefault().post(new SettingsChangeEvent(KEY_PRE_UPDATE));
    }

    // 配置file或https协议
    public static String getProtocol() {
        return mmkv.getString(KEY_PROTOCOL, "https");
    }

    public static void setProtocol(String protocol) {
        mmkv.putString(KEY_PROTOCOL, protocol);
        EventBus.getDefault().post(new SettingsChangeEvent(KEY_PROTOCOL));
    }

    // 配置域名，比如localhost
    public static String getHostName() {
        return mmkv.getString(KEY_HOSTNAME, "localhost");
    }

    public static void setHostName(String hostname) {
        mmkv.putString(KEY_HOSTNAME, hostname);
        EventBus.getDefault().post(new SettingsChangeEvent(KEY_HOSTNAME));
    }

    // 配置是否自动启动游戏。
    // Android 8 及以上支持桌面固定快捷方式，改为用快捷方式直达指定版本，
    // 「自动进入游戏」在这些设备上统一禁用（旧版本开启过的值也忽略）。
    public static boolean getAutoStart() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            return false;
        }
        return mmkv.getBoolean(KEY_AUTO_START, false);
    }

    public static void setAutoStart(boolean autoStart) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            return;
        }
        mmkv.putBoolean(KEY_AUTO_START, autoStart);
        EventBus.getDefault().post(new SettingsChangeEvent(KEY_AUTO_START));
    }

    public static int getFontSize() {
        return mmkv.getInt(KEY_FONT_SIZE, 100);
    }

    public static void setFontSize(int fontSize) {
        mmkv.putInt(KEY_FONT_SIZE, fontSize);
        EventBus.getDefault().post(new SettingsChangeEvent(KEY_FONT_SIZE));
    }

    public static boolean getSplashScreen() {
        return mmkv.getBoolean(KEY_SPLASH_SCREEN, true);
    }

    public static void setSplashScreen(boolean splashScreen) {
        mmkv.putBoolean(KEY_SPLASH_SCREEN, splashScreen);
        EventBus.getDefault().post(new SettingsChangeEvent(KEY_SPLASH_SCREEN));
    }

    public static boolean getDisableLoadAssets() {
        return mmkv.getBoolean(KEY_DISABLE_LOAD_ASSETS, false);
    }

    public static void setDisableLoadAssets(boolean disableLoadAssets) {
        mmkv.putBoolean(KEY_DISABLE_LOAD_ASSETS, disableLoadAssets);
        try {
            Class<?> clazz = Class.forName("org.apache.cordova.webviewfilesystemloader.WebViewFileSystemLoader");
            Method method = clazz.getMethod("setLoadAssets", boolean.class);
            method.invoke(null, !disableLoadAssets);
            Log.e(TAG, "Successfully called setLoadAssets(" + !disableLoadAssets + ") via reflection");
        } catch (Exception e) {
            e.printStackTrace();
        }
        EventBus.getDefault().post(new SettingsChangeEvent(KEY_DISABLE_LOAD_ASSETS));
    }

    public static boolean getDebugMode() {
        return mmkv.getBoolean(KEY_DEBUG_MODE, false);
    }

    public static void setDebugMode(boolean debugMode) {
        mmkv.putBoolean(KEY_DEBUG_MODE, debugMode);
        EventBus.getDefault().post(new SettingsChangeEvent(KEY_DEBUG_MODE));
    }
    /**
     * 兼容模式已不再由用户开关控制，恒为 false。
     *
     * <p>改为按需自动判断：WebViewFileSystemLoader 会检查
     * {@code NonameCompatLauncher.needsCompatPage(当前游戏)}，
     * 只有「导入过本体包、且其 localStorage 里还没有 noname_inited」才走兼容页。
     * 这个方法是给旧代码留的查询入口，始终返回 false，不会再让任何游戏
     * 无条件走兼容页。
     *
     * <p>顺便把历史遗留的 MMKV 值清掉：老版本用户可能在设置里开过这个开关，
     * 那个 true 虽然已经不起作用了，但留着会让排查问题的人困惑。
     *
     * @deprecated 用 {@code NonameCompatLauncher.needsCompatPage} 判断。
     */
    @Deprecated
    public static boolean getCompatibilityMode() {
        return false;
    }

    /** 老版本遗留的 compatibility_mode 键名。开关已删除，这里只用于清理。 */
    private static final String LEGACY_KEY_COMPATIBILITY_MODE = "compatibility_mode";

    private static volatile boolean legacyCompatPurged = false;

    /**
     * 清掉老版本写进 MMKV 的兼容模式开关值。
     *
     * <p>开关已经从设置页移除、{@link #getCompatibilityMode()} 也恒返回 false，
     * 所以这个值其实已经不起作用了 —— 但留着会让人排查问题时误以为它还生效，
     * 因此升级后主动清一次。
     *
     * <p>可以随便调用，内部只会真正执行一次。
     */
    public static void purgeLegacyCompatibilityFlag() {
        if (legacyCompatPurged) {
            return;
        }
        legacyCompatPurged = true;
        try {
            // 不先 containsKey 判断：MMKV 是追加式存储，
            // 文件里可能还留着历史写入的字节，containsKey 与那些残留不一定对应。
            // removeValueForKey 对不存在的键是安全的。
            mmkv.removeValueForKey(LEGACY_KEY_COMPATIBILITY_MODE);
            mmkv.sync();
            Log.i(TAG, "已清理遗留的兼容模式开关");
        } catch (Exception e) {
            Log.w(TAG, "清理遗留的兼容模式开关失败", e);
        }
    }

    public static String getAppIcon() {
        return mmkv.getString(KEY_APP_ICON, "ic_launcher");
    }

    public static void setAppIcon(String appIcon) {
        mmkv.putString(KEY_APP_ICON, appIcon);
        EventBus.getDefault().post(new SettingsChangeEvent(KEY_APP_ICON));
    }


    public static String getDialogTheme() {
        return mmkv.getString(KEY_DIALOG_THEME, "com.kongzue.dialogx.style.MaterialStyle");
    }

    public static void setDialogTheme(String dialogTheme) {
        mmkv.putString(KEY_DIALOG_THEME, dialogTheme);
        EventBus.getDefault().post(new SettingsChangeEvent(KEY_DIALOG_THEME));
    }

    /**
     * 界面音效开关。默认开 —— 与系统「触摸音效」的默认值一致；
     * 用户关掉系统触摸音效时，音效也不会响（见 SoundEffects.playClick）。
     */
    public static boolean getSoundEffectsEnabled() {
        return mmkv.getBoolean(KEY_SOUND_EFFECTS, true);
    }

    public static void setSoundEffectsEnabled(boolean enabled) {
        mmkv.putBoolean(KEY_SOUND_EFFECTS, enabled);
        EventBus.getDefault().post(new SettingsChangeEvent(KEY_SOUND_EFFECTS));
    }

    /** 见 {@link #KEY_DIALOG_STYLE_SOURCE} */
    public static String getDialogStyleSource() {
        return mmkv.getString(KEY_DIALOG_STYLE_SOURCE, DIALOG_STYLE_SOURCE_PRESET);
    }

    public static void setDialogStyleSource(String source) {
        mmkv.putString(KEY_DIALOG_STYLE_SOURCE, source);
        EventBus.getDefault().post(new SettingsChangeEvent(KEY_DIALOG_STYLE_SOURCE));
    }

    /** 对话框样式是否跟随主题包（否则直接用 {@link #getDialogTheme()} 的预置样式） */
    public static boolean isDialogStyleFollowTheme() {
        return DIALOG_STYLE_SOURCE_THEME.equals(getDialogStyleSource());
    }

    // ---------------- 日夜模式 ----------------

    /**
     * 日夜模式设置：{@link #NIGHT_MODE_FOLLOW_SYSTEM} / {@link #NIGHT_MODE_LIGHT} /
     * {@link #NIGHT_MODE_DARK}。
     *
     * <p>默认跟随系统。这个值会通过 {@code AppCompatDelegate.setDefaultNightMode}
     * 生效，进而影响资源限定符（values-night）与 {@code ThemeResolver.isNight()}，
     * 所以主题的两套色板、DialogX 的深色取值都自动跟着走。
     */
    public static String getNightMode() {
        return mmkv.getString(KEY_NIGHT_MODE, NIGHT_MODE_FOLLOW_SYSTEM);
    }

    public static void setNightMode(String mode) {
        mmkv.putString(KEY_NIGHT_MODE, mode);
        applyNightMode();
        EventBus.getDefault().post(new SettingsChangeEvent(KEY_NIGHT_MODE));
    }

    /**
     * 把当前保存的日夜模式应用到整个应用。
     *
     * <p>「设置 → 日夜模式」改动后调用；应用启动时也调用一次，
     * 否则重启后用户的设置不生效（会退回跟随系统）。
     */
    public static void applyNightMode() {
        switch (getNightMode()) {
            case NIGHT_MODE_LIGHT:
                androidx.appcompat.app.AppCompatDelegate.setDefaultNightMode(
                        androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_NO);
                break;
            case NIGHT_MODE_DARK:
                androidx.appcompat.app.AppCompatDelegate.setDefaultNightMode(
                        androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES);
                break;
            default:
                androidx.appcompat.app.AppCompatDelegate.setDefaultNightMode(
                        androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
                break;
        }
    }

    public static boolean getGithubAcceleration() {
        return mmkv.getBoolean(KEY_GITHUB_ACCELERATION, true);
    }

    public static void setGithubAcceleration(boolean githubAcceleration) {
        mmkv.putBoolean(KEY_GITHUB_ACCELERATION, githubAcceleration);
        EventBus.getDefault().post(new SettingsChangeEvent(KEY_GITHUB_ACCELERATION));
    }

    public static String getGithubDownloadAcceleration() {
        return mmkv.getString(KEY_GITHUB_DOWNLOAD_ACCELERATION, "https://gh-proxy.com/");
    }

    public static void setGithubDownloadAcceleration(String githubDownloadAcceleration) {
        mmkv.putString(KEY_GITHUB_DOWNLOAD_ACCELERATION, githubDownloadAcceleration);
        EventBus.getDefault().post(new SettingsChangeEvent(KEY_GITHUB_DOWNLOAD_ACCELERATION));
    }

    // 扩展排序相关
    public enum ExtensionSortType {
        BY_NAME(0),      // 按名称排序
        BY_AUTHOR(1),    // 按作者排序
        BY_VERSION(2);   // 按版本排序

        private final int value;

        ExtensionSortType(int value) {
            this.value = value;
        }

        public int getValue() {
            return value;
        }

        public static ExtensionSortType fromValue(int value) {
            for (ExtensionSortType type : values()) {
                if (type.value == value) {
                    return type;
                }
            }
            return BY_NAME; // 默认返回按名称排序
        }
    }

    public static ExtensionSortType getExtensionSortType() {
        int sortType = mmkv.getInt(KEY_EXTENSION_SORT_TYPE, ExtensionSortType.BY_NAME.getValue());
        return ExtensionSortType.fromValue(sortType);
    }

    public static void setExtensionSortType(ExtensionSortType sortType) {
        mmkv.putInt(KEY_EXTENSION_SORT_TYPE, sortType.getValue());
        EventBus.getDefault().post(new SettingsChangeEvent(KEY_EXTENSION_SORT_TYPE));
    }

    // 自定义主题相关
    public static ArrayList<String> getAllCustomThemes() {
        ArrayList<String> themes = new ArrayList<>();
        // themes.add(context.getString(R.string.theme_name_default));

        File themePackageDir = new File(context.getFilesDir(), "theme_package");
        if (themePackageDir.exists() && themePackageDir.isDirectory()) {
            File[] subDirs = themePackageDir.listFiles(File::isDirectory);
            if (subDirs != null) {
                for (File dir : subDirs) {
                    if (!themes.contains(dir.getName())) { // 避免重复添加
                        themes.add(dir.getName());
                    }
                }
            }
        }
        return themes;
    }

    public static String getCustomTheme() {
        return mmkv.getString(KEY_CUSTOM_THEME, context.getString(R.string.theme_name_default));
    }

    public static void setCustomTheme(String themeName) {
        mmkv.putString(KEY_CUSTOM_THEME, themeName);
        EventBus.getDefault().post(new SettingsChangeEvent(KEY_CUSTOM_THEME));
    }

    public static class ThemeSettings {
        private final String themeName;
        private final MMKV theme_mmkv;
        private final File theme_dir;
        private final File theme_assets_dir;
        private final File theme_preview_dir;
        private final File theme_video_dir;
        private final File theme_images_dir;
        private final File theme_background_dir;

        /** 用当前选中的主题构造 */
        public ThemeSettings() {
            this(getCustomTheme());
        }

        public ThemeSettings(String themeName) {
            this.themeName = themeName;
            theme_mmkv = MMKV.mmkvWithID(SETTINGS_MMKV_ID + "_theme_" + themeName);
            theme_dir = new File(new File(context.getFilesDir(), "theme_package"), themeName);
            theme_assets_dir = new File(theme_dir, "assets");
            theme_preview_dir = new File(theme_dir, "preview");
            theme_video_dir = new File(theme_assets_dir, "video");
            theme_images_dir = new File(theme_assets_dir, "images");
            theme_background_dir = new File(theme_images_dir, "background");
        }

        public String getThemeName(String themeName) {
            return themeName;
        }

        /**
         * 清掉某个主题的设置存储。
         *
         * <p>删除主题时必须调用：只删目录会把这些设置留在磁盘上，
         * 以后建一个同名主题就会「继承」上一个主题的自定义背景/视频，
         * 看起来像串了主题。
         */
        public static void clear(String themeName) {
            MMKV.mmkvWithID(SETTINGS_MMKV_ID + "_theme_" + themeName).clearAll();
        }

        public File getThemeDir() {            return theme_dir;
        }

        public File getThemeAssetsDir() {
            return theme_assets_dir;
        }

        public File getThemePreviewDir() {
            return theme_preview_dir;
        }

        public File getThemeManifestFile() {
            return new File(theme_dir, "manifest.json");
        }

        public File getThemeVideoDir() {
            return theme_video_dir;
        }

        public File getThemeImagesDir() {
            return theme_images_dir;
        }

        public File getThemeBackgroundDir() {
            return theme_background_dir;
        }

        public String getCustomVideoPath() {
            // /data/data/com.widget.noname/files/theme_package/themeName/assets/video/
            String videoName = theme_mmkv.getString(KEY_CUSTOM_VIDEO_PATH, "splash_video.mp4");
            return new File(theme_video_dir, videoName).getAbsolutePath();
        }

        public void setCustomVideoPath(String customVideoPath) {
            theme_mmkv.putString(KEY_CUSTOM_VIDEO_PATH, customVideoPath);
            EventBus.getDefault().post(new SettingsChangeEvent(KEY_CUSTOM_VIDEO_PATH));
        }

        public String getCustomBackgroundPath() {
            // /data/data/com.widget.noname/files/theme_package/themeName/assets/images/background/
            String backgroundName = theme_mmkv.getString(KEY_CUSTOM_BACKGROUND_PATH, "0.jpg");
            return new File(theme_background_dir, backgroundName).getAbsolutePath();
        }

        public void setCustomBackgroundPath(String customBackgroundPath) {
            theme_mmkv.putString(KEY_CUSTOM_BACKGROUND_PATH, customBackgroundPath);
            EventBus.getDefault().post(new SettingsChangeEvent(KEY_CUSTOM_BACKGROUND_PATH));
        }
    }

    // 下载相关
    public static class DownloadSettings {
        private final MMKV download_mmkv;
        public DownloadSettings() {
            download_mmkv = MMKV.mmkvWithID(SETTINGS_MMKV_ID + "_download");
        }
        public String getGitConfigName() {
            String name = download_mmkv.getString(KEY_GIT_CONFIG_NAME, DEFAULT_GIT_CONFIG_NAME);
            // 老版本会把默认源名称 "Github" 落盘；若其它字段仍是内置默认值，
            // 就迁移为新默认名称 "libnoname/noname"（用户自定义的源不受影响）
            if ("Github".equals(name)
                    && DEFAULT_GIT_USERNAME.equals(getGitUserName())
                    && DEFAULT_GIT_REPO.equals(getGitRepo())
                    && DEFAULT_GIT_BRANCH.equals(getGitBranch())
                    && DEFAULT_GIT_DOWNLOAD_FILE_NAME.equals(getGitDownloadFileName())) {
                name = DEFAULT_GIT_CONFIG_NAME;
                download_mmkv.putString(KEY_GIT_CONFIG_NAME, name);
            }
            return name;
        }

        public void setGitConfigName(String configName) {
            download_mmkv.putString(KEY_GIT_CONFIG_NAME, configName);
            EventBus.getDefault().post(new SettingsChangeEvent(KEY_GIT_CONFIG_NAME));
        }

        public String getGitUserName() {
            return download_mmkv.getString(KEY_GIT_USERNAME, DEFAULT_GIT_USERNAME);
        }

        public void setGitUserName(String gitUserName) {
            download_mmkv.putString(KEY_GIT_USERNAME, gitUserName);
            EventBus.getDefault().post(new SettingsChangeEvent(KEY_GIT_USERNAME));
        }
        public String getGitRepo() {
            return download_mmkv.getString(KEY_GIT_REPO, DEFAULT_GIT_REPO);
        }

        public void setGitRepo(String repo) {
            download_mmkv.putString(KEY_GIT_REPO, repo);
            EventBus.getDefault().post(new SettingsChangeEvent(KEY_GIT_REPO));
        }

        public String getGitBranch() {
            return download_mmkv.getString(KEY_GIT_BRANCH, DEFAULT_GIT_BRANCH);
        }

        public void setGitBranch(String repoBranch) {
            download_mmkv.putString(KEY_GIT_BRANCH, repoBranch);
            EventBus.getDefault().post(new SettingsChangeEvent(KEY_GIT_BRANCH));
        }

        /**
         * 下载Releases中某一tag的文件名
         */
        public String getGitDownloadFileName() {
            return download_mmkv.getString(KEY_GIT_DOWNLOAD_FILE_NAME, DEFAULT_GIT_DOWNLOAD_FILE_NAME);
        }

        public void setGitDownloadFileName(String downloadFileName) {
            download_mmkv.putString(KEY_GIT_DOWNLOAD_FILE_NAME, downloadFileName);
            EventBus.getDefault().post(new SettingsChangeEvent(KEY_GIT_DOWNLOAD_FILE_NAME));
        }
    }

    // utils
    public static boolean isValidHostName(String hostName) {
        // 检查域名是否为空
        if (hostName == null || hostName.trim().isEmpty()) {
            return false;
        }

        // 检查是否包含空格等非法字符
        return !hostName.contains(" ") && !hostName.contains("\\") && !hostName.contains("/");
    }

    public static boolean isValidDomain(String domain) {
        if (domain == null || domain.isEmpty()) {
            return false;
        }

        // 域名长度限制
        if (domain.length() > 253) {
            return false;
        }

        // 域名不能以点或连字符开头或结尾
        if (domain.startsWith(".") || domain.endsWith(".") ||
                domain.startsWith("-") || domain.endsWith("-")) {
            return false;
        }

        // 分割域名各部分进行验证
        String[] parts = domain.split("\\.");

        // 至少需要两部分（如 example.com）
        if (parts.length < 2) {
            return false;
        }

        for (String part : parts) {
            // 每部分不能为空且长度不超过63
            if (part.isEmpty() || part.length() > 63) {
                return false;
            }

            // 不能以连字符开头或结尾
            if (part.startsWith("-") || part.endsWith("-")) {
                return false;
            }

            // 只能包含字母、数字和连字符
            if (!part.matches("^[a-zA-Z0-9-]+$")) {
                return false;
            }
        }

        return true;
    }

    public static boolean isValidDomainOrUrl(String input) {
        if (input == null || input.isEmpty()) {
            return false;
        }

        // 如果是完整 URL，提取域名部分
        if (input.startsWith("http://") || input.startsWith("https://")) {
            try {
                java.net.URL parsedUrl = new java.net.URL(input);
                String host = parsedUrl.getHost();
                return isValidDomain(host);
            } catch (Exception e) {
                return false;
            }
        }

        // 否则按普通域名验证
        return isValidDomain(input);
    }

    public static void askForRestart(Context context) {
        MessageDialog.build()
                .setTitle(com.widget.noname.function.functionlibrary.R.string.common_tip)
                .setMessage(R.string.config_info_restart_required)
                .setCancelable(false)
                .setOkButton(android.R.string.ok, (baseDialog, view) -> {
                    restartApp(context);
                    return false;
                })
                .show();
    }

    public static void restartApp(Context context) {
        PackageManager packageManager = context.getPackageManager();
        Intent launchIntent = packageManager.getLaunchIntentForPackage(context.getPackageName());
        if (launchIntent != null) {
            // 设置Intent标志，确保新的Activity作为新的任务栈顶部运行，并清除当前任务栈
            launchIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            // 启动主Activity
            context.startActivity(launchIntent);
        }
        try {
            // 杀掉当前进程
            android.os.Process.killProcess(android.os.Process.myPid());
            // 退出Java虚拟机
            System.exit(0);
        } catch (Exception e) {
            // 处理启动Activity时可能出现的异常
            e.printStackTrace();
        }
    }

    public static void restartActivity(Activity activity) {
        // 使用 Android 提供的 recreate() 方法
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.HONEYCOMB) {
            activity.recreate();
        } else {
            // 对于旧版本 Android
            Intent intent = activity.getIntent();
            activity.finish();
            activity.startActivity(intent);
        }
    }

    public static MessageDialog getPrivacyPolicyDialog() {
        return getPrivacyPolicyDialog(context.getString(R.string.permission_dialog_title_privacy_agreement));
    }

    public static MessageDialog getPrivacyPolicyDialog(String title) {
        return getPrivacyPolicyDialog(title, getPrivacyPolicyContentForDialog());
    }

    /**
     * 用指定标题与正文构建隐私协议弹窗。
     *
     * <p>正文可覆盖，是为了「政策更新」时能在最前面加上一段
     * 「本次更新了什么」—— 只换标题、正文照旧的话，用户会觉得
     * 只是又被要求点一次，不知道该关注哪里。
     */
    public static MessageDialog getPrivacyPolicyDialog(String title, String content) {
        return DialogXUtil.showReadRequiredDialog(
                        R.string.permission_action_agree,
                        (baseDialog, view) -> {
                            mmkv.putBoolean(KEY_PRIVACY_POLICY, true);
                            // 记下同意的是哪一版：政策更新后版本号变化，会再次要求确认
                            mmkv.putInt(KEY_PRIVACY_POLICY_VERSION, PRIVACY_POLICY_VERSION);
                            return false;
                        },
                        R.string.permission_action_disagree_enter_browse_mode,
                        (baseDialog, view) -> {
                            mmkv.putBoolean(KEY_PRIVACY_POLICY, false);
                            return false;
                        },
                        // 未滚动到底部就点「同意」时的提示
                        R.string.permission_info_read_agreement_completely
                )
                .setTitle(title)
                .setMessage(content)
                .setCancelable(false);
    }

    /**
     * 用户是否同意过<b>当前这一版</b>隐私政策。
     *
     * <p>只记「同意过」是不够的：政策改过之后（新增权限、改变数据处理方式），
     * 老的「已同意」不该再算数 —— 用户当初同意的是另一份文本。
     * 所以这里同时比对版本号，版本变了就要求重新确认。
     */
    public static boolean hasAgreedToPrivacyPolicy() {
        boolean agreed = mmkv.getBoolean(KEY_PRIVACY_POLICY, false);
        if (!agreed) {
            return false;
        }
        // 老版本用户没存过版本号，视为「同意过旧版」——需要重新确认
        int agreedVersion = mmkv.getInt(KEY_PRIVACY_POLICY_VERSION, 0);
        return agreedVersion >= getPrivacyPolicyVersion();
    }

    /**
     * 当前隐私政策的版本号。
     *
     * <p><b>每次修改 privacy 文本都必须 +1</b>，否则老用户不会被要求重新确认。
     */
    public static int getPrivacyPolicyVersion() {
        return PRIVACY_POLICY_VERSION;
    }

    /**
     * 隐私政策版本。改了 permission_content_privacy_agreement_full 就要 +1
     */
    public static final int PRIVACY_POLICY_VERSION = 2;

    public static final String KEY_PRIVACY_POLICY_VERSION = "privacy_policy_version";

    /**
     * 用户上次同意隐私政策时对应的版本号；从未同意过返回 0。
     *
     * <p>用来区分「首次启动」和「政策更新过」——两者文案不同，
     * 老用户需要知道为什么又要看一遍。
     */
    public static int getLastAgreedPrivacyVersion() {
        return mmkv.getInt(KEY_PRIVACY_POLICY_VERSION, 0);
    }

    /**
     * 隐私协议正文。
     *
     * <p>改动 {@code permission_content_privacy_agreement_full} 之后，
     * 必须同时提升 {@link #PRIVACY_POLICY_VERSION}，
     * 否则老用户不会被要求重新确认。
     */
    public static String getPrivacyPolicyContentForDialog() {
        return context.getString(R.string.permission_content_privacy_agreement_full);
    }

    public static void chooseTheme() {
        ArrayList<String> entries = Settings.getAllCustomThemes();

        final int[] selectedIndex = {entries.indexOf(Settings.getCustomTheme())};
        MessageMenu.show(entries.toArray(new String[0]))
                .setTitle(R.string.theme_title_select)
                .setAutoTintIconInLightOrDarkMode(true)
                .setShowSelectedBackgroundTips(Settings.getDialogTheme().equals("com.kongzue.dialogx.style.MIUIStyle"))
                .setOnMenuItemClickListener(new OnMenuItemSelectListener<>() {
                    @Override
                    public void onOneItemSelect(MessageMenu dialog, CharSequence text, int index, boolean select) {
                        selectedIndex[0] = index;
                    }
                }).setOkButton(android.R.string.ok, new OnMenuButtonClickListener<MessageMenu>() {
                    @Override
                    public boolean onClick(MessageMenu baseDialog, View v) {
                        // 更新当前值
                        var value = entries.get(selectedIndex[0]).toString();
                        Settings.setCustomTheme(value);
                        tip(R.string.theme_settings_toast_changed).iconSuccess().show();
                        return false;
                    }
                })
                .setCancelButton(android.R.string.cancel)
                .setSelection(selectedIndex[0]);
    }
}
