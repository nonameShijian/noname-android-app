package com.widget.noname.function.functionsettings.subfragment;

import static com.kongzue.dialogx.dialogs.PopTip.tip;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.EditTextPreference;
import androidx.preference.ListPreference;
import androidx.preference.Preference;
import androidx.preference.SeekBarPreference;
import androidx.preference.SwitchPreference;

import com.kongzue.dialogx.dialogs.MessageDialog;
import com.norman.webviewup.lib.WebViewUpgrade;
import com.widget.noname.common.util.FileConstant;
import com.widget.noname.upgrade.WebViewSelectionActivity;
import com.widget.noname.Settings;
import com.widget.noname.function.functionsettings.preference.ThemePreferenceLayouts;
import com.widget.noname.theme.ThemeResolver;
import com.widget.noname.theme.ThemedStyler;
import com.widget.noname.common.util.TutorialConstant;
import com.widget.noname.tutorial.TutorialDirector;
import com.widget.noname.function.functionsettings.R;
import com.widget.noname.function.functionsettings.preference.DialogXPreferenceFragmentCompat;
import com.widget.noname.upgrade.WebViewUpgradeUtils;
import com.widget.noname.upgrade.catalog.WebViewUpdateChecker;
import com.widget.noname.upgrade.catalog.WebViewPackageEntry;
import com.widget.noname.upgrade.catalog.WebViewCatalog;

import java.util.HashMap;
import java.util.Map;

public class SettingsFragment extends DialogXPreferenceFragmentCompat implements Preference.OnPreferenceChangeListener, Preference.OnPreferenceClickListener {
    private static final String TAG = "SettingsFragment";

