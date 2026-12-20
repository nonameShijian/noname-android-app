package com.widget.noname;

import static com.kongzue.dialogx.dialogs.PopTip.tip;
import static com.kongzue.dialogx.interfaces.BaseDialog.BUTTON_SELECT_RESULT.BUTTON_OK;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.AnimatorSet;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ComponentName;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.text.TextUtils;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.RequiresApi;
import androidx.lifecycle.ViewModelProvider;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.kongzue.dialogx.DialogX;
import com.kongzue.dialogx.dialogs.CustomDialog;
import com.kongzue.dialogx.dialogs.GuideDialog;
import com.kongzue.dialogx.dialogs.MessageDialog;
import com.kongzue.dialogx.dialogs.WaitDialog;
import com.kongzue.dialogx.interfaces.BaseDialog;
import com.kongzue.dialogx.util.DialogListBuilder;
import com.widget.noname.common.util.PagerHelper;
import com.widget.noname.upgrade.WebViewUpgradeAppCompatActivity;
import com.widget.noname.upgrade.WebViewUpgradeUtils;
import com.widget.noname.upgrade.catalog.WebViewCatalog;
import com.widget.noname.upgrade.catalog.WebViewPackageEntry;
import com.widget.noname.upgrade.catalog.WebViewUpdateChecker;
import com.tencent.mmkv.MMKV;
import com.widget.noname.common.animation.AnimatorUtil;
import com.widget.noname.common.util.FileConstant;
import com.widget.noname.common.util.NonameCompatLauncher;
import com.widget.noname.common.util.PendingExtensionImport;
import com.widget.noname.common.util.TutorialConstant;
import com.widget.noname.tutorial.Tutorial;
import com.widget.noname.tutorial.TutorialDirector;
import com.widget.noname.function.functionlibrary.config.ImportConfig;
import com.widget.noname.function.functionlibrary.data.ImportEventViewModel;
import com.widget.noname.decompress.DecompressCallback;
import com.widget.noname.decompress.DecompressHelper;
import com.widget.noname.eventbus.ActivityResultEvent;
import com.widget.noname.eventbus.EnableImportedExtensionEvent;
import com.widget.noname.eventbus.GameStartEvent;
import com.widget.noname.eventbus.SettingsChangeEvent;
import com.widget.noname.eventbus.UriReceivedEvent;
import com.widget.noname.function.FunctionBean;
import com.widget.noname.function.FunctionManager;
import com.widget.noname.function.functionlibrary.R;
import com.widget.noname.function.FunctionKey;
import com.widget.noname.startup.HostsLoader;
import com.widget.noname.startup.StartupTasks;
import com.widget.noname.theme.ThemeIntegrity;
import com.widget.noname.nativelib.NativeLib;
import com.widget.noname.nonameui.NButton;
import com.widget.noname.okhttp.DownloadService;
import com.widget.noname.okhttp.HostsDns;
import com.widget.noname.common.util.DialogXUtil;
import com.widget.noname.common.util.FileUtil;
import com.widget.noname.util.GitHubUtil;
import com.widget.noname.util.VersionShortcutUtil;
import com.widget.noname.common.util.NodeUtil;
import com.widget.noname.common.util.ShizukuUtil;
import com.widget.noname.util.ShizukuServiceInstaller;
import com.widget.noname.common.util.VPNDetectionHelper;

import org.greenrobot.eventbus.EventBus;
import org.greenrobot.eventbus.Subscribe;
import org.greenrobot.eventbus.ThreadMode;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import io.noties.prism4j.annotations.PrismBundle;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

@PrismBundle(
        includeAll = true,
        grammarLocatorClassName = ".common.prism4j.GrammarLocatorDef"
)
@SuppressLint("CustomSplashScreen")
public class LaunchActivity extends WebViewUpgradeAppCompatActivity implements View.OnClickListener {
    public static boolean _startedNodeAlready = false;

    private static final String TAG = "LaunchActivity";

    private FunctionManager functionManager = null;
    private ViewGroup functionContainer = null;
    private ViewGroup lunchViewContainer = null;
    private ImageView backgroundImage = null;
    private ImportEventViewModel viewModel;
    private DecompressHelper decompressHelper;
    private TextView versionText;
    private WaitDialog waitDialog;

    private final View.OnClickListener functionButtonListener = v -> {
        if (v instanceof NButton) {

            // 用稳定 key（类名）而不是显示文本，避免切换语言后失效
            Object tag = v.getTag();
            if (!(tag instanceof String)) {
                return;
            }
            String functionKey = (String) tag;
            boolean checked = functionManager.checkToSwitch(functionKey);

            if (checked) {
                showFunctionContainer();
            }
        }
    };

    NativeLib nativeLib;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        // WebView 数据目录后缀必须在本进程创建第一个 WebView 之前设置。
        // 不再交给 MyApplication（那里读到的是启动时的旧主体），这里按当前主体设置。
        String dataDirGamePath = MMKV.defaultMMKV().getString(FileConstant.GAME_PATH_KEY, null);
        com.widget.noname.util.WebViewDataDir.ensureApplied(
                dataDirGamePath == null || dataDirGamePath.isEmpty()
                        ? null : new File(dataDirGamePath).getName());

        super.onCreate(savedInstanceState);

        GitHubUtil.init(this);
        // ShizukuUtil 在 :Common，看不到本模块的 UserService 与 IUserService，
        // 由 ShizukuServiceInstaller 完成注入（细节见该类注释）。
        ShizukuServiceInstaller.install();
        ShizukuUtil.initShizuku(this);

        setContentView(R.layout.activity_launch2);

        // 内置主题的释放与校验。
        // 目的仍是防止用户替换内置主题素材，但不再每次启动都重写 20MB：
        // 启动时只比对磁盘文件大小（见 ThemeIntegrity），一致就跳过；
        // 不一致才删除并重新释放，且整个过程放在后台线程，不阻塞界面。
        ensureBuiltInThemes();

        backgroundImage = findViewById(R.id.image_background);
        setBackgroundImage();

        functionContainer = findViewById(R.id.function_container);
        // 功能页容器是盖在用户背景图上的面板：颜色 / 圆角跟随主题
        com.widget.noname.theme.ThemedStyler.panel(functionContainer, this);
        lunchViewContainer = findViewById(R.id.main_view);

        findViewById(R.id.root_view).setOnClickListener(v -> {
            if ((null != functionManager) && functionManager.onBackPressed()) {
                hideFunctionContainer();
            }
        });

        versionText = findViewById(R.id.text_app_version);
        String pkName = getPackageName();
        try {
            versionText.setText(getString(R.string.common_info_app_version, getPackageManager().getPackageInfo(pkName, 0).versionName));
        } catch (PackageManager.NameNotFoundException e) {
            e.printStackTrace();
            versionText.setText(
                    getString(
                            R.string.common_info_app_version,
                            getString(R.string.common_error_parsing_failed)
                    )
            );
        }

        // waitDialog = WaitDialog.show(this, getString(R.string.notification_progress_checking_update));

        viewModel = new ViewModelProvider(this).get(ImportEventViewModel.class);
        viewModel.getNavigationEvent().observe(this, event -> {
            if (event == null) return;

            Log.d(TAG, "navigateTo: " + event.getFunctionName() + " / " + event.getTabName());
            boolean checked = functionManager.checkToSwitch(event.getFunctionName());
            if (checked) {
                showFunctionContainer();
            }
        });

