package com.widget.noname.upgrade;

import static com.widget.noname.upgrade.WebViewSelectionActivity.SELECTED_WEBVIEW_PACKAGE;
import static com.widget.noname.upgrade.WebViewSelectionActivity.WEBVIEW_PACKAGES;
import static com.widget.noname.upgrade.WebViewSelectionActivity.hasWebViewLibrary;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.util.Log;
import android.view.KeyEvent;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.kongzue.dialogx.dialogs.MessageDialog;
import com.kongzue.dialogx.dialogs.WaitDialog;
import com.norman.webviewup.lib.UpgradeCallback;
import com.norman.webviewup.lib.WebViewUpgrade;
import com.norman.webviewup.lib.source.UpgradeAssetSource;
import com.widget.noname.common.util.FileConstant;
import com.widget.noname.upgrade.catalog.WebViewPackageEntry;
import com.norman.webviewup.lib.source.UpgradeFileSource;
import com.norman.webviewup.lib.source.UpgradePackageSource;
import com.norman.webviewup.lib.source.UpgradeSource;
import com.widget.noname.Settings;
import com.widget.noname.function.functionlibrary.R;
import okhttp3.Request;
import okhttp3.OkHttpClient;
import com.widget.noname.okhttp.HostsDns;
import okhttp3.Response;
import com.widget.noname.interfaces.WebViewUpgradeInterface;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.io.File;
import java.util.List;
import java.util.ArrayList;
import java.io.InputStream;
import java.util.concurrent.TimeUnit;

public class WebViewUpgradeUtils implements WebViewUpgradeInterface {

    private static final String TAG = "WebViewUpgradeUtils";

    private WaitDialog WebViewUpgradeProgressDialog;

    public static boolean WebviewUpgraded = false;

    public static boolean UseAssetWebView = false;

    public static boolean UseNetWorkWebView = false;

    private Context context;

    private Activity activity;

