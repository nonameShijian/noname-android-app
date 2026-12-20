package com.widget.noname.upgrade;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.drawable.Drawable;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.TextView;

import com.kongzue.dialogx.dialogs.MessageDialog;
import com.norman.webviewup.lib.WebViewUpgrade;
import com.widget.noname.common.util.FileConstant;
import com.widget.noname.Settings;
import com.widget.noname.function.functionlibrary.R;

import java.io.File;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@SuppressLint("WebViewApiAvailability")
public class WebViewSelectionActivity extends Activity {

    private static final String TAG = "WebViewSelection";

    private static String LAST_SELECTED_WEBVIEW_PACKAGE;

    public static final String[] WEBVIEW_PACKAGES = {
            "com.android.chrome",
            "com.android.webview",
            "com.google.android.webview",
            "com.google.android.webview.beta",
            "com.google.android.webview.canary",
            "com.google.android.webview.dev",
            "com.huawei.webview",
            "org.bromite.webview"
    };

    public static String SELECTED_WEBVIEW_PACKAGE;

    /** 所有可选项（系统 + 下载），key 为唯一标识，用于统一单选 */
    private final Map<String, LinearLayout> map = new LinkedHashMap<>();

    /** 下载项使用的 key 前缀，避免与包名冲突 */
    private static final String KEY_DOWNLOADED_PREFIX = "downloaded:";

    private static final int NOT_INSTALL = R.string.common_not_install;

    private static final int UNSUPPORTED = R.string.common_unsupported;