        DecompressCallback callback = new DecompressCallback() {
            @Override
            public void onStart() {
                runOnUiThread(() -> {
                    boolean checked = functionManager.checkToSwitch(FunctionKey.IMPORT);
                    if (checked) {
                        showFunctionContainer();
                    }
                });
                viewModel.postLogEvent(getString(R.string.import_action_start));
            }

            @Override
            public void onProgress(int percent) {
                // 原地更新「导入进度」这一行，不追加新日志
                viewModel.postProgressEvent(getString(R.string.import_status_progress, percent));
            }

            @Override
            public void onLog(String log) {
                viewModel.postLogEvent(log);
            }

            @Override
            public void onSuccess(String extractPath, ImportConfig importConfig) {
                runOnUiThread(() -> {
                    viewModel.postLogEvent(getString(R.string.import_status_success));
                    if (importConfig != null) {
                        if (importConfig.getName().equals("无名杀·本体包") || importConfig.getName().equals("HTML项目包")) {
                            // 记录这次导入的是无名杀本体包。
                            // 旧版无名杀依赖 localStorage.noname_inited 才能找到自己的文件，
                            // 给这个目录打上「是不是无名杀本体」的标识。
                            // 无名杀本体包 → true；HTML 项目包 → false。
                            // 有了明确标识，启动时就不用再靠目录结构猜，
                            // 也能和老版本升级上来、没有标识的目录区分开。
                            if (importConfig.getName().equals("无名杀·本体包")) {
                                NonameCompatLauncher.setIsNonameRoot(extractPath, true);
                                // 有些本体包缺 game/importmap.js，补一个空的。
                                // 启动时 FunctionGameShell 也会补，这里提前做掉，
                                // 让「导入 → 直接启动」这条路也不缺文件。
                                if (!NonameCompatLauncher.ensureImportmap(extractPath)) {
                                    Log.w(TAG, "补 importmap.js 失败: " + extractPath);
                                }
                            } else {
                                NonameCompatLauncher.setIsNonameRoot(extractPath, false);
                            }

                            // 判断是否设置游戏目录
                            String gameRootPath = MMKV.defaultMMKV().getString(FileConstant.GAME_PATH_KEY, null);
                            if (gameRootPath == null) {
                                MMKV.defaultMMKV().putString(FileConstant.GAME_PATH_KEY, extractPath);
                                tip(com.widget.noname.function.functionlibrary.R.string.gamemain_toast_set_complete).iconSuccess().show();
                                Settings.askForRestart(LaunchActivity.this);
                                // askToGame();
                            }
                            // 新增目录
                            else if (!gameRootPath.equals(extractPath)) {
                                MessageDialog.build()
                                        .setTitle(R.string.common_tip)
                                        .setMessage(getString(R.string.gamemain_dialog_confirm_set_short, extractPath))
                                        .setCancelable(false)
                                        .setOkButton(android.R.string.ok, (baseDialog, view) -> {
                                            MMKV.defaultMMKV().putString(FileConstant.GAME_PATH_KEY, extractPath);
                                            tip(com.widget.noname.function.functionlibrary.R.string.gamemain_toast_set_complete).iconSuccess().show();
                                            Settings.askForRestart(LaunchActivity.this);
                                            return false;
                                        })
                                        .setCancelButton(android.R.string.cancel, (baseDialog, view) -> {
                                            viewModel.navigateTo(FunctionKey.VERSION, PagerHelper.SUB_FRAGMENT_VERSION);
                                            return false;
                                        })
                                        .show();
                            }
                            // 导入到原先目录
                            else {
                                askToGame();
                            }
                        }
                        else if (importConfig.getName().equals("无名杀·扩展包") || importConfig.getName().equals("无名杀·扩展包(ts)")) {
                            String currentGameDir = MMKV.defaultMMKV().getString(FileConstant.GAME_PATH_KEY, null);
                            String extName = extractPath == null ? null : new java.io.File(extractPath).getName();

                            // 路径形如 <本体>/extension/<名字>，往上两层就是本体目录
                            String targetGameDir = null;
                            if (extractPath != null) {
                                java.io.File extDir = new java.io.File(extractPath);
                                java.io.File extensionDir = extDir.getParentFile();
                                if (extensionDir != null && extensionDir.getParentFile() != null) {
                                    targetGameDir = extensionDir.getParentFile().getAbsolutePath();
                                }
                            }

                            // 方案一：立即让游戏把它设为启用（用户不用再手动打开）
                            // 仅当扩展被导入到「当前游戏主体」时才做，导入到别的本体时
                            // 不应该去动当前游戏的数据。
                            if (extName != null && samePath(targetGameDir, currentGameDir)) {
                                Log.i(TAG, "扩展导入到当前本体，立即启用: " + extName);
                                EventBus.getDefault().post(new EnableImportedExtensionEvent(extName));
                            } else {
                                Log.i(TAG, "扩展导入到其他本体，不自动启用: target=" + targetGameDir
                                        + " current=" + currentGameDir);
                            }

                            // 方案二（兜底）：记下这次导入，下次启动该本体时带上
                            // ?importExtensionName=<名字>。万一上面的即时启用因为
                            // WebView 还没就绪而失败，启动时游戏自己还会再登记一次。
                            PendingExtensionImport.record(currentGameDir, extName);

                            // 不跳转到扩展页：用户此时可能在做别的事，
                            // 强行切页会打断操作。只提示导入完成。
                            tip(R.string.import_status_extension_complete).iconSuccess().show();
                        }
                        else if (importConfig.getName().equals("主题包")) {
                            viewModel.navigateTo(FunctionKey.THEME, PagerHelper.SUB_FRAGMENT_THEME_SWITCH);
                        }
                        // 其他包
                        else {
                            askToGame();
                        }
                    }
                });
            }

            @Override
            public void onFailure(Exception e) {
                viewModel.postLogEvent(getString(R.string.import_status_failed_reason, e.getMessage()));
            }

            @Override
            public void onProgressUpdate(String currentFile, long completedBytes, long totalBytes) {
                if (currentFile != null && !currentFile.isEmpty()) {
                    // 原地更新「正在解压」这一行，不按文件 / 轮询追加日志
                    viewModel.postCurrentFileEvent(
                            getString(R.string.extract_progress_unpacking_file, currentFile));
                }
            }
        };
        decompressHelper = new DecompressHelper(this, callback);
    }

    @Override
    protected void ActivityOnCreate(Bundle extras) {
        Log.e(TAG, "LaunchActivityOnCreate");
        super.ActivityOnCreate(extras);
        nativeLib = new NativeLib();

        String GameRootPath = MMKV.defaultMMKV().getString(FileConstant.GAME_PATH_KEY, null);
        if (GameRootPath != null) {
            // 保持原有行为：LaunchActivity 每次创建都重新执行原生初始化（含签名/冲突检查）
            com.widget.noname.util.GameFileSystemLoader.initialize(this, GameRootPath);
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
                boolean needTip = getSharedPreferences(FileConstant.PREFS_NAME, MODE_PRIVATE)
                        .getBoolean("AndroidVersionPTip", false);

                if (needTip) {
                    this.getSharedPreferences(FileConstant.PREFS_NAME, MODE_PRIVATE)
                            .edit()
                            .putBoolean("AndroidVersionPTip", true)
                            .apply();
                    tip(R.string.migration_warning_android9_multiple_versions).iconWarning().show();
                }
            }
        }
        // Functions会加载webview
        initFunctions();

        // 后台任务（hosts 加载、清理下载缓存）在启动页已提前开始；
        // 这里兜底调用一次，覆盖「用户在设置里关闭了启动页」的情况。
        StartupTasks.preload(this);

        // hosts 数据可能仍在后台加载，回调会切回主线程再弹后续对话框
        waitHostsThenContinue();

        registerPredictiveBackCallback();
    }

    /**
     * 注册预测性返回回调。
     *
     * <p>AndroidManifest 里声明了 {@code android:enableOnBackInvokedCallback="true"}，
     * 从 Android 13 起（targetSdk ≥ 33）系统走的是
     * {@link android.window.OnBackInvokedDispatcher} 而不是
     * {@code onBackPressed()}。只覆写 {@code onBackPressed()} 的话，
     * 在新系统上按返回会被直接按「默认行为」处理 —— 表现为
     * 一按返回就退回桌面，连功能面板都关不掉。
     *
     * <p>这里把返回事件接回 {@link #onBackPressed()} 那套逻辑，
     * 保持各版本行为一致。
     */
    private void registerPredictiveBackCallback() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return;
        }
        try {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                    this::onBackPressed);
        } catch (Throwable e) {
            Log.w(TAG, "注册预测性返回回调失败", e);
        }
    }

    /**
     * 等待 hosts 数据就绪后，在主线程继续启动流程（隐私协议 -> 教程 -> 检查更新）。
     *
     * <p>hosts 的加载本身在后台线程，这里只是等它的结果，
     * 不会把网络请求和 DNS 解析搬到 UI 线程上。
     */
    private void waitHostsThenContinue() {
        new Thread(() -> {
            HostsLoader.await(3000);
            runOnUiThread(this::afterLoadHosts);
        }, "hosts-wait").start();
    }

    /**
     * 确保内置主题已按 APK 内的内容释放到 files/theme_package。
     *
     * <p>做法：先用 ThemeIntegrity 比对磁盘文件与编译期生成的清单，
     * 全部吻合就直接返回（毫秒级）；否则删除对应主题目录后重新释放。
     *
     * <p>重新释放可能涉及约 20MB 的读写，统一放到后台线程执行，
     * 避免阻塞启动。首次安装或用户改动过主题时才会走到这条路径。
     */
    private void ensureBuiltInThemes() {
        // 先做一次轻量校验，已完整则无需任何 IO
        if (ThemeIntegrity.isIntact(this)) {
            Log.d(TAG, "内置主题校验通过，跳过释放");
            return;
        }

        final Context appContext = getApplicationContext();
        new Thread(() -> {
            long t0 = System.currentTimeMillis();
            try {
                File themePackageDir = new File(appContext.getFilesDir(), ThemeIntegrity.THEME_PACKAGE_DIR);
                String[] themeFolders = {"原版主题", "小无主题", "教主主题", "默认主题"};
                for (String folderName : themeFolders) {
                    // 被用户定制过的主题不删：上面 isIntact 已按主题逐个跳过判定，
                    // 这里也必须一致，否则「校验说某个主题要重放」时会把它连同
                    // 用户的修改一起删掉。
                    if (ThemeIntegrity.isCustomized(appContext, folderName)) {
                        Log.d(TAG, "跳过被定制的内置主题: " + folderName);
                        continue;
                    }
                    File themeFolder = new File(themePackageDir, folderName);
                    if (themeFolder.exists()) {
                        FileUtil.deleteFolderRecursively(themeFolder);
                    }
                }
                // 只覆盖未定制的主题；已存在且被定制的目录不会被覆盖，
                // 因为 copyAssetFolder 遇到已存在目录是合并而不是替换。
                FileUtil.copyAssetFolder(appContext.getAssets(), "themes",
                        themePackageDir.getAbsolutePath());
                Log.d(TAG, "内置主题已重新释放，耗时 " + (System.currentTimeMillis() - t0) + "ms");

                // 首次安装时主题是本次才释放出来的。此前的 setBackgroundImage()
                // 因为文件还不存在，只能退到默认图；这里在释放完成后刷新一次，
                // 用户不必重启就能看到自己选的主题。
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    setBackgroundImage();
                });
            } catch (Exception e) {
                Log.e(TAG, "释放内置主题失败", e);
            }
        }, "theme-release").start();
    }

    private Tutorial buildTutorial() {
        LinearLayout linearLayout = findViewById(R.id.function_buttons);
        return Tutorial
                .builder(TutorialConstant.TUTORIAL_IN_LAUNCH_ACTIVITY,
                        com.widget.noname.function.functionlibrary.R.string.tutorial_page_main)
                .markdown(com.widget.noname.function.functionlibrary.R.string.tutorial_launch_01)
                .markdown(com.widget.noname.function.functionlibrary.R.string.tutorial_launch_02)
                .guide(linearLayout)
                .message(com.widget.noname.function.functionlibrary.R.string.tutorial_launch_04)
                .guide(versionText, 1)
                .message(com.widget.noname.function.functionlibrary.R.string.tutorial_launch_05)
                .build();
    }

    private DialogListBuilder createTutorial() {
        hideFunctionContainer();
        return TutorialDirector.build(this, buildTutorial(), this::checkAppUpdate);
    }

    private void afterLoadHosts() {
        SharedPreferences prefs = getSharedPreferences(FileConstant.PREFS_NAME, MODE_PRIVATE);
        SharedPreferences.Editor editor = prefs.edit();
        // 未阅读或同意过隐私协议
        if (!Settings.hasAgreedToPrivacyPolicy()) {
            // waitDialog.doDismiss();
            // 区分「首次」与「政策更新过」：文案不同，用户才知道为什么要再看一遍。
            // 判断依据是 MMKV 里存的上次同意版本（老用户没有版本号会走到这里）。
            int lastVersion = Settings.getLastAgreedPrivacyVersion();
            boolean isUpdate = lastVersion > 0;
            int currentVersion = Settings.getPrivacyPolicyVersion();

            String title;
            String content;
            if (isUpdate) {
                title = getString(R.string.permission_dialog_title_privacy_agreement);
                // 更新时在正文最前面明确写出「已更新」+ 改了什么。
                // 只在标题上写「已更新」不够 —— 正文看起来和上次一模一样，
                // 用户会觉得「又让我点一次」，不知道该关注哪里。
                content = getString(R.string.permission_content_privacy_update_notice,
                        currentVersion)
                        + "\n\n"
                        + Settings.getPrivacyPolicyContentForDialog();
            } else {
                title = getString(R.string.permission_dialog_title_privacy_agreement);
                content = Settings.getPrivacyPolicyContentForDialog();
            }

            MessageDialog dialog = Settings.getPrivacyPolicyDialog(title, content);
            dialog.onDismiss(dialog1 -> {
                BaseDialog.BUTTON_SELECT_RESULT result = dialog1.getButtonSelectResult();
                if (BUTTON_OK.equals(result)) {
                    editor.putInt("privacyPolicyVersion", currentVersion).apply();
                }
                afterAgreedToPrivacyPolicy();
            });
            dialog.show();
        }
        else {
            afterAgreedToPrivacyPolicy();
        }
    }

    private void afterAgreedToPrivacyPolicy() {
        // waitDialog.doDismiss();
        if (!TutorialDirector.isCompleted(this, TutorialConstant.TUTORIAL_IN_LAUNCH_ACTIVITY)) {
            DialogListBuilder builder = createTutorial();
            builder.show();
        } else {
            checkAppUpdate();
        }
    }

    private void afterCheckAppUpdate() {
        Log.e(TAG, "afterTutorial");
        startNode(this);
        Intent intent = getIntent();
        Log.e(TAG, "intent: " + intent);
        if (null != intent) {
            Log.e(TAG, "intent.getAction: " + intent.getAction());
            Log.e(TAG, "intent.getData: " + intent.getData());
            Log.e(TAG, "intent.getDataString: " + intent.getDataString());
            Log.e(TAG, "intent.getType: " + intent.getType());
            Log.e(TAG, "intent.getScheme: " + intent.getScheme());
            if (Intent.ACTION_VIEW.equals(intent.getAction())) {
                importFileFromIntent(intent);
            }
            // 处理从通知点击传递过来的下载文件路径
            else if (intent.hasExtra("download_path")) {
                // 用户点击了通知，手动关闭对应的通知
                clearDownloadNotification(this);
                // 清除extra
                intent.removeExtra("download_path");
                importFileFromIntent(intent);
            }
            else if (intent.hasExtra("download_error")) {
                // 用户点击了通知，手动关闭对应的通知
                clearDownloadNotification(this);
                // 清除extra
                intent.removeExtra("download_error");
                tip(intent.getStringExtra("download_error")).iconError().show();
            }
            // 桌面快捷方式：直接启动快捷方式对应的版本
            else if (intent.hasExtra(FileConstant.SHORTCUT_EXTRA_GAME_PATH)) {
                String shortcutPath = intent.getStringExtra(FileConstant.SHORTCUT_EXTRA_GAME_PATH);
                intent.removeExtra(FileConstant.SHORTCUT_EXTRA_GAME_PATH);
                launchShortcutVersion(shortcutPath);
            }
            else if (Settings.getAutoStart()) {
                functionManager.checkToSwitch(FunctionKey.GAME_SHELL);
            }
        }
        // 由启动视频页跳转到这，理论上有了intent.getAction是android.intent.action.MAIN
        else {
            if (Settings.getAutoStart()) {
                functionManager.checkToSwitch(FunctionKey.GAME_SHELL);
            }
        }

        // 教程与更新检查都走完后，再静默检查一次 WebView 是否有新版。
        // 只有确实存在可用新版时才提示，其余情况（已是最新 / 无匹配更新源 /
        // 网络失败）一律不打扰用户。
        checkWebViewUpdateSilently();
    }

    /**
     * 静默检查 WebView 更新：仅在「在线源中有更高版本且本机可安装」时提示。
     *
     * <p>放在后台线程执行，不阻塞启动流程；失败或无更新时不显示任何内容。
     */
    private void checkWebViewUpdateSilently() {
        final Context appCtx = getApplicationContext();
        new Thread(() -> {
            try {
                WebViewCatalog catalog = WebViewCatalog.load(appCtx);
                if (catalog == null) {
                    // 网络失败：静默
                    return;
                }
                final WebViewUpdateChecker.Result result = WebViewUpdateChecker.check(catalog);
                if (!result.hasUpdate()) {
                    // 已是最新 / 无匹配更新源 / 无可用安装包：都不提示
                    return;
                }
                runOnUiThread(() -> showWebViewUpdateTip(result));
            } catch (Throwable e) {
                Log.w(TAG, "WebView 更新检查失败", e);
            }
        }, "webview-update-check").start();
    }

    /** 提示有新版 WebView，用户确认后直接开始下载 */
    private void showWebViewUpdateTip(@NonNull WebViewUpdateChecker.Result result) {
        if (isFinishing() || isDestroyed() || result.latest == null) {
            return;
        }
        final WebViewPackageEntry target = result.latest;
        MessageDialog.build()
                .setTitle(R.string.webview_update_available_title)
                .setMessage(getString(R.string.webview_update_available_message, target.version))
                .setOkButton(R.string.webview_update_available_go, (dialog, view) -> {
                    WebViewUpgradeUtils.downloadWithProgress(this, target);
                    return false;
                })
                .setCancelButton(R.string.common_later)
                .show();
    }

    /**
     * 检查应用更新
     */
    private void checkAppUpdate() {
        Log.e(TAG, "checkAppUpdate");
        // waitDialog = WaitDialog.show(this, getString(R.string.notification_progress_checking_update));
        // 获取当前应用版本
        String currentVersion = getCurrentAppVersion();

        // 从 GitHub API 获取所有版本信息
        String updateCheckUrl = "https://api.github.com/repos/nonameShijian/noname-android-app/releases";
        // String updateCheckUrl = "https://api.github.com/repos/nonameShijian/noname-shijian-android/releases";

        // 使用现有的 OkHttp 客户端发起请求
        // 检测如果有vpn则不使用dns
        boolean isVpnConnected = VPNDetectionHelper.isVPNConnected(this);
        Log.e("checkAppUpdate", "isVpnConnected: " + isVpnConnected);
        OkHttpClient.Builder builder = new OkHttpClient.Builder();
        if (!isVpnConnected) {
            builder.dns(new HostsDns(true));
        }
        OkHttpClient client = builder
                .connectTimeout(60, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .build();
        Request request = new Request.Builder()
                .url(updateCheckUrl)
                .build();

        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                Log.e(TAG, "检查更新失败", e);
                // waitDialog.doDismiss();
                // TipDialog.show(getString(R.string.notification_status_check_update_failed_reason, e.getMessage()), WaitDialog.TYPE.ERROR, 500);
                runOnUiThread(() -> afterCheckAppUpdate());
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                Log.e(TAG, "检查更新成功");
                // waitDialog.doDismiss();
                if (response.isSuccessful()) {
                    String responseBody = response.body().string();
                    try {
                        // 解析响应 JSONArray
                        JSONArray releasesArray = JSON.parseArray(responseBody);

                        String targetVersion = null;
                        String targetReleaseNotes = null;
                        String targetDownloadUrl = null;
                        JSONArray targetAssets = null;

                        // 遍历所有 releases，找到应该提示的版本
                        for (int i = 0; i < releasesArray.size(); i++) {
                            JSONObject release = releasesArray.getJSONObject(i);
                            String version = release.getString("tag_name");
                            boolean isPreRelease = release.getBooleanValue("prerelease");

                            // 移除版本号前的 "v" 前缀
                            if (version.startsWith("v")) {
                                version = version.substring(1);
                            }

                            // 判断这个版本是否应该被考虑
                            if (!isPreRelease) {
                                // 正式版：总是考虑
                                Log.e(TAG, "发现正式版: " + version);
                            } else {
                                // 预发布版：只有用户开启内测才考虑
                                if (Settings.getPreUpdate()) {
                                    Log.e(TAG, "发现预发布版，用户已开启内测: " + version);
                                } else {
                                    Log.e(TAG, "跳过预发布版（用户未开启内测）: " + version);
                                    continue;
                                }
                            }

                            // 如果还没有找到目标版本，或者这个版本比当前版本新
                            if (targetVersion == null) {
                                targetVersion = version;
                                targetReleaseNotes = release.getString("body");
                                targetDownloadUrl = release.getString("html_url");
                                targetAssets = release.getJSONArray("assets");
                            } else if (isNewerVersion(version, currentVersion) && isNewerVersion(version, targetVersion)) {
                                // 如果这个版本比当前版本新，并且比已找到的目标版本更新
                                targetVersion = version;
                                targetReleaseNotes = release.getString("body");
                                targetDownloadUrl = release.getString("html_url");
                                targetAssets = release.getJSONArray("assets");
                            }
                        }

                        // 检查最终找到的目标版本
                        if (targetVersion != null && isNewerVersion(targetVersion, currentVersion)) {
                            // 有可用的新版本
                            String finalTargetVersion = targetVersion;
                            String finalTargetReleaseNotes = targetReleaseNotes;
                            String finalTargetDownloadUrl = targetDownloadUrl;
                            JSONArray finalTargetAssets = targetAssets;

                            runOnUiThread(() -> showUpdateDialog(
                                    finalTargetVersion,
                                    finalTargetReleaseNotes,
                                    finalTargetDownloadUrl,
                                    finalTargetAssets
                            ));
                        } else {
                            // 没有找到可用的新版本
                            Log.e(TAG, "没有找到可用的新版本");
                            runOnUiThread(() -> afterCheckAppUpdate());
                        }

                    } catch (Exception e) {
                        Log.e(TAG, "解析更新信息失败", e);
                        runOnUiThread(() -> afterCheckAppUpdate());
                    }
                }
                else {
                    if (!TextUtils.isEmpty(response.message())) {
                        tip(getString(R.string.notification_status_check_update_failed_reason, response.message())).iconError().show();
                    }
                    runOnUiThread(() -> afterCheckAppUpdate());
                }
            }
        });
    }

    /**
     * 获取当前应用版本
     */
    private String getCurrentAppVersion() {
        try {
            String packageName = getPackageName();
            return getPackageManager().getPackageInfo(packageName, 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            Log.e(TAG, "获取应用版本失败", e);
            return "0.0.0"; // 返回默认版本号
        }
    }

    /**
     * 判断指定版本号是否为内测版
     * @return true: 内测版, false: 正式版
     */
    private boolean isBetaVersion() {
        String versionName = getCurrentAppVersion();
        if (versionName == null || versionName.isEmpty()) {
            return false;
        }

        try {
            // 分割版本号，例如 "1.2.3" -> ["1", "2", "3"]
            String[] parts = versionName.split("\\.");

            // 检查是否有第三位
            if (parts.length >= 3) {
                // 获取第三位数字
                int thirdPart = Integer.parseInt(parts[2]);
                return thirdPart > 0;
            }
        } catch (NumberFormatException e) {
            Log.e(TAG, "解析版本号失败: " + versionName, e);
        }

        return false;
    }

    /**
     * 比较版本号
     * @param newVersion 新版本号
     * @param currentVersion 当前版本号
     * @return 如果新版本更新则返回 true
     */
    private boolean isNewerVersion(String newVersion, String currentVersion) {
        try {
            String[] newParts = newVersion.split("\\.");
            String[] currentParts = currentVersion.split("\\.");

            for (int i = 0; i < Math.max(newParts.length, currentParts.length); i++) {
                int newPart = i < newParts.length ? Integer.parseInt(newParts[i]) : 0;
                int currentPart = i < currentParts.length ? Integer.parseInt(currentParts[i]) : 0;

                if (newPart > currentPart) {
                    return true;
                } else if (newPart < currentPart) {
                    return false;
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "版本号比较出错", e);
            // 如果版本号格式异常，默认为被篡改，进行更新
            return true;
        }
        // 版本号相同，无需更新
        return false;
    }

    /**
     * 显示更新对话框
     */
    private void showUpdateDialog(String newVersion, String releaseNotes, String downloadUrl, JSONArray assets) {
        // 请求安装权限（Android 8.0+）
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            boolean hasInstallPermission = getPackageManager().canRequestPackageInstalls();
            if (!hasInstallPermission) {
                requestInstallPermission(newVersion, releaseNotes, downloadUrl, assets);
                return;
            }
        }

        // 查找 APK 文件
        JSONObject asset = findApkAssetUrl(assets);
        String apkDownloadUrl = asset.getString("browser_download_url");
        // Long size = asset.getLong("size");

        if (apkDownloadUrl != null) {
            MessageDialog dialog = MessageDialog.build()
                    .setTitle(getString(R.string.notification_status_new_version_found))
                    .setMessage(getString(R.string.notification_content_update_info, newVersion, releaseNotes))
                    .setCancelable(false)
                    .setOkButton(R.string.notification_action_update_now, (dialog2, v) -> {
                        dialog2.dismiss();
                        // 直接下载 APK 文件
                        downloadApkFile(newVersion, releaseNotes, apkDownloadUrl);
                        return false;
                    })
                    .setCancelButton(R.string.notification_action_open_browser, (dialog2, v) -> {
                        // 跳转到浏览器下载更新
                        Intent browserIntent = new Intent(Intent.ACTION_VIEW, Uri.parse(apkDownloadUrl));
                        try {
                            startActivity(browserIntent);
                        } catch (Exception e) {
                            tip(getString(R.string.notification_error_no_browser_available)).iconError().show();
                        }
                        return true;
                    });
            DialogXUtil.setupMarkdownForMessage(dialog);
            dialog.show();
        } else {
            // 如果没有找到 APK，仍然提供原始链接
            MessageDialog dialog = MessageDialog.build()
                    .setTitle(R.string.notification_status_new_version_found)
                    .setMessage(getString(R.string.notification_content_update_info, newVersion, releaseNotes) + "\n\n" + getString(R.string.notification_status_apk_not_found))
                    // .setCancelable(false)
                    .setOkButton(R.string.notification_action_open_page, (dialog2, v) -> {
                        // 打开浏览器下载更新
                        Intent browserIntent = new Intent(Intent.ACTION_VIEW, Uri.parse(downloadUrl));
                        startActivity(browserIntent);
                        return false;
                    });
            DialogXUtil.setupMarkdownForMessage(dialog);
            dialog.show();
        }
    }

    /**
     * 下载 APK 文件
     * @param downloadUrl APK 文件的下载链接
     */
    private void downloadApkFile(String newVersion, String releaseNotes, String downloadUrl) {
        MessageDialog dialog = MessageDialog.build()
                .setTitle(R.string.notification_progress_downloading)
                .setMessage(getString(R.string.notification_content_update_info, newVersion, releaseNotes))
                .setCancelable(false)
                .setOkButton(R.string.notification_status_downloading, (dialog2, v) -> true);
        DialogXUtil.setupMarkdownForMessage(dialog);
        dialog.show();
        File cacheDir = getCacheDir();
        // 保证存在
        if (!cacheDir.exists()) {
            cacheDir.mkdirs();
        }
        if (cacheDir.isFile()) {
            FileUtil.deleteFolderRecursively(cacheDir);
            cacheDir.mkdirs();
        }
        File downloadDir = new File(cacheDir, "download");
        if (!downloadDir.exists()) {
            downloadDir.mkdirs();
        }
        if (downloadDir.isFile()) {
            FileUtil.deleteFolderRecursively(downloadDir);
            downloadDir.mkdirs();
        }
        // 使用dialog显示下载进度内容
        GitHubUtil.downloadFile(downloadUrl, new File(downloadDir, "update.apk"), new GitHubUtil.DownloadFileListener() {
            @Override
            public void onProgress(long received, long total) {
                if (total > 0) {
                    int progress = (int) (received * 100 / total);
                    Log.e(TAG, "下载中: " + progress + "%(" + GitHubUtil.formatFileSize(received) + "/" + GitHubUtil.formatFileSize(total) + ")");
                    dialog.setOkButton(progress + "%");
                }
            }

            @Override
            public void onSuccess(File file) {
                dialog.setOkButton(R.string.notification_status_downloaded_click_install, (dialog2, v) -> {
                    installApk(file);
                    return true;
                });
                installApk(file);
            }

            @Override
            public void onFailure(Exception e) {
                tip("下载失败: " + e.getMessage()).iconError().show();
                dialog.setTitle(R.string.notification_status_download_failed)
                        .setMessage(getString(R.string.notification_error_restart_to_retry_update, e.getMessage()))
                        .setOkButton(R.string.notification_action_restart, (dialog2, v) -> {
                    Settings.restartApp(LaunchActivity.this);
                    return false;
                });
            }
        });
    }

    /**
     * 从 assets 中查找 APK 文件的下载链接
     * @param assets GitHub releases 的 assets 数组
     * @return APK 文件的下载链接，如果没有找到则返回 null
     */
    private JSONObject findApkAssetUrl(JSONArray assets) {
        if (assets == null) {
            return null;
        }

        for (int i = 0; i < assets.size(); i++) {
            com.alibaba.fastjson.JSONObject asset = assets.getJSONObject(i);
            String name = asset.getString("name");
            String contentType = asset.getString("content_type");

            // 检查文件名是否以 .apk 结尾（不区分大小写）
            if (name != null && (name.toLowerCase().endsWith(".apk") ||
                    "application/vnd.android.package-archive".equals(contentType))) {
                return asset;
            }
        }

        return null;
    }

    // 请求安装未知应用权限
    @RequiresApi(api = Build.VERSION_CODES.O)
    private void requestInstallPermission() {
        MessageDialog.build()
                .setTitle(R.string.notification_status_new_version_found)
                .setMessage(R.string.permission_require_install_packages)
                .setOkButton(R.string.common_action_go_to_settings, (dialog, v) -> {
                    Intent intent = new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES);
                    intent.setData(Uri.parse("package:" + getPackageName()));
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                    startActivity(intent);
                    finish();
                    return true;
                })
                .show(this);
    }

    @RequiresApi(api = Build.VERSION_CODES.O)
    private void requestInstallPermission(String newVersion, String releaseNotes, String downloadUrl, JSONArray assets) {
        MessageDialog.build()
                .setTitle(R.string.notification_status_new_version_found)
                .setMessage(R.string.permission_require_install_packages)
                .setOkButton(R.string.common_action_go_to_settings, (dialog, v) -> {
                    Intent intent = new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES);
                    intent.setData(Uri.parse("package:" + getPackageName()));
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                    startActivity(intent);
                    // finish();
                    // 修改，点击后继续
                    // 应该要获取点击结果后再改，或者说跳转要新开界面
                    dialog.setOkButton(R.string.common_status_setup_complete, (dialog2, v2) -> {
                        showUpdateDialog(newVersion, releaseNotes, downloadUrl, assets);
                        return false;
                    });
                    dialog.refreshUI();
                    return true;
                })
                .show(this);
    }

    @RequiresApi(api = Build.VERSION_CODES.O)
    private void requestInstallPermission(File apkFile) {
        MessageDialog.build()
                .setTitle(R.string.notification_status_new_version_found)
                .setMessage(R.string.permission_require_install_packages)
                .setOkButton(R.string.common_action_go_to_settings, (dialog, v) -> {
                    Intent intent = new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES);
                    intent.setData(Uri.parse("package:" + getPackageName()));
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                    startActivity(intent);
                    // finish();
                    // 修改，点击后继续
                    dialog.setOkButton(R.string.common_status_setup_complete, (dialog2, v2) -> {
                        installApk(apkFile);
                        return false;
                    });
                    dialog.refreshUI();
                    return true;
                })
                .show(this);
    }

    /**
     * 安装 APK 文件
     * @param apkFile APK 文件
     */
    private void installApk(File apkFile) {
        // 请求安装权限（Android 8.0+）
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            boolean hasInstallPermission = getPackageManager().canRequestPackageInstalls();
            if (!hasInstallPermission) {
                requestInstallPermission(apkFile);
                return;
            }
        }

        // 准备安装意图
        Intent installIntent = new Intent(Intent.ACTION_VIEW);

        // Android 7.0+ 使用 FileProvider
        Uri apkUri = androidx.core.content.FileProvider.getUriForFile(
                this,
                getPackageName() + ".fileprovider",
                apkFile);
        installIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        installIntent.setDataAndType(apkUri, "application/vnd.android.package-archive");
        installIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);

        try {
            startActivity(installIntent);
            // 过渡动画
            this.overridePendingTransition(
                    android.R.anim.fade_in,
                    android.R.anim.fade_out
            );
        } catch (Exception e) {
            Log.e(TAG, "启动系统安装器失败", e);
            tip(getString(R.string.notification_error_system_installer_failed_reason, e.getMessage())).iconError().show();
            afterCheckAppUpdate();
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        // 更新当前的intent
        setIntent(intent);
        if (null != intent) {
            if (Intent.ACTION_VIEW.equals(intent.getAction())) {
                importFileFromIntent(intent);
            }
            // 处理从通知点击传递过来的下载文件路径
            else if (intent.hasExtra("download_path")) {
                // 用户点击了通知，手动关闭对应的通知
                clearDownloadNotification(this);
                // 清除extra
                intent.removeExtra("download_path");
            }
            else if (intent.hasExtra("download_error")) {
                // 用户点击了通知，手动关闭对应的通知
                clearDownloadNotification(this);
                // 清除extra
                intent.removeExtra("download_error");
                // tip(intent.getStringExtra("download_error")).iconError().show();
            }
            else if (intent.hasExtra(FileConstant.SHORTCUT_EXTRA_GAME_PATH)) {
                String shortcutPath = intent.getStringExtra(FileConstant.SHORTCUT_EXTRA_GAME_PATH);
                intent.removeExtra(FileConstant.SHORTCUT_EXTRA_GAME_PATH);
                launchShortcutVersion(shortcutPath);
            }
        }
    }

    /**
     * 从桌面快捷方式直接启动指定版本：
     * 把该版本目录设为当前主体并直接进入游戏，不等待「开始」按钮 / 自动启动设置。
     */
    private void launchShortcutVersion(@Nullable String path) {
        if (path == null || path.isEmpty()) {
            return;
        }
        File dir = new File(path);
        File[] files = dir.isDirectory() ? dir.listFiles() : null;
        if (files == null || files.length == 0) {
            // 目录已失效：禁用该快捷方式并退出进程。
            // 先移除任务、延迟退出，避免系统把栈顶 Activity 重新拉起来。
            VersionShortcutUtil.disableForPath(this, path,
                    getString(R.string.shortcut_game_not_found));
            finishAndRemoveTask();
            new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
                android.os.Process.killProcess(android.os.Process.myPid());
                System.exit(0);
            }, 300);
            return;
        }

        // 与 FunctionGameShell 的启动检查保持一致：本体缺 importmap.js 时补一个空的
        if (new File(dir, "game/game.js").exists()) {
            NonameCompatLauncher.ensureImportmap(path);
        }

        MMKV.defaultMMKV().putString(FileConstant.GAME_PATH_KEY, path);

        try {
            EventBus.getDefault().post(new GameStartEvent("游戏开始"));
            Intent gameIntent = new Intent();
            gameIntent.setComponent(new ComponentName(getPackageName(), "com.widget.noname.MainActivity"));
            startActivity(gameIntent);
            overridePendingTransition(R.anim.zoom_in, R.anim.zoom_out);
        } catch (Exception e) {
            tip(e.getMessage()).iconError().show();
        }
    }

    /** 路径比较：忽略末尾斜杠与分隔符差异。 */
    private static boolean samePath(String a, String b) {
        if (a == null || b == null) {
            return false;
        }
        String x = a.replace('\\', '/');
        String y = b.replace('\\', '/');
        while (x.endsWith("/")) x = x.substring(0, x.length() - 1);
        while (y.endsWith("/")) y = y.substring(0, y.length() - 1);
        return x.equals(y);
    }

    private void importFileFromIntent(Intent intent) {
        new Handler().postDelayed(() -> {
            runOnUiThread(() -> {
                Uri data = intent.getData();
                if (intent.hasExtra("download_path")) {
                    data = Uri.fromFile(new File(intent.getStringExtra("download_path")));
                }
                viewModel.navigateTo(FunctionKey.IMPORT, PagerHelper.SUB_FRAGMENT_IMPORT_FILE);
                decompressHelper.handleUri(data);
            });
        }, 100);
    }

    private void importFileFromUri(Uri data) {
        new Handler().postDelayed(() -> {
            runOnUiThread(() -> {
                viewModel.navigateTo(FunctionKey.IMPORT, PagerHelper.SUB_FRAGMENT_IMPORT_FILE);
                decompressHelper.handleUri(data);
            });
        }, 100);
    }

    /**
     * 主界面功能按钮的配置表。
     *
     * <p>原先从 res/raw/function_config.json 读取，但这只是 6 项固定配置，
     * 却要走一遍 fastjson 解析（首次约 160ms，主要是类加载与反射开箱开销）。
     * 改为编译期常量后省掉这笔开销，同时名称使用字符串资源，支持多语言。
     */
    private static final FunctionBean[] FUNCTIONS = {
            new FunctionBean(R.string.function_name_start, "orange", FunctionKey.GAME_SHELL),
            new FunctionBean(R.string.function_name_import, "yellow", FunctionKey.IMPORT),
            new FunctionBean(R.string.function_name_version, "green", FunctionKey.VERSION),
            new FunctionBean(R.string.function_name_server, "red", FunctionKey.SERVER),
            new FunctionBean(R.string.function_name_theme, "purple", FunctionKey.THEME),
            new FunctionBean(R.string.function_name_settings, "blue", FunctionKey.SETTINGS),
    };

    private void initFunctions() {
        LinearLayout linearLayout = findViewById(R.id.function_buttons);
        List<FunctionBean> functions = new ArrayList<>(Arrays.asList(FUNCTIONS));

        int size = getResources().getDimensionPixelSize(R.dimen.n_button_size);
        functions.forEach(f -> {
            NButton button = new NButton(this);
            button.setButtonTextRes(f.getNameRes());
            button.setCaptionColor(f.getColor());
            // 稳定 key，供点击时查找对应模块
            button.setTag(f.getPath());
            button.setOnClickListener(functionButtonListener);
            linearLayout.addView(button, new LinearLayout.LayoutParams(size, size));
        });

        functionManager = new FunctionManager(this, functionContainer, functions);
        functionManager.onCreate();
    }

    @Override
    protected void onResume() {
        super.onResume();

        if (null != functionManager) {
            functionManager.onResume();
        }
    }

    /**
     * 日夜模式切换。
     *
     * <p>Manifest 里 {@code LaunchActivity} 声明了 {@code uiMode} 属于自行处理的
     * 配置变化（Cordova 需要，否则 WebView 会跟着重建），代价是系统切换日夜模式时
     * Activity <b>不会</b>自动重建。所以这里要手动走一遍「重建」，
     * 否则主题色板（在 onViewCreated 里读）永远停在切换前的样子。
     *
     * <p>做法与切主题一致：重建 Activity，让各页面按新的 uiMode 重新取色。
     * 重建前先把 DialogX 的静态全局字段刷新掉 —— 它不随 Activity 重建而复位。
     */
    @Override
    public void onConfigurationChanged(@androidx.annotation.NonNull android.content.res.Configuration newConfig) {
        android.content.res.Configuration old = getResources().getConfiguration();
        boolean dayNightChanged =
                (old.uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                        != (newConfig.uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK);

        super.onConfigurationChanged(newConfig);

        if (!dayNightChanged) {
            return;
        }

        MyApplication.onNightModeChanged();
        com.widget.noname.theme.ThemeResolver.reload(this);

        // 重建自身，让各页面重新读取色板。
        // 用 recreate() 而不是手动 startActivity：它能保留当前页面栈与 Intent。
        recreate();
    }

    @Override
    public void onBackPressed() {
        if ((null != functionManager) && functionManager.onBackPressed()) {
            hideFunctionContainer();
            return;
        }

        super.onBackPressed();
    }

    private AnimatorSet funcContainerHideAnim = null;
    private AnimatorSet funcContainerShowAnim = null;

    private void hideFunctionContainer() {
        if (null != funcContainerShowAnim && funcContainerShowAnim.isStarted()) {
            funcContainerShowAnim.cancel();
        }

        if (null == funcContainerHideAnim) {
            funcContainerHideAnim = new AnimatorSet();

            ValueAnimator alphaAnimator = AnimatorUtil.ofAlpha(1f, 0.2f, 300);
            alphaAnimator.addUpdateListener(animation -> {
                if (null != functionContainer) {
                    functionContainer.setAlpha((float) animation.getAnimatedValue());
                }
            });

            ValueAnimator scaleAnimator = AnimatorUtil.ofScale(1f, 0.0f);
            scaleAnimator.addUpdateListener(animation -> {
                if (null != functionContainer) {
                    functionContainer.setScaleX((float) animation.getAnimatedValue());
                    functionContainer.setScaleY((float) animation.getAnimatedValue());
                }
            });

            ValueAnimator alphaAnimator1 = AnimatorUtil.ofAlpha(0.1f, 1f);
            alphaAnimator1.addUpdateListener(animation -> {
                if (null != lunchViewContainer) {
                    lunchViewContainer.setAlpha((float) animation.getAnimatedValue());
                }
            });

            ValueAnimator scaleAnimator1 = AnimatorUtil.ofScale(0.8f, 1f);
            scaleAnimator1.addUpdateListener(animation -> {
                if (null != lunchViewContainer) {
                    lunchViewContainer.setScaleX((float) animation.getAnimatedValue());
                    lunchViewContainer.setScaleY((float) animation.getAnimatedValue());
                }
            });

            funcContainerHideAnim.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationStart(Animator animation) {
                    functionContainer.setVisibility(View.VISIBLE);
                    lunchViewContainer.setVisibility(View.VISIBLE);
                }

                @Override
                public void onAnimationEnd(Animator animation) {
                    functionContainer.setVisibility(View.GONE);
                }
            });

            funcContainerHideAnim.play(alphaAnimator)
                    .with(scaleAnimator)
                    .with(alphaAnimator1)
                    .with(scaleAnimator1);
            keepAnimator(funcContainerHideAnim);
        }

        funcContainerHideAnim.start();
    }

    private void showFunctionContainer() {
        if (null != funcContainerHideAnim && funcContainerHideAnim.isStarted()) {
            funcContainerHideAnim.cancel();
        }

        if (null == funcContainerShowAnim) {
            funcContainerShowAnim = new AnimatorSet();

            ValueAnimator alphaAnimator = AnimatorUtil.ofAlpha(0.2f, 1f);
            alphaAnimator.addUpdateListener(animation -> {
                if (null != functionContainer) {
                    functionContainer.setAlpha((float) animation.getAnimatedValue());
                }
            });

            ValueAnimator scaleAnimator = AnimatorUtil.ofScale(0.5f, 1f);
            scaleAnimator.addUpdateListener(animation -> {
                if (null != functionContainer) {
                    functionContainer.setScaleX((float) animation.getAnimatedValue());
                    functionContainer.setScaleY((float) animation.getAnimatedValue());
                }
            });

            ValueAnimator alphaAnimator1 = AnimatorUtil.ofAlpha(1f, 0.1f);
            alphaAnimator1.addUpdateListener(animation -> {
                if (null != lunchViewContainer) {
                    lunchViewContainer.setAlpha((float) animation.getAnimatedValue());
                }
            });

            ValueAnimator scaleAnimator1 = AnimatorUtil.ofScale(1f, 0.8f);
            scaleAnimator1.addUpdateListener(animation -> {
                if (null != lunchViewContainer) {
                    lunchViewContainer.setScaleX((float) animation.getAnimatedValue());
                    lunchViewContainer.setScaleY((float) animation.getAnimatedValue());
                }
            });

            funcContainerShowAnim.play(alphaAnimator)
                    .with(scaleAnimator)
                    .with(alphaAnimator1)
                    .with(scaleAnimator1);

            funcContainerShowAnim.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationStart(Animator animation) {
                    functionContainer.setVisibility(View.VISIBLE);
                    lunchViewContainer.setVisibility(View.VISIBLE);
                    lunchViewContainer.setEnabled(false);
                }

                @Override
                public void onAnimationEnd(Animator animation) {
                    functionContainer.setVisibility(View.VISIBLE);
                }
            });
            keepAnimator(funcContainerShowAnim);
        }

        funcContainerShowAnim.start();
    }

    private final CopyOnWriteArrayList<Animator> animatorsHolder = new CopyOnWriteArrayList<>();

    private void keepAnimator(Animator animator) {
        animatorsHolder.add(animator);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        hideSystemUI();
    }

    @Override
    public void onStart() {
        super.onStart();
        EventBus.getDefault().register(this);
    }

    @Override
    public void onStop() {
        super.onStop();
        EventBus.getDefault().unregister(this);
    }

    private void hideSystemUI() {
        final int uiOptions = View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY;

        getWindow().getDecorView().setSystemUiVisibility(uiOptions);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
    }

    @Override
    protected void onDestroy() {
        synchronized (com.widget.noname.File.filesToDeleteOnExit) {
            for (String filePath : com.widget.noname.File.filesToDeleteOnExit) {
                Log.e("File", "delete file: " + filePath);
                try {
                    new File(filePath).delete();
                } catch (Exception e) {
                    // 忽略删除失败的情况
                    e.printStackTrace();
                    Log.e("File", "Failed to delete file: " + filePath);
                }
            }
            com.widget.noname.File.filesToDeleteOnExit.clear();
        }
        // deleteDownloadCache();
        ShizukuUtil.destroyShizuku();
        animatorsHolder.forEach(Animator::cancel);
        animatorsHolder.clear();
        super.onDestroy();
    }

    @Override
    public void onClick(View v) {

    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        Log.e(TAG, "requestCode: " + requestCode);
        Log.e(TAG, "resultCode: " + resultCode);
        Log.e(TAG, "data: " + data);
        // 所有结果都通过 EventBus 发出去
        EventBus.getDefault().post(
                new ActivityResultEvent(requestCode, resultCode, data)
        );
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onUriReceivedEvent(UriReceivedEvent event) {
        Log.e(TAG, "接收到uri");
        importFileFromUri(event.uri);
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onSettingsChangeEvent(SettingsChangeEvent event) {
        switch (event.getKey()) {
            case Settings.KEY_APP_ICON: {
                // 按需启动 CustomService
                startCustomServiceIfNeeded(Settings.getAppIcon());
                break;
            }
            case Settings.KEY_CUSTOM_THEME:
            case Settings.KEY_CUSTOM_BACKGROUND_PATH: {
                setBackgroundImage();
                break;
            }
        }
    }

    /**
     * 按需启动 CustomService
     */
    private void startCustomServiceIfNeeded(String iconValue) {
        Intent serviceIntent = new Intent(this, CustomService.class);
        serviceIntent.setPackage(getPackageName());
        serviceIntent.putExtra(CustomService.EXTRA_SETTINGS_KEY, Settings.KEY_APP_ICON);
        serviceIntent.putExtra(CustomService.EXTRA_SETTINGS_VALUE, iconValue);

        // 无论服务是否运行，都先停止再启动（确保验证逻辑重新执行）
        try {
            stopService(serviceIntent);
            Log.d(TAG, "已停止 CustomService");

            // 延迟一下再启动，确保服务完全停止
            new Handler().postDelayed(() -> {
                try {
                    startService(serviceIntent);
                    Log.d(TAG, "已启动 CustomService");
                } catch (Exception e) {
                    Log.e(TAG, "启动 CustomService 失败", e);
                }
            }, 100);
        } catch (Exception e) {
            Log.e(TAG, "操作 CustomService 失败", e);
        }
    }

    private void setBackgroundImage() {
        String themeName = Settings.getCustomTheme();
        Settings.ThemeSettings themeSetting = new Settings.ThemeSettings(themeName);
        File themeDir = themeSetting.getThemeDir();
        // 主题文件不存在
        if (!themeDir.exists()) {
            Settings.setCustomTheme(getString(com.widget.noname.function.functionlibrary.R.string.theme_name_default));
        }
        String backgroundImagePath = themeSetting.getCustomBackgroundPath();
        File backgroundImageFile = new File(backgroundImagePath);

        if (!backgroundImageFile.exists() || backgroundImageFile.isDirectory()) {
            // 默认值
            backgroundImageFile = new File(themeSetting.getThemeBackgroundDir(), "background.png");
            if (!backgroundImageFile.exists()) {
                backgroundImage.setImageResource(R.drawable.launch_layout_bg);
                return;
            }
            else {
                themeSetting.setCustomBackgroundPath("0.jpg");
            }
        }

        // 兜底
        Glide.with(this)
                .load(backgroundImageFile)
                .diskCacheStrategy(DiskCacheStrategy.NONE)
                .fallback(R.drawable.launch_layout_bg)
                .into(backgroundImage);
    }


    private boolean checkGamePath() {
        String path = MMKV.defaultMMKV().getString(FileConstant.GAME_PATH_KEY, null);

        if (path == null) {
            tip(com.widget.noname.function.functionlibrary.R.string.gamemain_error_not_set).iconError().show();
            return false;
        }

        File file = new File(path);

        if (!file.exists() || !file.isDirectory()) {
            tip(com.widget.noname.function.functionlibrary.R.string.gamemain_error_not_set_or_invalid).iconError().show();
            return false;
        }
        return true;
    }

    private void askToGame() {
        if (checkGamePath()) {
            MessageDialog.build()
                    .setTitle(R.string.common_tip)
                    .setMessage(R.string.common_dialog_prompt_enter_game)
                    .setCancelable(false)
                    .setOkButton(android.R.string.ok, (baseDialog, view) -> {
                        functionManager.checkToSwitch(FunctionKey.GAME_SHELL);
                        return false;
                    })
                    .setCancelButton(android.R.string.cancel, (baseDialog, view) -> {
                        viewModel.navigateTo(FunctionKey.VERSION, PagerHelper.SUB_FRAGMENT_VERSION);
                        return false;
                    })
                    .show();
        }
    }

    public void startNode(final Activity activity) {
        Log.e(TAG, "startNode");
        Log.e(TAG, "_startedNodeAlready: " + _startedNodeAlready);
        if (!_startedNodeAlready) {
            _startedNodeAlready = true;

            String dirName = "node";
            String nodeDir = activity.getApplicationContext().getFilesDir().getAbsolutePath() + "/" + dirName;
            // 暂时禁用：这段在 UI 线程同步复制 assets/node，APK 更新后首次启动会明显卡顿。
            // 当前这套 node 启动方式已不使用（后续可能改为用 termux 运行 vite 项目），
            // 因此先停用但保留代码，需要时把下面的开关打开即可。
            final boolean ENABLE_ASSET_COPY = false;
            if (ENABLE_ASSET_COPY && NodeUtil.wasAPKUpdated(activity.getApplicationContext())) {
                File nodeDirReference = new File(nodeDir);
                if (nodeDirReference.exists()) {
                    FileUtil.deleteFolderRecursively(new File(nodeDir));
                }
                FileUtil.copyAssetFolder(activity.getApplicationContext().getAssets(), dirName, nodeDir);
                NodeUtil.saveLastUpdateTime(activity.getApplicationContext());
            }

            // nodejs-mobile
//            (new Thread(new Runnable() {
//                public void run() {
//                    int result = nativeLib.startNodeWithArguments(new String[]{"node", nodeDir + "/main.js", "--inspect"});
//                    Log.e(TAG, "startNodeWithArguments result: " + result);
//                    _startedNodeAlready = false;
//                }
//            })).start();

            // termux
            // todo 添加termux通信
            // 文件复制过去执行的话，webview的读取的目录也应该改过去（vite项目）
            // termux app应该确认下载nodejs，然后再运行
            // 当然，也可以运行别的，比如git，用于给目录回滚等功能
            // 其他的再说吧
            
        }
    }

                public static void clearDownloadNotification(Context context) {
        // 清除所有下载通知（进度聚合通知 + 各个下载任务的通知）
        DownloadService.clearAllNotifications(context);
    }
}