    @Override
    public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
        setPreferencesFromResource(R.xml.preferences, rootKey);
        syncSettingsWithUI();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        applyThemeColors(view);
    }

    /**
     * 设置页套主题色。
     *
     * <p>先说清楚限制：androidx.preference 1.2.1 的 {@link Preference} <b>没有</b>
     * {@code setTitleTextColor} / {@code setSummaryTextColor}（本项目用的版本取不到），
     * 单条 preference 的标题 / 摘要颜色只能在自定义 layout 里写
     * {@code android:textColor="?android:attr/textColorPrimary"} 才能跟随。
     *
     * <p>所以这一步先把「底色」这一层做对：状态栏下方的列表容器填主题背景色。
     * 深色主题下不会再出现「一整块白底」。条目文字颜色需要改成
     * {@code Preference#setLayoutResource} 才能彻底跟随，属于后续工作。
     *
     * <p>另外设置页依赖的弹窗（下拉选择）已由阶段 2 的主题弹窗覆盖。
     */
    private void applyThemeColors(View view) {
        Context context = requireContext();
        // 设置页和主界面一样，是浮在用户背景图上的半透明面板，不是白底页面。
        // 之前这里用的是 background（白色），结果默认主题下设置页变成一块白底，
        // 与原布局（function_container_background = #66000000 半透明深色）不一致。
        ThemedStyler.panel(view, context);
        ThemePreferenceLayouts.apply(this, context, true);
    }

    // 同步设置
    private void syncSettingsWithUI() {
        // 更新设置
        SwitchPreference preUpdatePreference = findPreference(Settings.KEY_PRE_UPDATE);
        if (preUpdatePreference != null) {
            preUpdatePreference.setChecked(Settings.getPreUpdate());
            preUpdatePreference.setOnPreferenceChangeListener(this);
        }

        // webview设置
        ListPreference protocolPreference = findPreference(Settings.KEY_PROTOCOL);
        if (protocolPreference != null) {
            protocolPreference.setValue(Settings.getProtocol());
            protocolPreference.setOnPreferenceChangeListener(this);
        }

        // 日夜模式
        androidx.preference.ListPreference nightModePreference = findPreference("night_mode");
        if (nightModePreference != null) {
            nightModePreference.setOnPreferenceChangeListener(this);
        }

        EditTextPreference domainPreference = findPreference(Settings.KEY_HOSTNAME);
        if (domainPreference != null) {
            domainPreference.setText(Settings.getHostName());
            domainPreference.setOnPreferenceChangeListener(this);
        }

        SwitchPreference disableLoadAssetsPreference = findPreference(Settings.KEY_DISABLE_LOAD_ASSETS);
        if (disableLoadAssetsPreference != null) {
            disableLoadAssetsPreference.setChecked(Settings.getDisableLoadAssets());
            disableLoadAssetsPreference.setOnPreferenceChangeListener(this);
        }

        SwitchPreference debugModePreference = findPreference(Settings.KEY_DEBUG_MODE);
        if (debugModePreference != null) {
            debugModePreference.setChecked(Settings.getDebugMode());
            debugModePreference.setOnPreferenceChangeListener(this);
        }

        SeekBarPreference fontSizePreference = findPreference(Settings.KEY_FONT_SIZE);
        if (fontSizePreference != null) {
            fontSizePreference.setValue(Settings.getFontSize());
            fontSizePreference.setOnPreferenceChangeListener(this);
        }

        Preference webViewUpgradePreference = findPreference(Settings.KEY_WEBVIEW_UPGRADE);
        if (webViewUpgradePreference != null) {
            webViewUpgradePreference.setOnPreferenceClickListener(this);
            setWebViewUpgradeIcon(webViewUpgradePreference);
        }

        // 检测外部 WebView 更新
        Preference webViewCheckPreference = findPreference(Settings.KEY_WEBVIEW_CHECK_UPDATE);
        if (webViewCheckPreference != null) {
            webViewCheckPreference.setOnPreferenceClickListener(this);
        }

        // 网络设置
        SwitchPreference githubAccelerationPreference = findPreference(Settings.KEY_GITHUB_ACCELERATION);
        if (githubAccelerationPreference != null) {
            githubAccelerationPreference.setChecked(Settings.getGithubAcceleration());
            githubAccelerationPreference.setOnPreferenceChangeListener(this);
        }

        EditTextPreference githubDownloadAccelerationPreference = findPreference(Settings.KEY_GITHUB_DOWNLOAD_ACCELERATION);
        if (githubDownloadAccelerationPreference != null) {
            githubDownloadAccelerationPreference.setText(Settings.getGithubDownloadAcceleration());
            githubDownloadAccelerationPreference.setOnPreferenceChangeListener(this);
        }

        // 功能设置
        SwitchPreference autoStartPreference = findPreference(Settings.KEY_AUTO_START);
        if (autoStartPreference != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                // Android 8+ 有固定快捷方式，自动进入游戏改为快捷方式直达，这项禁用并提示
                autoStartPreference.setChecked(false);
                autoStartPreference.setEnabled(false);
                autoStartPreference.setSummary(com.widget.noname.function.functionlibrary.R
                        .string.pref_summary_auto_enter_game_use_shortcut);
            } else {
                autoStartPreference.setChecked(Settings.getAutoStart());
                autoStartPreference.setOnPreferenceChangeListener(this);
            }
        }

        SwitchPreference splashScreenPreference = findPreference(Settings.KEY_SPLASH_SCREEN);
        if (splashScreenPreference != null) {
            splashScreenPreference.setChecked(Settings.getSplashScreen());
            splashScreenPreference.setOnPreferenceChangeListener(this);
        }

        // 主题

        ListPreference dialogThemePreference = findPreference(Settings.KEY_DIALOG_THEME);
        if (dialogThemePreference != null) {
            dialogThemePreference.setValue(Settings.getDialogTheme());
            dialogThemePreference.setOnPreferenceChangeListener(this);
        }

        ListPreference dialogStyleSourcePreference = findPreference(Settings.KEY_DIALOG_STYLE_SOURCE);
        if (dialogStyleSourcePreference != null) {
            dialogStyleSourcePreference.setValue(Settings.getDialogStyleSource());
            dialogStyleSourcePreference.setOnPreferenceChangeListener(this);
        }

        SwitchPreference soundEffectsPreference = findPreference(Settings.KEY_SOUND_EFFECTS);
        if (soundEffectsPreference != null) {
            soundEffectsPreference.setChecked(Settings.getSoundEffectsEnabled());
            soundEffectsPreference.setOnPreferenceChangeListener(this);
        }

        // 设置所有教程的点击监听
        for (Map.Entry<String, String> entry : tutorialMap.entrySet()) {
            Preference preference = findPreference(entry.getKey());
            if (preference != null) {
                preference.setOnPreferenceClickListener(pref -> {
                    String tutorialKey = entry.getValue();
                    MessageDialog.build()
                            .setTitle(com.widget.noname.function.functionlibrary.R.string.common_tip)
                            .setMessage(getString(com.widget.noname.function.functionlibrary.R.string.common_dialog_confirm_preference_change, preference.getTitle()))
                            .setOkButton(android.R.string.ok, (baseDialog, view) -> {
                                // 两套存储都要重置：TutorialConstant 写的是历史不带版本号的 key，
                                // TutorialDirector 读的是带版本号的 key（联机 / 主题等教程走这条）。
                                // 只重置前者会导致这些教程点了没反应。
                                TutorialConstant.resetTutorial(tutorialKey, requireContext());
                                TutorialDirector.reset(requireContext(), tutorialKey);
                                tip(getString(com.widget.noname.function.functionlibrary.R.string.common_toast_preference_changed, preference.getTitle())).iconSuccess().show();
                                return false;
                            })
                            .setCancelButton(android.R.string.cancel)
                            .show();
                    return true;
                });
            }
        }

        // 关于
        Preference privacyPolicyPreference = findPreference(Settings.KEY_PRIVACY_POLICY);
        if (privacyPolicyPreference != null) {
            privacyPolicyPreference.setOnPreferenceClickListener(this);
        }
    }

    @Override
    public boolean onPreferenceChange(@NonNull Preference preference, Object newValue) {
        switch (preference.getKey()) {
            case "night_mode": {
                Settings.setNightMode((String) newValue);
                // 立刻切入对应模式；Activity 会因配置变更重建
                Settings.applyNightMode();
                return true;
            }
            case Settings.KEY_PROTOCOL: {
                Settings.setProtocol((String) newValue);
                // 因为先加载http/file的indexeddb后切换协议到另一个，会加载不了数据库，所以暂时只能重启
                // 原来是可乐加冰留下来的bug，pauseTimers()全局暂停所有WebView
                // Settings.askForRestart(getContext());
                return true;
            }
            case Settings.KEY_HOSTNAME: {
                if (Settings.isValidHostName((String) newValue)) {
                    // 域名的加载是在cordova初始化时才加载的，只能在MainActivity提前进行替换
                    Settings.setHostName((String) newValue);
                    return true;
                }
                else {
                    tip(getString(com.widget.noname.function.functionlibrary.R.string.network_error_domain_format)).iconError().show();
                    return false;
                }
            }
            case Settings.KEY_FONT_SIZE: {
                Settings.setFontSize((int) newValue);
                return true;
            }
            case Settings.KEY_AUTO_START: {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    return false;
                }
                Settings.setAutoStart((boolean) newValue);
                return true;
            }
            case Settings.KEY_SPLASH_SCREEN: {
                Settings.setSplashScreen((boolean) newValue);
                return true;
            }
            case Settings.KEY_DISABLE_LOAD_ASSETS: {
                Settings.setDisableLoadAssets((boolean) newValue);
                return true;
            }
            case Settings.KEY_DEBUG_MODE: {
                Settings.setDebugMode((boolean) newValue);
                return true;
            }
            case Settings.KEY_DIALOG_THEME: {
                Settings.setDialogTheme((String) newValue);
                // 与启动时共用同一份加载逻辑，避免两处行为不一致
                if (com.widget.noname.MyApplication.applyDialogTheme()) {
                    tip(com.widget.noname.function.functionlibrary.R.string.common_toast_dialog_style_changed).iconSuccess().show();
                } else {
                    tip(com.widget.noname.function.functionlibrary.R.string.common_error_dialog_style_failed).iconError().show();
                }
                return true;
            }
            case Settings.KEY_DIALOG_STYLE_SOURCE: {
                Settings.setDialogStyleSource((String) newValue);
                // 重新应用一次：切到「跟随主题」要叠上覆盖值，切回「预设」要复位
                com.widget.noname.MyApplication.applyDialogTheme();
                tip(com.widget.noname.function.functionlibrary.R.string.common_toast_dialog_style_changed).iconSuccess().show();
                return true;
            }
            case Settings.KEY_SOUND_EFFECTS: {
                Settings.setSoundEffectsEnabled((boolean) newValue);
                // 关掉时立刻释放 SoundPool，不必等到下次播放
                if (!(boolean) newValue) {
                    com.widget.noname.theme.SoundEffects.reloadAndPreload(requireContext());
                } else {
                    // 打开时播一声，让用户听到效果
                    com.widget.noname.theme.SoundEffects.playSuccess(requireContext());
                }
                return true;
            }
            case Settings.KEY_GITHUB_ACCELERATION: {
                Settings.setGithubAcceleration((boolean) newValue);
                return true;
            }
            case Settings.KEY_GITHUB_DOWNLOAD_ACCELERATION: {
                if (Settings.isValidDomainOrUrl((String) newValue)) {
                    Settings.setGithubDownloadAcceleration((String) newValue);
                    return true;
                }
                else {
                    tip(getString(com.widget.noname.function.functionlibrary.R.string.network_error_domain_format)).iconError().show();
                    return false;
                }
            }
            case Settings.KEY_PRE_UPDATE: {
                Settings.setPreUpdate((boolean) newValue);
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean onPreferenceClick(@NonNull Preference preference) {
        switch (preference.getKey()) {
            case Settings.KEY_PRIVACY_POLICY: {
                Settings.getPrivacyPolicyDialog().show();
                return true;
            }
            case Settings.KEY_WEBVIEW_CHECK_UPDATE: {
                checkWebViewUpdate();
                break;
            }
            case Settings.KEY_WEBVIEW_UPGRADE: {
                if (WebViewUpgradeUtils.UseAssetWebView) {
                    String UpgradeWebViewPackageName = WebViewUpgrade.getUpgradeWebViewPackageName();
                    String UpgradeWebViewVersion = WebViewUpgrade.getUpgradeWebViewVersion();
                    MessageDialog.build()
                            .setTitle(com.widget.noname.function.functionlibrary.R.string.common_tip)
                            .setMessage(getString(com.widget.noname.function.functionlibrary.R.string.webview_update_disabled_message,
                                    UpgradeWebViewPackageName,
                                    UpgradeWebViewVersion))
                            .setOkButton(android.R.string.ok)
                            .show();
                    break;
                }
                Intent intent = new Intent();
                intent.setComponent(new ComponentName(getContext().getPackageName(), WebViewSelectionActivity.class.getCanonicalName()));
                getContext().startActivity(intent);
                break;
            }
        }
        return false;
    }

    /**
     * 从在线源检测系统 WebView 是否有新版。
     *
     * <p>无论结果如何都给用户反馈：网络失败、找不到同包名的更新源、
     * 已是最新、有新版，四种情况分别提示，避免点了没反应。
     */
    private void checkWebViewUpdate() {
        final Context ctx = getContext();
        if (ctx == null) {
            return;
        }
        final Context appCtx = ctx.getApplicationContext();
        tip(com.widget.noname.function.functionlibrary.R.string.webview_check_checking).show();

        new Thread(() -> {
            // 手动检测忽略缓存，取到的就是最新状态
            WebViewCatalog catalog = WebViewCatalog.refresh(appCtx);
            WebViewUpdateChecker.Result r = WebViewUpdateChecker.check(catalog);

            if (!isAdded()) {
                return;
            }
            requireActivity().runOnUiThread(() -> showWebViewCheckResult(r));
        }, "webview-check").start();
    }

    /** 展示检测结果 */
    private void showWebViewCheckResult(@NonNull WebViewUpdateChecker.Result r) {
        int titleRes;
        String message;

        switch (r.status) {
            case HAS_UPDATE: {
                titleRes = com.widget.noname.function.functionlibrary.R.string.webview_check_has_update;
                message = getString(
                        com.widget.noname.function.functionlibrary.R.string.webview_check_has_update_msg,
                        r.systemPackageName, r.systemVersion,
                        r.latest != null ? r.latest.version : "",
                        r.latest != null ? r.latest.getArchDisplay() : "");
                break;
            }
            case UP_TO_DATE: {
                titleRes = com.widget.noname.function.functionlibrary.R.string.webview_check_up_to_date;
                message = getString(
                        com.widget.noname.function.functionlibrary.R.string.webview_check_up_to_date_msg,
                        r.systemPackageName, r.systemVersion,
                        r.latest != null ? r.latest.version : "");
                break;
            }
            case NO_SOURCE: {
                // 常见于 canary / beta / 第三方内核：在线源里没有这个包名
                titleRes = com.widget.noname.function.functionlibrary.R.string.webview_check_no_source;
                message = getString(
                        com.widget.noname.function.functionlibrary.R.string.webview_check_no_source_msg,
                        r.systemPackageName);
                break;
            }
            case NO_INSTALLABLE: {
                titleRes = com.widget.noname.function.functionlibrary.R.string.webview_check_no_installable;
                message = getString(
                        com.widget.noname.function.functionlibrary.R.string.webview_check_no_installable_msg,
                        WebViewUpdateChecker.describeDevice());
                break;
            }
            case LOAD_FAILED:
            default: {
                titleRes = com.widget.noname.function.functionlibrary.R.string.webview_check_failed;
                message = getString(
                        com.widget.noname.function.functionlibrary.R.string.webview_check_failed_msg);
                break;
            }
        }

        MessageDialog builder = MessageDialog.build()
                .setTitle(titleRes)
                .setMessage(message);

        if (r.hasUpdate()) {
            final WebViewPackageEntry target = r.latest;
            builder.setOkButton(
                    com.widget.noname.function.functionlibrary.R.string.webview_check_download,
                    (dialog, v) -> {
                        startWebViewDownload(target);
                        return false;
                    });
            builder.setCancelButton(android.R.string.cancel);
        }
        else {
            builder.setOkButton(android.R.string.ok);
        }
        builder.show();
    }

    /**
     * 下载并安装指定版本的 WebView。
     *
     * <p>下载走 WebViewUpgrade 库自带的 UpgradeDownloadSource：
     * 它以 URL 作为缓存标识，同一个包下载过就不会重复下载，也支持断点续传。
     * 下载过程中显示进度对话框，完成后提示结果。
     */
    private void startWebViewDownload(@NonNull WebViewPackageEntry target) {
        Activity activity = getActivity();
        if (activity == null) {
            return;
        }
        WebViewUpgradeUtils.downloadWithProgress(activity, target);
    }

    @SuppressLint("UseCompatLoadingForDrawables")
    private void setWebViewUpgradeIcon(Preference webViewUpgradePreference) {
        String packageName = getContext().getSharedPreferences(FileConstant.PREFS_NAME, getContext().MODE_PRIVATE).getString("selectedWebviewPackage", WebViewSelectionActivity.WEBVIEW_PACKAGES[0]);
        Drawable drawable = getDrawableForPackage(packageName);
        if (drawable != null) {
            webViewUpgradePreference.setIcon(drawable);
        }
        else {
            int resId = getResources().getIdentifier(packageName.toLowerCase().replace(".", "_"), "drawable", getContext().getPackageName());
            Drawable defaultDrawable;
            if (resId != 0) {
                // 如果找到了对应包名的图片资源
                defaultDrawable = getResources().getDrawable(resId, null);
            } else {
                // 如果没有找到，则使用默认图标
                defaultDrawable = getResources().getDrawable(com.widget.noname.function.functionlibrary.R.drawable.com_google_android_webview, null);
            }
            webViewUpgradePreference.setIcon(defaultDrawable);
        }
    }

    private Drawable getDrawableForPackage(String packageName) {
        try {
            PackageManager packageManager = getContext().getPackageManager();
            ApplicationInfo appInfo = packageManager.getApplicationInfo(packageName, 0);
            return appInfo.loadIcon(packageManager);
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    // 教程映射表
    private Map<String, String> tutorialMap = new HashMap<String, String>() {{
        put("reset_tutorial_in_launch_activity", TutorialConstant.TUTORIAL_IN_LAUNCH_ACTIVITY);
        put("reset_tutorial_in_function_game_shell", TutorialConstant.TUTORIAL_IN_FUNCTION_GAME_SHELL);
        put("reset_tutorial_in_function_server", TutorialConstant.TUTORIAL_IN_FUNCTION_SERVER);
        put("reset_tutorial_in_import_file_fragment", TutorialConstant.TUTORIAL_IN_FUNCTION_IMPORT_IMPORT_FILE_FRAGMENT);
        put("reset_tutorial_in_manual_directory_select_fragment", TutorialConstant.TUTORIAL_IN_FUNCTION_IMPORT_MANUAL_DIRECTORY_SELECT_FRAGMENT);
        put("reset_tutorial_in_migration_fragment", TutorialConstant.TUTORIAL_IN_FUNCTION_IMPORT_MIGRATION_FRAGMENT);
        put("reset_tutorial_in_asset_fragment", TutorialConstant.TUTORIAL_IN_FUNCTION_VERSION_ASSET_FRAGMENT);
        put("reset_tutorial_in_version_control_fragment", TutorialConstant.TUTORIAL_IN_FUNCTION_VERSION_VERSION_CONTROL_FRAGMENT);
        put("reset_tutorial_in_update_source_fragment", TutorialConstant.TUTORIAL_IN_FUNCTION_VERSION_UPDATE_SOURCE_FRAGMENT);
        put("reset_tutorial_in_ext_manage_fragment", TutorialConstant.TUTORIAL_IN_FUNCTION_VERSION_VERSION_EXT_MANAGE_FRAGMENT);
        put("reset_tutorial_in_theme_switch_fragment", TutorialConstant.TUTORIAL_IN_FUNCTION_THEME_THEME_SWITCH_FRAGMENT);
    }};
}