    @Override
    public void upgrade(Context context, Runnable callback) {
        this.context = context;
        this.activity = (Activity) context;

        if (SELECTED_WEBVIEW_PACKAGE == null) {
            String systemWebViewPackageName = WebViewUpgrade.getSystemWebViewPackageName();
            PackageManager packageManager = context.getPackageManager();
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
            SELECTED_WEBVIEW_PACKAGE = context.getSharedPreferences(FileConstant.PREFS_NAME, Context.MODE_PRIVATE)
                    .getString("selectedWebviewPackage", systemWebViewPackageName);
        }

        boolean useUpgrade = context.getSharedPreferences(FileConstant.PREFS_NAME, Context.MODE_PRIVATE).getBoolean("useUpgrade", true);

        if (!useUpgrade || WebviewUpgraded) {
            finish(callback);
        }
        else {
            // 进程内已经创建过 WebView（例如通过桌面快捷方式直接进入 MainActivity 后再点应用图标回到启动页），
            // 此时系统 WebView 已初始化，不能再做进程内热替换，否则会抛
            // "WebView can only be replaced before System WebView init"。
            // 跳过本次热替换，等下次冷启动时再应用。
            if (isSystemWebViewInitialized()) {
                Log.w(TAG, "当前进程已初始化 WebView，跳过本次热替换");
                WebviewUpgraded = true;
                finish(callback);
                return;
            }
            WebviewUpgraded = true;

            if (WebViewUpgradeProgressDialog == null) {
                WebViewUpgradeProgressDialog = WaitDialog.build()
                        .setMessage(context.getString(R.string.webview_updating))
                        .setCancelable(false);
            }

            final UpgradeCallback upgradeCallback = new UpgradeCallback() {
                @Override
                public void onUpgradeProcess(float percent) {
                    // WaitDialog 在 finish() 里会被置空，
                    // 而 addUpgradeCallback 是累加的、不会自动移除，
                    // 上一次升级遗留的回调仍会被调用，这里必须判空。
                    if (WebViewUpgradeProgressDialog == null) {
                        return;
                    }
                    if (percent <= 0.9 && !WebViewUpgradeProgressDialog.isShow()) {
                        WebViewUpgradeProgressDialog.show();
                    }
                    WebViewUpgradeProgressDialog.setProgress((int) (percent * 100));
                }

                @Override
                public void onUpgradeComplete() {
                    Log.e(TAG, "onUpgradeComplete");
                    if (WebViewUpgradeProgressDialog != null) {
                        WebViewUpgradeProgressDialog.setProgress(100);
                    }
                    WebViewUpgrade.removeUpgradeCallback(this);
                    finish(callback);
                }

                @Override
                public void onUpgradeError(Throwable throwable) {
                    Log.e(TAG, "onUpgradeError: " + throwable);
                    throwable.printStackTrace();
                    // 出错后同样要移除回调，否则下次升级时这个旧回调仍会被触发
                    WebViewUpgrade.removeUpgradeCallback(this);

                    // 极端时序下热替换前 WebView 刚被初始化：跳过本次替换，不算安装失败，
                    // 保留待安装包，下次冷启动再应用，也不要弹失败对话框。
                    if (throwable.getMessage() != null
                            && throwable.getMessage().contains(
                                    "WebView can only be replaced before System WebView init")) {
                        Log.w(TAG, "WebView 已被初始化，跳过本次热替换");
                        finish(callback);
                        return;
                    }

                    // 待安装的包已失败，必须清掉登记，否则每次启动都会重复失败
                    boolean wasPending = getPendingApkVersion(context) != null;
                    if (wasPending) {
                        clearPendingApk(context);
                        Log.e(TAG, "待安装包安装失败，已清除登记");
                    }

                    // webview不对，比如apks的chrome
                    if (throwable.getMessage() != null && throwable.getMessage().contains("Tried to load an invalid WebView provider")) {
                        // 找系统webview赋值
                        String systemWebViewPackageName = WebViewUpgrade.getSystemWebViewPackageName();
                        // 安卓8以下可能找不到
                        if (systemWebViewPackageName != null) {
                            context.getSharedPreferences(FileConstant.PREFS_NAME, Context.MODE_PRIVATE)
                                    .edit()
                                    .putString("selectedWebviewPackage", systemWebViewPackageName)
                                    .apply();
                            SELECTED_WEBVIEW_PACKAGE = systemWebViewPackageName;
                            return;
                        }
                    }
                    String rawMsg = throwable.getMessage() != null
                            ? throwable.getMessage() : context.getString(R.string.common_unknown_reason);
                    // 系统拒绝安装版本低于当前 WebView 的包时，给出可读的解释，
                    // 不要把 MissingWebViewPackageException 原文直接丢给用户
                    String shownMsg;
                    if (rawMsg.contains("version code is lower than expected")) {
                        shownMsg = context.getString(R.string.webview_update_failed_lower_version);
                    }
                    else {
                        shownMsg = context.getString(R.string.webview_update_failed, rawMsg);
                    }
                    MessageDialog.build()
                            .setTitle(R.string.webview_update_failed_title)
                            .setMessage(shownMsg)
                            .setCancelable(false)
                            .setOkButton(R.string.common_set_now, (dialog, view) -> {
                                changeWebviewProvider();
                                finish(callback);
                                return false;
                            })
                            .setCancelButton(R.string.common_later, (dialog, view) -> {
                                finish(callback);
                                return false;
                            })
                            .show();
                }
            };

            // 注册回调（注意 addUpgradeCallback 是累加的，
            // 上面在完成/出错时已调用 removeUpgradeCallback 移除自身）
            WebViewUpgrade.addUpgradeCallback(upgradeCallback);

            // 用未经 hook 的系统查询：替换生效后 WebViewUpgrade 这两个接口
            // 返回的是「应用正在使用的」WebView，且库内部有缓存，
            // 直接拿来和 asset 比较会得出错误结论。
            String SystemWebViewPackageName = SystemWebViewInfo.getPackageName(context);
            String SystemWebViewPackageVersion = SystemWebViewInfo.getVersionName(context);
            Log.e(TAG, "SystemWebViewPackageName: " + SystemWebViewPackageName);
            Log.e(TAG, "SystemWebViewPackageVersion: " + SystemWebViewPackageVersion);
            Log.e(TAG, "SelectedWebviewPackage: " + SELECTED_WEBVIEW_PACKAGE);

            try {
                UpgradeSource upgradeSource;

                // 设备已安装webview
                UpgradePackageSource upgradePackageSource = new UpgradePackageSource(
                        context.getApplicationContext(),
                        SELECTED_WEBVIEW_PACKAGE
                );

                upgradeSource = upgradePackageSource;

                // 优先使用「下载后待安装」的包。
                // 库的 UPGRADE_STATUS 是进程级的、一个进程只能升级一次，
                // 设置页下载的包只能在下次启动时由这里应用。
                File pendingApk = getPendingApk(context);
                if (pendingApk != null) {
                    Log.e(TAG, "使用待安装的 WebView: " + pendingApk.getAbsolutePath()
                            + " (" + pendingApk.length() / 1024 / 1024 + "MB)");
                    UseNetWorkWebView = true;
                    WebViewUpgrade.upgrade(new UpgradeFileSource(context, pendingApk));
                    return;
                }

                // asset内置webview
                String assetWebviewPackageName = hasWebViewApkInAssets(context);
                if (assetWebviewPackageName != null) {
                    String[] result = parsePackageNameAndVersion(assetWebviewPackageName);
                    if (result != null) {
                        String packageName = result[0];  // com.google.android.webview
                        String versionName = result[1];  // 119.0.6045.53
                        Log.e(TAG, "内置webview包名: " + packageName);
                        Log.e(TAG, "内置webview版本: " + versionName);

                        int comparison = compareVersions(versionName, SystemWebViewPackageVersion);

                        if (comparison > 0) {
                            // 使用 asset 中的新版本
                            Log.e(TAG, "Asset 中的 WebView 版本比系统 WebView 新：" + versionName + " > " + SystemWebViewPackageVersion + "，不进行升级操作");
                            upgradeSource = new UpgradeAssetSource(
                                    context,
                                    "webview/" + assetWebviewPackageName);

                            UseAssetWebView = true;

                        } else if (comparison < 0) {
                            // 使用系统已安装的版本
                            Log.e(TAG, "系统已安装的 WebView 版本比Asset 中的 WebView 新：" + SystemWebViewPackageVersion + " > " + versionName + "，不进行升级操作");
                        } else {
                            // 版本号相同，任选其一
                            Log.e(TAG, "Asset 中的 WebView 版本与系统 WebView 版本号相同：" + versionName);
                        }
                    }
                    else {
                        Log.e(TAG, "webview文件名解析失败");
                    }
                }
                else {
                    Log.e(TAG, "无内置webview");
                }

                // 如果webview就是已经选的
                if (upgradeSource == upgradePackageSource && SELECTED_WEBVIEW_PACKAGE.equals(SystemWebViewPackageName)) {
                    Log.e(TAG, "当前选择webview为系统webview，不进行升级操作");
                    finish(callback);
                    return;
                }

                WebViewUpgrade.upgrade(upgradeSource);
            } catch (Exception e) {
                Log.e(TAG, String.valueOf(e));
                finish(callback);
            }
        }
    }

