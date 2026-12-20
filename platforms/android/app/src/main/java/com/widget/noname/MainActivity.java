/*
       Licensed to the Apache Software Foundation (ASF) under one
       or more contributor license agreements.  See the NOTICE file
       distributed with this work for additional information
       regarding copyright ownership.  The ASF licenses this file
       to you under the Apache License, Version 2.0 (the
       "License"); you may not use this file except in compliance
       with the License.  You may obtain a copy of the License at

         http://www.apache.org/licenses/LICENSE-2.0

       Unless required by applicable law or agreed to in writing,
       software distributed under the License is distributed on an
       "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
       KIND, either express or implied.  See the License for the
       specific language governing permissions and limitations
       under the License.
 */

package com.widget.noname;

import static com.kongzue.dialogx.dialogs.PopTip.tip;

import android.content.ComponentName;
import android.content.Intent;
import android.os.Bundle;
import android.os.Build;
import android.util.Log;
import android.view.View;
import android.webkit.WebSettings;
import android.webkit.WebView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatDelegate;
import com.tencent.mmkv.MMKV;
import com.widget.noname.common.util.FileConstant;
import com.widget.noname.common.util.NonameCompatLauncher;
import com.widget.noname.common.util.PendingExtensionImport;

import com.widget.noname.function.functionlibrary.bridge.NonameJavaScriptInterface;
import com.widget.noname.engine.CustomWebView;
import com.widget.noname.engine.CustomWebViewEngine;
import com.widget.noname.function.functionlibrary.bridge.JsBridgeInterface;
import com.widget.noname.eventbus.GameExitEvent;
import com.widget.noname.eventbus.SettingsChangeEvent;
import com.widget.noname.nativelib.NativeLib;

import org.apache.cordova.CordovaActivity;
import org.apache.cordova.CordovaWebViewEngine;
import org.greenrobot.eventbus.EventBus;
import org.greenrobot.eventbus.Subscribe;
import org.greenrobot.eventbus.ThreadMode;

import java.io.File;
import java.net.URI;
import java.net.URISyntaxException;

public class MainActivity extends CordovaActivity {
    private CustomWebView webview;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // 把旧版本创建、仍带 CLEAR_TASK 的固定快捷方式升级为「恢复/切换」语义
        try {
            com.widget.noname.function.functionversion.util.VersionShortcut
                    .upgradePinnedShortcuts(this);
        } catch (Throwable ignored) {
        }

        // 桌面快捷方式直接启动：在创建 WebView 之前切到快捷方式对应的版本目录，
        // 并初始化 WebViewFileSystemLoader（正常流程由 LaunchActivity 完成）。
        // 若快捷方式对应的目录已失效，则禁用快捷方式并退出（不再继续启动游戏）。
        if (applyShortcutGamePath()) {
            return;
        }
        // 必须在创建 WebView 之前设好本进程的数据目录后缀（每个版本一个独立目录）。
        // 若当前进程已经锁定为别的版本（例如从桌面快捷方式切到另一个版本时旧进程还活着），
        // 只能退出进程，让系统在新进程里按新版本重新启动 MainActivity。
        if (!ensureWebViewDataDir()) {
            Log.i(TAG, "WebView 数据目录需要切换，重启进程");
            android.os.Process.killProcess(android.os.Process.myPid());
            System.exit(0);
            return;
        }
        // 快捷方式/热切换进入 MainActivity 时不会经过 LaunchActivity，
        // 这里必须补一次 WebViewFileSystemLoader 初始化，否则 WebView 读不到游戏文件会黑屏。
        com.widget.noname.util.GameFileSystemLoader.ensureInitialized(this,
                MMKV.defaultMMKV().getString(FileConstant.GAME_PATH_KEY, null));

