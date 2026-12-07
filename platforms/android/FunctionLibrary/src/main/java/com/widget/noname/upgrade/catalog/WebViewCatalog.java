package com.widget.noname.upgrade.catalog;

import android.content.Context;
import android.os.Build;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.tencent.mmkv.MMKV;
import com.widget.noname.Settings;
import com.widget.noname.okhttp.HostsDns;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * WebView 更新目录（webview_packages.json）的加载与筛选。
 *
 * <p>数据来源：
 * <a href="https://github.com/JonaNorman/WebViewPackage">JonaNorman/WebViewPackage</a>。
 * 该文件列出了各家 WebView（google / android / huawei / chrome / amazon）
 * 可选安装包，每项包含版本、所需最低 API、架构和下载地址。
 *
 * <p>缓存 7 天，避免每次启动都请求网络。
 */
public final class WebViewCatalog {

    private static final String TAG = "WebViewCatalog";

    static final String CATALOG_URL =
            "https://raw.githubusercontent.com/JonaNorman/WebViewPackage/main/webview_packages.json";

    private static final String KEY_CACHE_JSON = "webview_catalog_json";
    private static final String KEY_CACHE_TIME = "webview_catalog_time";
    private static final long CACHE_TTL_MS = 7L * 24 * 60 * 60 * 1000;

    private final List<WebViewPackageEntry> entries;

    private WebViewCatalog(@NonNull List<WebViewPackageEntry> entries) {
        this.entries = entries;
    }

    // ---------------- 加载 ----------------

    /**
     * 加载目录：优先用 7 天内的缓存，否则请求网络。
     *
     * @return 加载成功返回目录对象；失败返回 null（调用方需要区分“网络失败”和“无更新”）
     */
    @Nullable
    public static WebViewCatalog load(@NonNull Context context) {
        MMKV mmkv = MMKV.defaultMMKV();
        long lastUpdate = mmkv.decodeLong(KEY_CACHE_TIME, 0);
        String cached = mmkv.decodeString(KEY_CACHE_JSON, "");

        if (System.currentTimeMillis() - lastUpdate < CACHE_TTL_MS
                && cached != null && !cached.isEmpty()) {
            WebViewCatalog c = parse(cached);
            if (c != null) {
                Log.d(TAG, "使用缓存的更新目录");
                return c;
            }
        }

        String fresh = fetch(context);
        if (fresh == null) {
            // 网络失败时若有旧缓存，宁可给旧的也不要空
            if (cached != null && !cached.isEmpty()) {
                Log.w(TAG, "网络获取失败，回退到旧缓存");
                return parse(cached);
            }
            return null;
        }

        mmkv.encode(KEY_CACHE_JSON, fresh);
        mmkv.encode(KEY_CACHE_TIME, System.currentTimeMillis());
        return parse(fresh);
    }

    /** 强制刷新（忽略缓存），供设置页手动检测使用 */
    @Nullable
    public static WebViewCatalog refresh(@NonNull Context context) {
        MMKV mmkv = MMKV.defaultMMKV();
        String fresh = fetch(context);
        if (fresh == null) {
            return null;
        }
        mmkv.encode(KEY_CACHE_JSON, fresh);
        mmkv.encode(KEY_CACHE_TIME, System.currentTimeMillis());
        return parse(fresh);
    }

    @Nullable
    private static String fetch(@NonNull Context context) {
        OkHttpClient.Builder b = new OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS);

        // 与项目其它网络请求保持一致：非 VPN 时使用 hosts 加速
        if (!HostsDns.hostMap.isEmpty()) {
            b.dns(new HostsDns());
        }

        // raw.githubusercontent.com 在国内基本无法直连（实测 15s 超时），
        // 因此默认直接使用设置里的 Github 加速前缀。
        // 但加速服务本身也可能失效，所以失败时再退回直连一次作为兜底。
        String prefix = null;
        if (Settings.getGithubAcceleration()) {
            String p = Settings.getGithubDownloadAcceleration();
            if (p != null && !p.isEmpty()) {
                prefix = p;
            }
        }

        if (prefix != null) {
            String accelerated = prefix + CATALOG_URL;
            Log.d(TAG, "请求更新目录: " + accelerated);
            String r = requestOnce(b.build(), accelerated);
            if (r != null) {
                return r;
            }
            Log.w(TAG, "加速地址失败，尝试直连");
        }