    @Override
    public void changeWebviewProvider() {
        Intent newIntent = new Intent(context, WebViewSelectionActivity.class);
        newIntent.setAction(Intent.ACTION_VIEW);
        activity.startActivity(newIntent);
        activity.overridePendingTransition(
                android.R.anim.fade_in,
                android.R.anim.fade_out
        );
    }

    /**
     * 检查 assets 目录中是否存在 webview/webview.apk 文件
     * @param context Android 上下文对象
     * @return 如果文件存在返回 文件名，否则返回 null
     */
    public String hasWebViewApkInAssets(Context context) {
        try {
            // 尝试列出 assets/webview 目录下的文件
            String[] files = context.getAssets().list("webview");

            if (files != null) {
                // 检查列表中是否包含 apk 文件
                for (String fileName : files) {
                    if (fileName.endsWith(".apk")) {
                        return fileName;
                    }
                }
            }

            return null;
        } catch (IOException e) {
            return null;
        }
    }

    /**
     * 从 APK 文件名中解析包名和版本号
     * 格式：{包名}_{版本号}.apk
     * 例如：com.google.android.webview_119.0.6045.53.apk
     *
     * @param fileName APK 文件名
     * @return 包含包名和版本号的数组，[0] 为包名，[1] 为版本号；如果解析失败返回 null
     */
    public String[] parsePackageNameAndVersion(String fileName) {
        if (fileName == null || !fileName.endsWith(".apk")) {
            return null;
        }

        // 去掉 .apk 后缀
        String baseName = fileName.substring(0, fileName.length() - 4);

        // 找到最后一个下划线的位置（分隔包名和版本号）
        int lastUnderscoreIndex = baseName.lastIndexOf('_');

        if (lastUnderscoreIndex == -1 || lastUnderscoreIndex == 0 || lastUnderscoreIndex == baseName.length() - 1) {
            return null;
        }

        String packageName = baseName.substring(0, lastUnderscoreIndex);
        String versionName = baseName.substring(lastUnderscoreIndex + 1);

        return new String[]{packageName, versionName};
    }

