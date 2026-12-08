package org.apache.cordova.webviewfilesystemloader;

import android.annotation.SuppressLint;
import android.content.res.AssetManager;
import android.os.Environment;
import android.util.Log;
import android.webkit.MimeTypeMap;
import android.webkit.WebResourceResponse;

import androidx.webkit.WebViewAssetLoader;

import com.widget.noname.Settings;

import org.apache.cordova.CordovaPlugin;
import org.apache.cordova.CordovaPluginPathHandler;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.text.DateFormat;
import java.text.DateFormatSymbols;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class WebViewFileSystemLoader extends CordovaPlugin {

    private static String prefix = "";
    private static boolean loadAssets = true;
    private static boolean inDocuments = false;

    public CordovaPluginPathHandler getPathHandler() {
        AssetManager assetManager =  cordova.getContext().getAssets();

        WebViewAssetLoader.PathHandler pathHandler = path -> {
            try {
                if (path.isEmpty()) {
                    path = "index.html";
                }
                // 兼容模式：只对「被标记的旧版本体包」生效
                //   —— 导入过本体包、且其 localStorage 里还没有 noname_inited。
                //
                // 这种情况在 noname/init/cordova.js 里直接
                // localStorage.getItem("noname_inited") 拿路径，没有值就会在
                // lib.path.join 处抛 "Path must be a string. Received null"。
                // 走一次兼容页把值写进去之后就恢复正常直连。
                //
                // 原来还有一个用户开关 Settings.getCompatibilityMode()，
                // 已经从设置页移除并恒返回 false，这里不再看它。
                boolean CompatibilityMode = compatMarkedForCurrentGame();
                InputStream is = null;

                String[] split = ("www/" + path).split("/");
                String[] newSplit = Arrays.copyOfRange(split, 0, split.length - 1);
                List<String> list = Arrays.asList(assetManager.list(String.join("/", newSplit)));

                String[] split2 = ("compatibility/" + path).split("/");
                String[] newSplit2 = Arrays.copyOfRange(split2, 0, split2.length - 1);
                List<String> list2 = Arrays.asList(assetManager.list(String.join("/", newSplit2)));

                Long lastModified = null;
                if (isLoadAssets()) {
                    if (list.contains(split[split.length - 1])) {
                        is = assetManager.open("www/" + path, AssetManager.ACCESS_STREAMING);
                    }
                    else if (CompatibilityMode && list2.contains(split2[split2.length - 1])) {
                        is = assetManager.open("compatibility/" + path, AssetManager.ACCESS_STREAMING);
                    }
                }
                if (is == null) {
                    File file;
                    if (inDocuments) {
                        // sd为null会报错返回
                        File sd = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS);
                        File noname = new File(sd.getAbsoluteFile() + "/noname");
                        file = new File(noname, prefix + path);
                    }
                    else {
                        file = new File(
                                webView.getContext().getExternalFilesDir(null).getParentFile(),
                                prefix + path
                        );
                    }
                    // Log.e("WebviewFilesystemLoader", file.getAbsolutePath());
                    if (!file.exists()) {
                        return notFoundResponse();
                    }
                    lastModified = file.lastModified();
                    is = new FileInputStream(file);
                }
                String mimeType = "text/html";
                String extension = MimeTypeMap.getFileExtensionFromUrl(path);
                if (extension != null) {
                    if (path.endsWith(".js") || path.endsWith(".mjs")) {
                        // Make sure JS files get the proper mimetype to support ES modules
                        mimeType = "application/javascript";
                    } else if (path.endsWith(".wasm")) {
                        mimeType = "application/wasm";
                    } else {
                        mimeType = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension);
                    }
                }

                WebResourceResponse response = new WebResourceResponse(mimeType, null, is);
                if (lastModified != null) {
                    Locale aLocale = Locale.US;
                    @SuppressLint("SimpleDateFormat")
                    DateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", new DateFormatSymbols(aLocale));
                    Map<String, String> headers = new HashMap<>();
                    headers.put("last-modified", fmt.format(new Date(lastModified)));
                    if (response.getResponseHeaders() != null) {
                        headers.putAll(response.getResponseHeaders());
                    }
                    response.setResponseHeaders(headers);
                }
                return response;
            } catch (Exception e) {
                return null;
            }
        };

        return new CordovaPluginPathHandler(pathHandler);
    }

    private WebResourceResponse notFoundResponse() {
        return new WebResourceResponse(null, null, null);
    }

    /**
     * 当前游戏是否被标记为「需要走一次兼容页」。
     *
     * <p>判断逻辑在宿主的 {@code com.widget.noname.common.util.NonameCompatLauncher}
     * 里：导入「无名杀·本体包」时记录该目录，且其 localStorage 中还没有
     * {@code noname_inited} 时返回 true。
     *
     * <p>这里用反射调用有两个原因：
     * <ol>
     *   <li>{@code :app} 模块只依赖 {@code :CordovaLib}，编译期够不到 {@code :Common}；</li>
     *   <li>插件不该硬依赖宿主的具体实现，宿主没装这一套时应当安静降级。</li>
     * </ol>
     * 拿不到就当作没有标记，行为与改动前一致。
     */
    private static boolean compatMarkedForCurrentGame() {
        try {
            Class<?> cls = Class.forName("com.widget.noname.common.util.NonameCompatLauncher");
            String gameDir = currentGameDir();
            if (gameDir == null) {
                return false;
            }
            java.lang.reflect.Method m = cls.getMethod("needsCompatPage", String.class);
            Object r = m.invoke(null, gameDir);
            return Boolean.TRUE.equals(r);
        } catch (Throwable e) {
            return false;
        }
    }

    /**
     * 当前游戏根目录。
     *
     * <p>直接读 MMKV，与 {@code JsPathUtil.getGameRootPath} / {@code MainActivity}
     * 用的是同一个键，避免这里再缓存一份出现不同步。
     */
    private static String currentGameDir() {
        try {
            String path = com.tencent.mmkv.MMKV.defaultMMKV()
                    .getString("game_path_init_path", null);
            return path != null && !path.isEmpty() ? path : null;
        } catch (Throwable e) {
            return null;
        }
    }

    public static String getPrefix() {
        return prefix;
    }

    public static void setPrefix(String prefix) {
        WebViewFileSystemLoader.prefix = prefix;
    }



    public static boolean isLoadAssets() {
        return loadAssets;
    }

    public static void setLoadAssets(boolean loadAssets) {
        WebViewFileSystemLoader.loadAssets = loadAssets;
    }



    public static boolean isInDocuments() {
        return inDocuments;
    }

    public static void setInDocuments(boolean inDocuments) {
        WebViewFileSystemLoader.inDocuments = inDocuments;
    }
}