        Log.d(TAG, "请求更新目录: " + CATALOG_URL);
        return requestOnce(b.build(), CATALOG_URL);
    }

    @Nullable
    private static String requestOnce(@NonNull OkHttpClient client, @NonNull String url) {
        Request request = new Request.Builder().url(url).build();
        try (Response response = client.newCall(request).execute()) {
            if (response.isSuccessful() && response.body() != null) {
                return response.body().string();
            }
            Log.w(TAG, "更新目录请求失败: " + response.code() + " " + url);
        } catch (IOException e) {
            Log.w(TAG, "更新目录请求异常: " + url, e);
        }
        return null;
    }

    @Nullable
    private static WebViewCatalog parse(@NonNull String json) {
        try {
            JSONObject root = JSONObject.parseObject(json);
            JSONArray vendors = root.getJSONArray("vendors");
            if (vendors == null) {
                return null;
            }
            List<WebViewPackageEntry> list = new ArrayList<>();
            for (int i = 0; i < vendors.size(); i++) {
                JSONObject v = vendors.getJSONObject(i);
                String vendorId = v.getString("vendor");
                List<String> pkgNames = new ArrayList<>();
                JSONArray pn = v.getJSONArray("package_names");
                if (pn != null) {
                    for (int k = 0; k < pn.size(); k++) {
                        pkgNames.add(pn.getString(k));
                    }
                }
                JSONArray pkgs = v.getJSONArray("packages");
                if (pkgs == null) {
                    continue;
                }
                for (int k = 0; k < pkgs.size(); k++) {
                    JSONObject p = pkgs.getJSONObject(k);
                    list.add(new WebViewPackageEntry(
                            vendorId == null ? "" : vendorId,
                            pkgNames,
                            String.valueOf(p.getString("version")),
                            p.getIntValue("min_api"),
                            String.valueOf(p.getString("arch")),
                            String.valueOf(p.getString("url"))));
                }
            }
            Log.d(TAG, "更新目录解析完成，共 " + list.size() + " 条");
            return new WebViewCatalog(list);
        } catch (Exception e) {
            Log.e(TAG, "更新目录解析失败", e);
            return null;
        }
    }

    // ---------------- 查询 ----------------

    /** 目录中是否存在与给定包名匹配的条目 */
    public boolean hasPackage(@NonNull String packageName) {
        for (WebViewPackageEntry e : entries) {
            if (e.matchesPackage(packageName)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 取出该包名下所有可安装在当前设备上的条目。
     *
     * <p>筛选条件：arch 匹配 + min_api 不高于当前系统版本。
     */
    @NonNull
    public List<WebViewPackageEntry> getInstallable(@NonNull String packageName) {
        String[] abis = Build.SUPPORTED_ABIS;
        int sdk = Build.VERSION.SDK_INT;
        List<WebViewPackageEntry> result = new ArrayList<>();
        for (WebViewPackageEntry e : entries) {
            if (e.matchesPackage(packageName) && e.supportsArch(abis) && e.minApi <= sdk) {
                result.add(e);
            }
        }
        return result;
    }

    /**
     * 取该包名下可安装的最高版本。
     *
     * <p>注意不能只看版本号：同一版本可能对应多个 min_api / arch 的包，
     * 这里先用 {@link #getInstallable(String)} 过滤出本机可用的，
     * 再排序取第一：版本优先，同版本时 arch 更匹配的优先，最后看 min_api。
     */
    @Nullable
    public WebViewPackageEntry getLatestInstallable(@NonNull String packageName) {
        List<WebViewPackageEntry> candidates = getInstallable(packageName);
        if (candidates.isEmpty()) {
            return null;
        }
        final String[] abis = Build.SUPPORTED_ABIS;
        Collections.sort(candidates, (a, b) -> {
            int v = compareVersion(b.version, a.version);       // 版本降序
            if (v != 0) {
                return v;
            }
            int arch = Integer.compare(b.getArchRank(abis), a.getArchRank(abis));  // arch 更匹配优先
            if (arch != 0) {
                return arch;
            }
            return Integer.compare(b.minApi, a.minApi);         // 同版本取 min_api 更高的
        });
        return candidates.get(0);
    }

    /** 供界面展示：目录中所有 vendor 名称 */
    @NonNull
    public List<String> getVendors() {
        List<String> v = new ArrayList<>();
        for (WebViewPackageEntry e : entries) {
            if (!v.contains(e.vendor)) {
                v.add(e.vendor);
            }
        }
        return v;
    }

    // ---------------- 版本比较 ----------------

    /**
     * 比较两个版本号字符串（形如 146.0.7680.164，也兼容 142-7444 这种）。
     *
     * @return 正数表示 v1 更新，负数表示 v2 更新，0 表示相同
     */
    public static int compareVersion(@NonNull String v1, @NonNull String v2) {
        String[] a = v1.split("[.-]");
        String[] b = v2.split("[.-]");
        int n = Math.max(a.length, b.length);
        for (int i = 0; i < n; i++) {
            long x = i < a.length ? toNumber(a[i]) : 0;
            long y = i < b.length ? toNumber(b[i]) : 0;
            if (x != y) {
                return Long.compare(x, y);
            }
        }
        return 0;
    }

    private static long toNumber(@NonNull String s) {
        try {
            return Long.parseLong(s.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