    /**
     * 比较两个版本号的大小
     * 版本号格式：x.x.x.x（纯数字，用点分隔）
     *
     * @param version1 版本号 1
     * @param version2 版本号 2
     * @return version1 > version2 返回 1；version1 < version2 返回 -1；相等返回 0
     */
    public int compareVersions(String version1, String version2) {
        if (version1 == null || version2 == null) {
            throw new IllegalArgumentException("版本号不能为 null");
        }

        // 按点号分割版本号
        String[] v1Parts = version1.split("\\.");
        String[] v2Parts = version2.split("\\.");

        // 获取最大长度
        int maxLength = Math.max(v1Parts.length, v2Parts.length);

        // 逐段比较
        for (int i = 0; i < maxLength; i++) {
            // 如果某一段不存在，视为 0
            int v1Num = i < v1Parts.length ? Integer.parseInt(v1Parts[i]) : 0;
            int v2Num = i < v2Parts.length ? Integer.parseInt(v2Parts[i]) : 0;

            if (v1Num > v2Num) {
                return 1;   // version1 更大
            } else if (v1Num < v2Num) {
                return -1;  // version2 更大
            }
        }

        return 0;  // 两个版本号相等
    }
    
    /**
     * 当前进程是否已经初始化过系统 WebView。
     *
     * <p>放在应用层而不是 WebViewUpgrade 库里，避免维护库的分支；
     * 这里复用库已经提供的反射接口读取框架的 WebViewFactory provider 实例。
     */
    private static boolean isSystemWebViewInitialized() {
        try {
            com.norman.webviewup.lib.service.interfaces.IWebViewFactory factory =
                    com.norman.webviewup.lib.reflect.RuntimeAccess.staticAccess(
                            com.norman.webviewup.lib.service.interfaces.IWebViewFactory.class);
            return factory != null && factory.getProviderInstance() != null;
        } catch (Throwable t) {
            return false;
        }
    }

    private void finish(Runnable callback) {
        if (WebViewUpgradeProgressDialog != null) {
            WebViewUpgradeProgressDialog.dismiss();
            WebViewUpgradeProgressDialog = null;
        }
        callback.run();
    }

    // ---------------- 从在线源下载并安装 ----------------

    /** 下载回调。onStart / onSuccess / onFailure 在主线程触发，onProgress 也是。 */
    public interface DownloadCallback {
        void onStart();

        /** @param percent 0~100，未知时为 -1 */
        void onProgress(int percent);

        void onSuccess();

        void onFailure(String reason);
    }

    /** 待安装 APK 的存放路径（下次启动时应用） */
    private static final String KEY_PENDING_APK = "webview_pending_apk";