        // 如果是重建，那会失去很多初始化的内容
        // 所以跳转到主界面
        if (savedInstanceState != null) {
            Log.e(TAG, "重建Activity");
            try {
                Intent intent = new Intent();
                intent.setComponent(new ComponentName(getPackageName(), "com.widget.noname.LaunchActivity"));
                startActivity(intent);
                finish();
                this.overridePendingTransition(
                        com.widget.noname.function.functionlibrary.R.anim.zoom_in,
                        com.widget.noname.function.functionlibrary.R.anim.zoom_out
                );
            } catch (Exception e) {
                tip(e.getMessage()).iconError().show();
            }
        }

        if (!EventBus.getDefault().isRegistered(this)) {
            EventBus.getDefault().register(this);
        }

        // enable Cordova apps to be started in the background
        Bundle extras = getIntent().getExtras();
        if (extras != null && extras.getBoolean("cdvStartInBackground", false)) {
            moveTaskToBack(true);
        }

        // 提前替换hostname
        String hostname = Settings.getHostName();
        preferences.set("hostname", hostname);

        // 兼容模式开关已从设置页移除，清掉老版本可能留下的值。
        // 这个调用本身是幂等的，重复进游戏也不会重复写 MMKV。
        Settings.purgeLegacyCompatibilityFlag();

        // 待注入扩展记录已改为「按本体分别记录」，清掉早期的全局键
        PendingExtensionImport.purgeLegacyKeys();

        if (appView == null) {
            init();
        }
        View view = appView.getView();
        webview = (CustomWebView) view;
        WebSettings settings = webview.getSettings();
        Log.e(TAG, settings.getUserAgentString());
        initWebviewSettings(webview, settings);

        // Set by <content src="index.js" /> in config.xml
        // loadUrl(launchUrl);

        // 旧版无名杀本体的兼容启动判断（详见 NonameCompatLauncher）。
        // 放在所有加载分支之前，确保「导入过本体包但 noname_inited 还是空」的
        // 情况一律走兼容页，包括带 importExtensionName 的那种加载方式。
        String compatGameDir = MMKV.defaultMMKV().getString(FileConstant.GAME_PATH_KEY, null);
        if (NonameCompatLauncher.needsCompatPage(compatGameDir)) {
            Log.i(TAG, "该游戏的 noname_inited 为空，改走兼容模式启动页");
            startCompatPage();
            return;
        }

        try {
            // 待注入的扩展名（每个本体各记一条）。
            // take() 内部会校验 extension/<名字>/ 目录是否还在，
            // 不在了就丢弃记录并返回 null —— 避免把已删除的扩展名塞给游戏。
            String pendingExtName = PendingExtensionImport.take(compatGameDir);

            // 其次兼容外部通过 Intent 传进来的（旧入口）
            String intentExtName = extras != null ? extras.getString("importExtensionName") : null;

            String extName = pendingExtName != null ? pendingExtName : intentExtName;

            if (extName != null && !extName.isEmpty()) {
                URI uri = URI.create(buildCustomUrl());
                String newQuery = uri.getQuery();
                // 不要把 extName 预先 URLEncoder.encode：
                // 下面的 URI 多参构造器本身会对 query 做转义，
                // 再预先编码一次会变成双重编码（%E7 → %25E7），
                // 游戏拿到的就不是扩展名原文了。
                String appendQuery = "importExtensionName=" + extName;
                if (newQuery == null) {
                    newQuery = appendQuery;
                } else {
                    newQuery += "&" + appendQuery;
                }
                URI newUri = new URI(uri.getScheme(), uri.getAuthority(), uri.getPath(), newQuery, uri.getFragment());
                Log.i(TAG, "注入待启用的扩展：" + extName + " -> " + newUri);
                loadUrl(newUri.toString());
            }
            else {
                loadCustomUrl();
            }
        } catch (Exception e) {
            e.printStackTrace();
            loadCustomUrl();
        }

        // 进入 WebView 时的「完全免费」提示显示 3 秒
        tip(com.widget.noname.function.functionlibrary.R.string.app_free_warning)
                .iconWarning()
                .autoDismiss(3000)
                .show();

        // 日间/夜间 跟随系统
        Settings.applyNightMode();