    private static final int NOT_ENABLED = R.string.common_not_enabled;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_webview_selector);

        // 后台扫描一次下载目录：把丢失了登记记录的历史下载 APK 补回列表。
        // 旧版本只靠「待安装」记录让文件显示，该记录被清掉后文件会从界面上消失。
        new Thread(() -> {
            if (WebViewUpgradeUtils.recoverOrphanedDownloads(getApplicationContext())) {
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        recreate();
                    }
                });
            }
        }, "webview-download-recover").start();

        // 设置全屏沉浸模式
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // Android 11 (API 30) 及以上推荐使用 WindowInsetsController
            getWindow().setDecorFitsSystemWindows(false);
            WindowInsetsController controller = getWindow().getInsetsController();
            if (controller != null) {
                // 隐藏状态栏和导航栏
                controller.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                // 设置系统栏在边缘手势时才显示（手势导航模式）
                controller.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        }
        else {
            // Android 10 (API 29) 及以下使用旧的 flags
            View decorView = getWindow().getDecorView();
            int uiOptions = View.SYSTEM_UI_FLAG_FULLSCREEN // 隐藏状态栏
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION // 隐藏导航栏
                    | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY; // 沉浸式粘性模式，用户从边缘滑动可临时显示，稍后自动隐藏
            decorView.setSystemUiVisibility(uiOptions);
        }

        // 用未经 hook 的系统查询：替换生效后 WebViewUpgrade 那个接口
        // 返回的是「应用正在使用的」包，不能当作系统默认值
        String systemWebViewPackageName = SystemWebViewInfo.getPackageName(this);
        PackageManager packageManager = getPackageManager();
        // 安卓8以下的设备，选任意安装的,符合条件的WebView App
        if (systemWebViewPackageName == null) {
            for (String packageName : WEBVIEW_PACKAGES) {
                try {
                    ApplicationInfo appInfo = packageManager.getApplicationInfo(packageName, 0);
                    if (hasWebViewLibrary(appInfo)) {
                        systemWebViewPackageName = packageName;
                        break;
                    }
                } catch (PackageManager.NameNotFoundException ignored) {

                }
            }
        }

        LAST_SELECTED_WEBVIEW_PACKAGE = getSharedPreferences(FileConstant.PREFS_NAME, MODE_PRIVATE)
                .getString("selectedWebviewPackage", systemWebViewPackageName);

        Log.e(TAG, "存储值: " + LAST_SELECTED_WEBVIEW_PACKAGE);
        if (SELECTED_WEBVIEW_PACKAGE == null) {
            SELECTED_WEBVIEW_PACKAGE = LAST_SELECTED_WEBVIEW_PACKAGE;
            Log.e(TAG, "没被提前赋值");
        }
        else {
            Log.e(TAG, "被提前赋值");
        }
        Log.e(TAG, "初始化: " + SELECTED_WEBVIEW_PACKAGE);

        LinearLayout webViewContainer = findViewById(R.id.web_view_container);

        // ---- 系统 WebView：设备上已安装、可作为内核的包 ----
        addSectionTitle(webViewContainer, R.string.webview_section_system);
        boolean anySystem = false;
        for (String packageName : WEBVIEW_PACKAGES) {
            // 未安装的包不再显示
            if (!isInstalledPackage(packageName)) {
                continue;
            }
            anySystem = true;
            LinearLayout webViewLayout = addWebViewOption(webViewContainer, packageName);
            map.put(packageName, webViewLayout);
            updateWebViewOption(webViewLayout, packageName);
        }
        if (!anySystem) {
            addEmptyHint(webViewContainer, R.string.webview_section_system_empty);
        }

        // ---- 下载 WebView：通过在线源下载到本地的包 ----
        addSectionTitle(webViewContainer, R.string.webview_section_downloaded);
        List<WebViewUpgradeUtils.DownloadedEntry> downloaded =
                WebViewUpgradeUtils.getDownloadedEntries(this);
        // 兼容：早期版本下载时还没有记录表，若当前有待安装包但列表里没有，补一条
        File pending = WebViewUpgradeUtils.getPendingApk(this);
        String pendingVersion = WebViewUpgradeUtils.getPendingApkVersion(this);
        if (pending != null && pendingVersion != null) {
            boolean exists = false;
            for (WebViewUpgradeUtils.DownloadedEntry e : downloaded) {
                if (e.apkPath.equals(pending.getAbsolutePath())) {
                    exists = true;
                    break;
                }
            }
            if (!exists) {
                downloaded.add(0, new WebViewUpgradeUtils.DownloadedEntry(
                        pending.getAbsolutePath(),
                        WebViewUpgradeUtils.getPendingApkPackageName(this),
                        pendingVersion, "", System.currentTimeMillis()));
            }
        }
        if (downloaded.isEmpty()) {
            addEmptyHint(webViewContainer, R.string.webview_section_downloaded_empty);
        }
        else {
            for (WebViewUpgradeUtils.DownloadedEntry entry : downloaded) {
                LinearLayout row = addDownloadedOption(webViewContainer, entry);
                map.put(KEY_DOWNLOADED_PREFIX + entry.apkPath, row);
            }
        }
    }

    /** 分组标题 */
    private void addSectionTitle(LinearLayout container, int titleRes) {
        TextView title = new TextView(this);
        title.setText(titleRes);
        title.setTextSize(18);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(getResources().getColor(R.color.primary_text_color));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = 24;
        lp.bottomMargin = 12;
        title.setLayoutParams(lp);
        container.addView(title);
    }

    /** 分组的空状态提示 */
    @SuppressLint("SetTextI18n")
    private void addEmptyHint(LinearLayout container, int hintRes) {
        TextView hint = new TextView(this);
        hint.setText(hintRes);
        hint.setTextSize(14);
        hint.setTextColor(getResources().getColor(R.color.secondary_text_color));
        hint.setPadding(16, 16, 16, 32);
        container.addView(hint);
    }

    /**
     * 一条「下载 WebView」选项。
     *
     * <p>选中后把该 APK 登记为待安装，下次启动时生效；
     * 长按可以删除这条下载。
     */
    @SuppressLint("SetTextI18n")
    private LinearLayout addDownloadedOption(LinearLayout container,
                                             WebViewUpgradeUtils.DownloadedEntry entry) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(16, 16, 16, 30);
        row.setBackgroundResource(R.drawable.item_background);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = 25;
        row.setLayoutParams(lp);

        ImageView iconView = new ImageView(this);
        iconView.setLayoutParams(new LinearLayout.LayoutParams(0, 150, 1));
        iconView.setImageDrawable(getDrawable(R.drawable.com_google_android_webview));

        LinearLayout textContainer = new LinearLayout(this);
        textContainer.setOrientation(LinearLayout.VERTICAL);
        textContainer.setLayoutParams(new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 3));

        // 标题：与系统项一致，显示应用名（查不到时退回包名，再退回「下载的 WebView」）
        String appLabel = entry.packageName != null && !entry.packageName.isEmpty()
                ? getAppName(entry.packageName) : null;
        TextView titleView = new TextView(this);
        if (appLabel != null && !appLabel.isEmpty()) {
            titleView.setText(appLabel);
        }
        else if (entry.packageName != null && !entry.packageName.isEmpty()) {
            titleView.setText(entry.packageName);
        }
        else {
            titleView.setText(R.string.webview_section_downloaded);
        }
        titleView.setTextSize(18);
        titleView.setTextColor(getResources().getColor(R.color.primary_text_color));

        // 副标题：版本号，并在当前生效时标注「本APP正在使用」
        TextView subtitleView = new TextView(this);
        String subtitle = entry.version;
        if (WebViewUpgradeUtils.getPendingApkVersion(this) != null
                && entry.version.equals(WebViewUpgradeUtils.getPendingApkVersion(this))) {
            subtitle = subtitle + "(" + getString(R.string.common_app_in_use) + ")";
        }
        subtitleView.setText(subtitle);
        subtitleView.setTextSize(16);
        subtitleView.setTextColor(getResources().getColor(R.color.secondary_text_color));

        textContainer.addView(titleView);
        textContainer.addView(subtitleView);

        // 单选按钮：与上方系统项共用同一套选中逻辑
        RadioButton radioButton = new RadioButton(this);
        radioButton.setLayoutParams(new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        radioButton.setTag("choose");
        radioButton.setId(View.generateViewId());

        final String key = KEY_DOWNLOADED_PREFIX + entry.apkPath;
        radioButton.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (isChecked) {
                clearOtherSelections(key);
                titleView.setTextColor(0xFF55A7C3);
                subtitleView.setTextColor(0xFF55A7C3);
                // 选中下载项：记为待安装，下次启动生效
                WebViewUpgradeUtils.setPendingApk(this, entry.apkPath, entry.version);
            }
            else {
                titleView.setTextColor(getResources().getColor(R.color.primary_text_color));
                subtitleView.setTextColor(getResources().getColor(R.color.secondary_text_color));
            }
        });

        row.setOnClickListener(v -> {
            if (radioButton.isEnabled()) {
                radioButton.performClick();
            }
        });
        row.setOnLongClickListener(v -> {
            confirmDeleteDownloaded(entry);
            return true;
        });

        // 当前生效的是这个下载包时，默认选中
        String pendingVer = WebViewUpgradeUtils.getPendingApkVersion(this);
        if (pendingVer != null && pendingVer.equals(entry.version)) {
            radioButton.setChecked(true);
        }

        row.addView(iconView);
        row.addView(textContainer);
        row.addView(radioButton);

        container.addView(row);
        return row;
    }

    /** 取消除 keepKey 以外的所有选择（系统项与下载项统一处理） */
    private void clearOtherSelections(String keepKey) {
        for (Map.Entry<String, LinearLayout> e : map.entrySet()) {
            if (e.getKey().equals(keepKey)) {
                continue;
            }
            LinearLayout row = e.getValue();
            if (row == null) {
                continue;
            }
            RadioButton rb = row.findViewWithTag("choose");
            if (rb != null) {
                rb.setChecked(false);
            }
        }
    }

    /** 该包是否已安装 */
    private boolean isInstalledPackage(String packageName) {
        try {
            getPackageManager().getApplicationInfo(packageName, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    /** 确认删除某个下载的包 */
    private void confirmDeleteDownloaded(WebViewUpgradeUtils.DownloadedEntry entry) {
        MessageDialog.build()
                .setTitle(R.string.webview_delete_downloaded_title)
                .setMessage(getString(R.string.webview_delete_downloaded_msg, entry.version))
                .setOkButton(android.R.string.ok, (dialog, view) -> {
                    WebViewUpgradeUtils.removeDownloadedEntry(this, entry.apkPath);
                    recreate();
                    return false;
                })
                .setCancelButton(android.R.string.cancel)
                .show();
    }

    @Override
    protected void onResume() {
        super.onResume();

        for (String packageName : WEBVIEW_PACKAGES) {
            updateWebViewOption(map.get(packageName), packageName);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        // 如果不一致
        if (!LAST_SELECTED_WEBVIEW_PACKAGE.equals(SELECTED_WEBVIEW_PACKAGE)) {
            // 重启
            Settings.restartApp(this);
        }
    }

    private LinearLayout addWebViewOption(LinearLayout container, String packageName) {
        LinearLayout webViewLayout = new LinearLayout(this);
        webViewLayout.setClickable(true);
        webViewLayout.setFocusable(true);
        webViewLayout.setOrientation(LinearLayout.HORIZONTAL);
        webViewLayout.setPadding(16, 16, 16, 30);
        webViewLayout.setBackgroundResource(R.drawable.item_background);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        layoutParams.bottomMargin = 25; // 下边距
        webViewLayout.setLayoutParams(layoutParams);

        // 设置 LayoutParams 以便于控制视图间的宽度分配
        LinearLayout.LayoutParams paramsIcon = new LinearLayout.LayoutParams(0, 150, 1); // 图标
        LinearLayout.LayoutParams paramsTexts = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 3); // 文本占3份
        LinearLayout.LayoutParams paramsRadioButton = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1); // RadioButton 占1份


        ImageView iconView = new ImageView(this);
        iconView.setTag("packageIcon");
        iconView.setLayoutParams(paramsIcon);

        // 创建一个垂直方向的 LinearLayout 来包含两个 TextView
        LinearLayout textContainer = new LinearLayout(this);
        textContainer.setOrientation(LinearLayout.VERTICAL);
        textContainer.setLayoutParams(paramsTexts);

        TextView titleView = new TextView(this);
        titleView.setTag("packageName");
        titleView.setTextSize(18);
        titleView.setTextColor(getResources().getColor(R.color.primary_text_color));

        TextView subtitleView = new TextView(this);
        subtitleView.setTag("packageVersion");
        subtitleView.setTextSize(16);
        subtitleView.setTextColor(getResources().getColor(R.color.secondary_text_color));

        int defaultTextColor = titleView.getCurrentTextColor();

        textContainer.addView(titleView);
        textContainer.addView(subtitleView);

        RadioButton radioButton = new RadioButton(this);
        radioButton.setLayoutParams(paramsRadioButton);
        radioButton.setTag("choose");
        radioButton.setId(View.generateViewId());
        radioButton.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (isChecked) {
                // 取消其它选项（含下载项）
                clearOtherSelections(packageName);

                titleView.setTextColor(0xFF55A7C3);
                subtitleView.setTextColor(0xFF55A7C3);

                SELECTED_WEBVIEW_PACKAGE = packageName;
                getSharedPreferences(FileConstant.PREFS_NAME, MODE_PRIVATE)
                        .edit()
                        .putString("selectedWebviewPackage", SELECTED_WEBVIEW_PACKAGE)
                        .apply();
            }
            else {
                titleView.setTextColor(defaultTextColor);
                subtitleView.setTextColor(defaultTextColor);
            }
        });

        // 当LinearLayout被点击时，模拟RadioButton被点击
        webViewLayout.setOnClickListener(v -> {
            if (radioButton.isEnabled()) {
                radioButton.performClick();
            }
        });

        if (SELECTED_WEBVIEW_PACKAGE.equals(packageName)) {
            radioButton.setChecked(true);
        }

        webViewLayout.addView(iconView);
        webViewLayout.addView(textContainer);
        webViewLayout.addView(radioButton);

        container.addView(webViewLayout);

        return webViewLayout;
    }

    @SuppressLint("SetTextI18n")
    private void updateWebViewOption(LinearLayout webViewLayout, String packageName) {
        if (webViewLayout == null) return;

        ImageView iconView = webViewLayout.findViewWithTag("packageIcon");
        if (iconView != null) {
            Drawable drawable = getDrawableForPackage(packageName);
            if (drawable != null) {
                iconView.setImageDrawable(drawable);
            } else {
                int resId = getResources().getIdentifier(packageName.toLowerCase().replace(".", "_"), "drawable", getPackageName());
                Drawable defaultDrawable;
                if (resId != 0) {
                    // 如果找到了对应包名的图片资源
                    defaultDrawable = getResources().getDrawable(resId, null);
                } else {
                    // 如果没有找到，则使用默认图标
                    defaultDrawable = getResources().getDrawable(R.drawable.com_google_android_webview, null);
                }
                iconView.setImageDrawable(defaultDrawable);
            }
        }

        TextView titleView = webViewLayout.findViewWithTag("packageName");
        if (titleView != null) {
            String appName = getAppName(packageName);
            if (appName != null) {
                titleView.setText(appName);
            }
            else {
                titleView.setText(packageName);
            }
        }

        TextView subtitleView = webViewLayout.findViewWithTag("packageVersion");
        String versionName = getVersionName(packageName);
        // 只有「正常可用」的包才需要用真实版本号覆盖：
        // getVersionName 返回的可能是「未安装 / 不支持此版本 / 未启用」等状态文字，
        // 那些是判断结果，不能被版本号顶掉。
        // 之所以要覆盖，是因为 PMS hook 生效后 PackageManager 返回的是被替换后的版本。
        boolean stateText = versionName.equals(getString(NOT_INSTALL))
                || versionName.equals(getString(UNSUPPORTED))
                || versionName.equals(getString(NOT_ENABLED));
        if (!stateText) {
            String realVersion = SystemWebViewInfo.getVersionNameOf(this, packageName);
            if (realVersion != null) {
                versionName = realVersion;
            }
        }

        if (subtitleView != null) {
            // 注意：这里必须用未经 hook 的系统查询。
            // WebViewUpgrade.getSystemWebViewPackageName() 在替换生效后会返回
            // 「应用正在使用的」WebView，且库有缓存，不能再代表系统原本的实现。
            String systemWebViewPackageName = SystemWebViewInfo.getPackageName(this);
            String selected_webview_package = getSharedPreferences(FileConstant.PREFS_NAME, MODE_PRIVATE)
                    .getString("selectedWebviewPackage", systemWebViewPackageName);
            // 若应用当前是通过下载的包运行，那么系统包就不该再标「本APP正在使用」
            boolean runningDownloaded = WebViewUpgradeUtils.getPendingApkVersion(this) != null;

            subtitleView.setText(versionName);
            if (systemWebViewPackageName != null && systemWebViewPackageName.equals(packageName)) {
                subtitleView.setText(subtitleView.getText() + "(" + getString(R.string.common_system_in_use) + ")");
            }
            if (!runningDownloaded && selected_webview_package != null
                    && selected_webview_package.equals(packageName)) {
                subtitleView.setText(subtitleView.getText() + "(" + getString(R.string.common_app_in_use) + ")");
            }
        }

        RadioButton radioButton = webViewLayout.findViewWithTag("choose");
        boolean enable = !versionName.equals(getString(NOT_INSTALL)) &&
                !versionName.equals(getString(UNSUPPORTED)) &&
                !versionName.equals(getString(NOT_ENABLED));
        radioButton.setEnabled(enable);

        // 调整滤镜
        if (iconView != null) {
            if (enable) {
                iconView.setColorFilter(null);
            }
            else {
                ColorMatrix cm = new ColorMatrix();
                cm.setSaturation(0); // 设置饱和度
                ColorMatrixColorFilter grayColorFilter = new ColorMatrixColorFilter(cm);
                iconView.setColorFilter(grayColorFilter);
            }
        }
    }

    private Drawable getDrawableForPackage(String packageName) {
        try {
            PackageManager packageManager = getPackageManager();
            ApplicationInfo appInfo = packageManager.getApplicationInfo(packageName, 0);
            return appInfo.loadIcon(packageManager);
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    private String getVersionName(String packageName) {
        try {
            PackageManager packageManager = getPackageManager();
            PackageInfo packageInfo = packageManager.getPackageInfo(packageName, PackageManager.GET_META_DATA);
            if (packageInfo.applicationInfo != null) {
                if (!packageInfo.applicationInfo.enabled) {
                    return getString(NOT_ENABLED);
                }
                boolean hasWebViewLibrary = hasWebViewLibrary(packageInfo.applicationInfo);
                if (hasWebViewLibrary) {
                    return packageInfo.versionName;
                }
                else {
                    return getString(UNSUPPORTED);
                }
            }
            return packageInfo.versionName;
        } catch (PackageManager.NameNotFoundException e) {
            return getString(NOT_INSTALL);
        }
    }

    private String getAppName(String packageName) {
        PackageManager packageManager = getPackageManager();
        try {
            ApplicationInfo applicationInfo = packageManager.getApplicationInfo(packageName, 0);
            CharSequence appName = packageManager.getApplicationLabel(applicationInfo);
            return appName != null ? appName.toString() : null;
        } catch (PackageManager.NameNotFoundException ignored) {

        }
        return null;
    }

    public static boolean hasWebViewLibrary(ApplicationInfo applicationInfo) {
        if (applicationInfo.metaData != null) {
            return applicationInfo.metaData.getString("com.android.webview.WebViewLibrary") != null;
        }
        return false;
    }
}