    /**
     * 下载 WebView 安装包，登记为「待安装」。
     *
     * <p><b>为什么不在本次运行内直接替换：</b>
     * 库的 UPGRADE_STATUS 是进程级状态，应用启动时
     * {@link WebViewUpgradeAppCompatActivity} 已经调用过一次 upgrade()，
     * 状态变为 COMPLETE 后，同一进程内再次调用 upgrade() 会被直接丢弃。
     * 因此这里只负责下载并把文件路径记下来，真正的替换放到下次启动时做。
     *
     * <p><b>为什么不用库自带的 UpgradeDownloadSource：</b>
     * 它内部用 HttpURLConnection 直连，不走应用配置的 HostsDns，
     * 在本机网络下会在 connect() 处挂起；其线程池是 static 单线程池，
     * 一旦挂住，之后所有下载任务永远排队，表现为「进度一直是 0」。
     * 所以改用 OkHttp 下载，与库的下载器完全解耦。
     *
     * @param activity 用于切回主线程
     * @param entry    目录中选出的条目
     * @param callback 进度回调
     */
    public static void downloadAndInstall(@NonNull Activity activity,
                                          @NonNull WebViewPackageEntry entry,
                                          @NonNull DownloadCallback callback) {
        final Context appCtx = activity.getApplicationContext();

        String prefix = null;
        if (Settings.getGithubAcceleration()) {
            String p = Settings.getGithubDownloadAcceleration();
            if (p != null && !p.isEmpty()) {
                prefix = p;
            }
        }
        final String acceleratedUrl = prefix == null ? entry.url : prefix + entry.url;
        final String originalUrl = entry.url;
        Log.e(TAG, "开始下载 WebView: " + entry.vendor + " " + entry.version);
        Log.e(TAG, "下载地址: " + acceleratedUrl);

        activity.runOnUiThread(callback::onStart);

        new Thread(() -> {
            File apkFile = null;
            try {
                apkFile = downloadToCache(appCtx, acceleratedUrl, activity, callback);
                if (apkFile == null && !acceleratedUrl.equals(originalUrl)) {
                    Log.w(TAG, "加速地址下载失败，改用原始地址重试: " + originalUrl);
                    apkFile = downloadToCache(appCtx, originalUrl, activity, callback);
                }
                if (apkFile == null) {
                    activity.runOnUiThread(() ->
                            callback.onFailure("下载失败，请检查网络或下载加速链接"));
                    return;
                }
                Log.e(TAG, "下载完成: " + apkFile.getAbsolutePath()
                        + " (" + apkFile.length() / 1024 / 1024 + "MB)");

                // 登记为待安装，下次启动时由 upgrade() 使用
                setPendingApk(appCtx, apkFile.getAbsolutePath(), entry.version);
                addDownloadedEntry(appCtx, apkFile.getAbsolutePath(),
                        entry.vendor, entry.version, entry.getArchDisplay());
                Log.e(TAG, "已登记待安装: " + entry.version + " -> " + apkFile.getAbsolutePath());

                activity.runOnUiThread(callback::onSuccess);
            } catch (Throwable e) {
                Log.e(TAG, "WebView 下载异常", e);
                String msg = e.getMessage() != null ? e.getMessage() : "unknown";
                activity.runOnUiThread(() -> callback.onFailure(msg));
            }
        }, "webview-download").start();
    }