        registerPredictiveBackCallback();
    }

    /**
     * 确保本进程的 WebView 数据目录后缀对应当前游戏主体（目录名）。
     *
     * @return true 表示已经就绪；false 表示本进程已锁定到别的后缀，需要重启进程
     */
    private boolean ensureWebViewDataDir() {
        String gameDir = MMKV.defaultMMKV().getString(FileConstant.GAME_PATH_KEY, null);
        String suffix = (gameDir == null || gameDir.isEmpty())
                ? null : new File(gameDir).getName();
        return com.widget.noname.util.WebViewDataDir.ensureApplied(suffix);
    }

    /**
     * 处理桌面快捷方式带来的版本路径。
     *
     * <p>快捷方式直接指向本 Activity（不再经过 LaunchActivity），因此这里要自己
     * 完成那两件启动准备：把版本目录写入 GAME_PATH_KEY，并初始化原生加载器
     * （它决定 WebView 从哪个游戏目录读文件）。
     */
    /** @return true 表示快捷方式已失效、正在退出，调用方应直接 return */
    private boolean applyShortcutGamePath() {
        Intent intent = getIntent();
        if (intent == null) {
            return false;
        }
        String path = intent.getStringExtra(FileConstant.SHORTCUT_EXTRA_GAME_PATH);
        if (path == null || path.isEmpty()) {
            return false;
        }
        // 消费掉 extra，避免 Activity 重建时重复处理
        intent.removeExtra(FileConstant.SHORTCUT_EXTRA_GAME_PATH);

        File dir = new File(path);
        File[] files = dir.isDirectory() ? dir.listFiles() : null;
        if (files == null || files.length == 0) {
            // 目录已失效：禁用该快捷方式并退出进程（不要让用户进到错误的版本 / 空白页）。
            // 先移除任务再退出，否则系统会把栈顶的 MainActivity 重新拉起，形成重启循环。
            Log.w(TAG, "快捷方式对应的版本目录不存在，禁用快捷方式并退出: " + path);
            com.widget.noname.util.VersionShortcutUtil.disableForPath(this, path,
                    getString(com.widget.noname.function.functionlibrary.R.string
                            .shortcut_game_not_found));
            finishAndRemoveTask();
            new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
                android.os.Process.killProcess(android.os.Process.myPid());
                System.exit(0);
            }, 300);
            return true;
        }

        if (new File(dir, "game/game.js").exists()) {
            NonameCompatLauncher.ensureImportmap(path);
        }
        MMKV.defaultMMKV().putString(FileConstant.GAME_PATH_KEY, path);

        com.widget.noname.util.GameFileSystemLoader.ensureInitialized(this, path);
        return false;
    }

    /**
     * 注册预测性返回回调。
     *
     * <p>Manifest 里声明了 {@code android:enableOnBackInvokedCallback="true"}，
     * Android 13 起系统走 {@code OnBackInvokedDispatcher} 而不是
     * {@code onBackPressed()}。只覆写后者的话，新系统上按返回会被直接当成
     * 默认行为（退出），WebView 的历史后退就用不了了。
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

    @Override
    protected CordovaWebViewEngine makeWebViewEngine() {
        // 返回自定义引擎，与下面 onCreate 里把 appView.getView() 转成 CustomWebView 的写法对应。
        //
        // 这里原先直接 return super.makeWebViewEngine()（附一条 "todo: 支持其他webview"），
        // 而 super 用的是 cordova 自带的 SystemWebViewEngine，它的 getView() 返回
        // org.apache.cordova.engine.SystemWebView。于是 onCreate 里那句
        //     webview = (CustomWebView) appView.getView();
        // 必然抛 ClassCastException，MainActivity 一启动就进 CrashActivity。
        //
        // 之前没暴露是因为游戏入口走的是 LaunchActivity；直接从桌面/调试启动
        // MainActivity 就会崩。
        return new CustomWebViewEngine(this, preferences);
    }

    private void initWebviewSettings(WebView webview, WebSettings settings) {
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        settings.setTextZoom(Settings.getFontSize());
        JsBridgeInterface jsBridgeInterface = new JsBridgeInterface(this, null);
        webview.addJavascriptInterface(jsBridgeInterface, jsBridgeInterface.getCallTag());
        if (!Settings.getDisableLoadAssets()) {
            webview.addJavascriptInterface(new NonameJavaScriptInterface(this, webview, preferences), "NonameAndroidBridge");
        }
        WebView.setWebContentsDebuggingEnabled(true);
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        EventBus.getDefault().post(new GameExitEvent("退出游戏"));
        if (EventBus.getDefault().isRegistered(this)) {
            EventBus.getDefault().unregister(this);
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        Bundle extras = intent.getExtras();
        if (extras != null) {
            String extName = extras.getString("importExtensionName");
            boolean importPackage = extras.getBoolean("importPackage", false);
            if (webview != null) {
                if (extName != null) {
                    webview.evaluateJavascript("(() => {" +
                            "const event = new CustomEvent('importExtension', { " +
                            "detail: { extensionName: '" + extName + "'}" +
                            "});" +
                            "window.dispatchEvent(event);" +
                            "})();", null);
                }
                if (importPackage) {
                    webview.evaluateJavascript("(() => {" +
                            "const event = new CustomEvent('importPackage', { " +
                            "detail: { importPackage: true }" +
                            "});" +
                            "window.dispatchEvent(event);" +
                            "})();", null);
                }
            }
        }
        if (intent.hasExtra(FileConstant.SHORTCUT_EXTRA_GAME_PATH)) {
            handleShortcutInRunningProcess(intent);
        }
    }

    /**
     * 已有游戏在运行时又收到一个桌面快捷方式的启动请求。
     *
     * <p>同一版本：直接留在当前游戏；不同版本：本进程的 WebView 数据目录后缀已经
     * 锁定在旧版本，必须换新进程重新进入，否则两个版本会共用同一份 localStorage/IndexedDB。
     */
    private void handleShortcutInRunningProcess(@NonNull Intent intent) {
        String path = intent.getStringExtra(FileConstant.SHORTCUT_EXTRA_GAME_PATH);
        intent.removeExtra(FileConstant.SHORTCUT_EXTRA_GAME_PATH);
        if (path == null || path.isEmpty()) {
            return;
        }
        File dir = new File(path);
        File[] files = dir.isDirectory() ? dir.listFiles() : null;
        if (files == null || files.length == 0) {
            Log.w(TAG, "快捷方式对应的版本目录不存在，禁用快捷方式并退出: " + path);
            com.widget.noname.util.VersionShortcutUtil.disableForPath(this, path,
                    getString(com.widget.noname.function.functionlibrary.R.string
                            .shortcut_game_not_found));
            finishAndRemoveTask();
            new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
                android.os.Process.killProcess(android.os.Process.myPid());
                System.exit(0);
            }, 300);
            return;
        }

        String currentPath = MMKV.defaultMMKV().getString(FileConstant.GAME_PATH_KEY, null);
        if (path.equals(currentPath)) {
            // 已经在这个版本里了，直接把当前游戏留在前台
            return;
        }

        if (new File(dir, "game/game.js").exists()) {
            NonameCompatLauncher.ensureImportmap(path);
        }
        MMKV.defaultMMKV().putString(FileConstant.GAME_PATH_KEY, path);

        // 先启动一个不带快捷方式 extra 的新 MainActivity（它会读取刚写入的当前主体），
        // 再结束旧进程，让新进程以该版本对应的 WebView 数据目录重新启动。
        Intent relaunch = new Intent(this, MainActivity.class);
        relaunch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(relaunch);
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
            android.os.Process.killProcess(android.os.Process.myPid());
            System.exit(0);
        }, 300);
    }

    @Override
    public void onBackPressed() {
        View rootview = getWindow().getDecorView();
        View focusView = rootview.findFocus();
        Log.e(TAG, String.valueOf(focusView));
        if (webview != null && focusView == webview && webview.canGoBack()) {
            webview.goBack();
            Log.e(TAG, "SystemWebView -> " + webview.getUrl());
        }
        else {
            super.onBackPressed();
        }
    }

    // 构建自定义URL

    private String buildCustomUrl() {
        String protocol = Settings.getProtocol();
        String hostname = Settings.getHostName();
        return protocol + "://" + hostname;
    }

    /**
     * 走兼容模式启动旧版无名杀。
     *
     * <p><b>为什么不能直接 loadUrl("file:///android_asset/compatibility/index.html")：</b>
     * 那个页面靠 {@code window.jsBridge.getAssetPath()} 取游戏根目录，
     * 而 jsBridge 是 addJavascriptInterface 注入的对象。file:// 页面调不到它，
     * 脚本一开始就抛异常，页面白屏、noname_inited 也写不进去。
     *
     * <p><b>正确做法：</b>
     * 仍然用 {@code https://localhost} 访问，让 WebViewFileSystemLoader 去分发。
     * 它内部本来就有这段逻辑（plugins/cordova-plugin-webview-filesystem-loader）：
     * <pre>
     *   if (assets/www/&lt;path&gt; 存在)            → 读 assets/www/
     *   else if (Settings.getCompatibilityMode()
     *            且 assets/compatibility/&lt;path&gt; 存在) → 读 assets/compatibility/
     *   else                                   → 读游戏目录
     * </pre>
     * 根路径 {@code /} 会落到 {@code index.html}：项目没有 assets/www/index.html，
     * 所以打开兼容模式开关后，该请求会被分发到
     * {@code assets/compatibility/index.html}。
     *
     * 兼容页写入 noname_inited 之后会自己去加载 {@code <游戏根目录>/game/*.js}，
     * 后续不再需要兼容开关，因此下次启动时本方法不会被再次走到
     * （needsCompatPage 会因 localStorage 里已有值而返回 false）。
     */
    private void startCompatPage() {
        if (appView == null) {
            return;
        }
        WebSettings settings = ((WebView) appView.getView()).getSettings();

        // 不需要在这里改 Settings.setCompatibilityMode(true)：
        // WebViewFileSystemLoader 会自己检查 NonameCompatLauncher 的标记，
        // 被标记的游戏自动走 assets/compatibility。
        // 那个开关是用户设置里的持久项，程序不该替用户改动。

        // https 下不需要放行 file 访问
        settings.setAllowFileAccess(false);
        settings.setAllowFileAccessFromFileURLs(false);

        loadUrl(buildCustomUrl());

        // 兼容页要先写 localStorage 再拉游戏，中间有一小段空白，
        // 给个提示让用户知道是在正常启动而不是卡住了。
        tip(com.widget.noname.function.functionlibrary.R.string.compat_mode_launching)
                .iconWarning().show();

        Settings.applyNightMode();
    }

    // 加载自定义URL
    private void loadCustomUrl() {
        if (appView == null) {
            return;
        }
        View view = appView.getView();
        WebView webview = (WebView) view;
        WebSettings settings = webview.getSettings();
        String url = buildCustomUrl();

        if (url.startsWith("http")) {
            settings.setAllowFileAccess(false);
            settings.setAllowFileAccessFromFileURLs(false);
            loadUrl(url);
        } else {
            settings.setAllowFileAccess(true);
            settings.setAllowFileAccessFromFileURLs(true);
            loadUrl("file:///android_asset/www/index.html");
        }
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onSettingsChangeEvent(SettingsChangeEvent event) {
        if (appView == null) {
            return;
        }
        View view = appView.getView();
        WebView webview = (WebView) view;
        WebSettings settings = webview.getSettings();
        switch (event.getKey()) {
            case Settings.KEY_FONT_SIZE: {
                settings.setTextZoom(Settings.getFontSize());
                break;
            }
        }
    }
}