    /**
     * 下载指定版本并显示进度对话框，成功后登记为待安装。
     *
     * <p>设置页与启动页的更新提示共用这一套流程，避免两处各写一份。
     * 进度与结果都用 DialogX 展示，与应用其它界面保持一致。
     */
    public static void downloadWithProgress(@NonNull Activity activity,
                                            @NonNull WebViewPackageEntry entry) {
        final WaitDialog dialog = WaitDialog.build()
                .setMessage(entry.vendor + " " + entry.version)
                .setCancelable(false);

        final DownloadCallback callback = new DownloadCallback() {
            @Override
            public void onStart() {
                // 已由下面的 show 处理
            }

            @Override
            public void onProgress(int percent) {
                if (dialog.isShow() && percent >= 0) {
                    dialog.setProgress(percent);
                }
            }

            @Override
            public void onSuccess() {
                dismissQuietly(dialog);
                activity.runOnUiThread(() -> MessageDialog.build()
                        .setTitle(R.string.common_tip)
                        .setMessage(activity.getString(
                                R.string.webview_download_done, entry.version))
                        .setOkButton(android.R.string.ok)
                        .show());
            }

            @Override
            public void onFailure(String reason) {
                dismissQuietly(dialog);
                activity.runOnUiThread(() -> MessageDialog.build()
                        .setTitle(R.string.webview_check_failed)
                        .setMessage(reason)
                        .setOkButton(android.R.string.ok)
                        .show());
            }
        };

        dialog.show();
        downloadAndInstall(activity, entry, callback);
    }

    private static void dismissQuietly(@Nullable WaitDialog dialog) {
        try {
            if (dialog != null) {
                dialog.dismiss();
            }
        } catch (Exception ignored) {
            // 界面已销毁时忽略
        }
    }

    // ---------------- 待安装包的登记与读取 ----------------

    private static SharedPreferences pendingPrefs(@NonNull Context context) {
        return context.getSharedPreferences(FileConstant.PREFS_NAME, Context.MODE_PRIVATE);
    }

    /** 登记待安装的 APK */
    public static void setPendingApk(@NonNull Context context,
                                     @NonNull String apkPath,
                                     @NonNull String version) {
        pendingPrefs(context).edit()
                .putString(KEY_PENDING_APK, apkPath)
                .putString(KEY_PENDING_APK + "_version", version)
                .apply();
    }

    // ---------------- 已下载 WebView 的记录 ----------------

    /** 一条已下载的 WebView 记录 */
    public static final class DownloadedEntry {
        @NonNull
        public final String apkPath;
        @NonNull
        public final String packageName;
        @NonNull
        public final String version;
        @NonNull
        public final String arch;
        public final long time;

        public DownloadedEntry(@NonNull String apkPath, @NonNull String packageName,
                               @NonNull String version, @NonNull String arch, long time) {
            this.apkPath = apkPath;
            this.packageName = packageName;
            this.version = version;
            this.arch = arch;
            this.time = time;
        }

        public String encode() {
            return apkPath + "\u0001" + packageName + "\u0001" + version
                    + "\u0001" + arch + "\u0001" + time;
        }

        @Nullable
        public static DownloadedEntry decode(@NonNull String s) {
            String[] p = s.split("\u0001");
            if (p.length < 5) {
                return null;
            }
            try {
                return new DownloadedEntry(p[0], p[1], p[2], p[3], Long.parseLong(p[4]));
            } catch (NumberFormatException e) {
                return null;
            }
        }
    }

    private static final String KEY_DOWNLOADED = "webview_downloaded_list";

    /** 记录一次下载结果，供选择界面展示 */
    public static void addDownloadedEntry(@NonNull Context context,
                                          @NonNull String apkPath,
                                          @NonNull String packageName,
                                          @NonNull String version,
                                          @NonNull String arch) {
        List<DownloadedEntry> list = getDownloadedEntries(context);
        // 同一个文件只保留一条
        list.removeIf(e -> e.apkPath.equals(apkPath));
        list.add(0, new DownloadedEntry(apkPath, packageName, version, arch,
                System.currentTimeMillis()));

        StringBuilder sb = new StringBuilder();
        for (DownloadedEntry e : list) {
            if (sb.length() > 0) {
                sb.append('\n');
            }
            sb.append(e.encode());
        }
        pendingPrefs(context).edit().putString(KEY_DOWNLOADED, sb.toString()).apply();
    }

    /** 全部已下载记录，文件已不存在的会自动剔除 */
    @NonNull
    public static List<DownloadedEntry> getDownloadedEntries(@NonNull Context context) {
        String raw = pendingPrefs(context).getString(KEY_DOWNLOADED, "");
        List<DownloadedEntry> list = new ArrayList<>();
        if (raw == null || raw.isEmpty()) {
            return list;
        }
        boolean dirty = false;
        for (String line : raw.split("\n")) {
            if (line.isEmpty()) {
                continue;
            }
            DownloadedEntry e = DownloadedEntry.decode(line);
            if (e == null) {
                dirty = true;
                continue;
            }
            File f = new File(e.apkPath);
            if (!f.exists() || f.length() <= 0) {
                dirty = true;
                continue;
            }
            list.add(e);
        }
        if (dirty) {
            StringBuilder sb = new StringBuilder();
            for (DownloadedEntry e : list) {
                if (sb.length() > 0) {
                    sb.append('\n');
                }
                sb.append(e.encode());
            }
            pendingPrefs(context).edit().putString(KEY_DOWNLOADED, sb.toString()).apply();
        }
        return list;
    }

    /**
     * 扫描下载目录，把没有登记在下载列表里的 APK 补回记录。
     *
     * <p>早期版本只有「待安装」记录、没有下载列表；待安装记录被清掉后，
     * 文件还在但界面上就看不到了。这里按 APK 本身解析包名/版本后补登记。
     *
     * @return 是否补回了新记录
     */
    public static boolean recoverOrphanedDownloads(@NonNull Context context) {
        File dir = new File(context.getFilesDir(), "webview_download");
        File[] files = dir.listFiles();
        if (files == null) {
            return false;
        }
        List<String> known = new ArrayList<>();
        for (DownloadedEntry e : getDownloadedEntries(context)) {
            known.add(e.apkPath);
        }
        boolean changed = false;
        for (File f : files) {
            if (!f.isFile() || f.length() <= 0 || !f.getName().endsWith(".apk")) {
                continue;
            }
            String path = f.getAbsolutePath();
            if (known.contains(path)) {
                continue;
            }
            try {
                PackageInfo pi = context.getPackageManager().getPackageArchiveInfo(path, 0);
                if (pi == null || pi.packageName == null) {
                    continue;
                }
                String version = pi.versionName != null
                        ? pi.versionName : String.valueOf(pi.getLongVersionCode());
                addDownloadedEntry(context, path, pi.packageName, version, "");
                known.add(path);
                changed = true;
                Log.i(TAG, "恢复未登记的已下载 WebView: " + pi.packageName + " " + version);
            } catch (Throwable t) {
                Log.w(TAG, "恢复已下载 WebView 记录失败: " + path, t);
            }
        }
        return changed;
    }

    /** 移除一条下载记录（连同文件） */
    public static void removeDownloadedEntry(@NonNull Context context, @NonNull String apkPath) {
        List<DownloadedEntry> list = getDownloadedEntries(context);
        StringBuilder sb = new StringBuilder();
        for (DownloadedEntry e : list) {
            if (e.apkPath.equals(apkPath)) {
                //noinspection ResultOfMethodCallIgnored
                new File(e.apkPath).delete();
                continue;
            }
            if (sb.length() > 0) {
                sb.append('\n');
            }
            sb.append(e.encode());
        }
        pendingPrefs(context).edit().putString(KEY_DOWNLOADED, sb.toString()).apply();
    }

    /**
     * 判断某个包名是否是我们自己下载下来的 WebView 包。
     *
     * <p>用于识别「读到的系统 WebView 信息其实已经被替换污染」的情况：
     * 库的 WEBVIEW 缓存里装的可能是应用内正在使用的下载包，而不是系统原本的。
     */
    public static boolean isDownloadedPackage(@NonNull Context context,
                                              @Nullable String packageName) {
        if (packageName == null) {
            return false;
        }
        for (DownloadedEntry e : getDownloadedEntries(context)) {
            if (packageName.equals(e.packageName)) {
                return true;
            }
        }
        return false;
    }

    /** 待安装 APK 的文件；不存在或已失效时返回 null */
    @Nullable
    public static File getPendingApk(@NonNull Context context) {
        String path = pendingPrefs(context).getString(KEY_PENDING_APK, null);
        if (path == null) {
            return null;
        }
        File f = new File(path);
        if (!f.exists() || f.length() <= 0) {
            // 文件没了，清掉登记
            pendingPrefs(context).edit().remove(KEY_PENDING_APK)
                    .remove(KEY_PENDING_APK + "_version").apply();
            return null;
        }
        return f;
    }

    /** 清除待安装登记（安装成功后调用） */
    public static void clearPendingApk(@NonNull Context context) {
        pendingPrefs(context).edit().remove(KEY_PENDING_APK)
                .remove(KEY_PENDING_APK + "_version").apply();
    }

    /** 待安装包的包名（从 APK 解析），用于界面展示 */
    @NonNull
    public static String getPendingApkPackageName(@NonNull Context context) {
        File f = getPendingApk(context);
        if (f == null) {
            return "";
        }
        try {
            PackageInfo pi = context.getPackageManager().getPackageArchiveInfo(f.getAbsolutePath(), 0);
            return pi != null && pi.packageName != null ? pi.packageName : "";
        } catch (Throwable e) {
            return "";
        }
    }

    /** 待安装包的版本号，用于界面提示 */
    @Nullable
    public static String getPendingApkVersion(@NonNull Context context) {
        return pendingPrefs(context).getString(KEY_PENDING_APK + "_version", null);
    }
    /** 用 URL 的 md5 生成安全的文件名 */
    @NonNull
    private static String safeFileName(@NonNull String url) {
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("MD5");
            byte[] bytes = md.digest(url.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (byte b : bytes) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            return String.valueOf(url.hashCode());
        }
    }

    /**
     * 用 OkHttp 下载到应用私有目录，支持断点续传。
     *
     * @return 下载好的 APK 文件；失败返回 null
     */
    @Nullable
    private static File downloadToCache(@NonNull Context context,
                                        @NonNull String url,
                                        @NonNull Activity activity,
                                        @NonNull DownloadCallback callback) {
        File dir = new File(context.getFilesDir(), "webview_download");
        if (!dir.exists() && !dir.mkdirs()) {
            Log.e(TAG, "无法创建下载目录");
            return null;
        }
        String name = safeFileName(url) + ".apk";
        File target = new File(dir, name);
        File temp = new File(dir, name + ".tmp");

        long existing = temp.exists() ? temp.length() : 0;

        OkHttpClient.Builder builder = new OkHttpClient.Builder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS);
        if (!HostsDns.hostMap.isEmpty()) {
            builder.dns(new HostsDns());
        }

        Request.Builder rb = new Request.Builder().url(url);
        if (existing > 0) {
            rb.header("Range", "bytes=" + existing + "-");
        }

        try (Response response = builder.build().newCall(rb.build()).execute()) {
            if (!response.isSuccessful() || response.body() == null) {
                Log.e(TAG, "下载失败 HTTP " + response.code());
                return null;
            }
            boolean append = response.code() == 206 && existing > 0;
            long total = response.body().contentLength();
            if (total > 0) {
                total += append ? existing : 0;
            }

            try (InputStream in = response.body().byteStream();
                 RandomAccessFile out = new RandomAccessFile(temp, "rw")) {
                if (append) {
                    out.seek(existing);
                }
                else {
                    out.setLength(0);
                    existing = 0;
                }
                byte[] buf = new byte[64 * 1024];
                long written = existing;
                int lastPercent = -1;
                int n;
                while ((n = in.read(buf)) != -1) {
                    out.write(buf, 0, n);
                    written += n;
                    if (total > 0) {
                        int percent = (int) (written * 100 / total);
                        if (percent != lastPercent) {
                            lastPercent = percent;
                            final int p = percent;
                            activity.runOnUiThread(() -> callback.onProgress(p));
                        }
                    }
                }
            }

            if (target.exists() && !target.delete()) {
                Log.w(TAG, "删除旧文件失败");
            }
            if (!temp.renameTo(target)) {
                Log.e(TAG, "重命名失败");
                return null;
            }
            return target;
        } catch (Exception e) {
            Log.e(TAG, "下载异常", e);
            return null;
        }
    }
}
