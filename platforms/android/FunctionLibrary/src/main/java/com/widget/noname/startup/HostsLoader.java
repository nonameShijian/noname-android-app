package com.widget.noname.startup;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.alibaba.fastjson.JSONArray;
import com.tencent.mmkv.MMKV;
import com.widget.noname.okhttp.HostsDns;

import java.io.IOException;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * hosts 数据的加载器。
 *
 * <p>把原先写在 LaunchActivity 里的「读缓存 / 请求网络 / 解析 JSON / 填充 DNS 表」
 * 抽成纯数据操作：不触碰任何 UI，因此可以在启动页阶段放到后台线程提前执行。
 *
 * <p>原实现是在 UI 线程上做的，其中 {@link InetAddress#getByName(String)}
 * 会触发真实的 DNS 解析，是明确的阻塞点（实测 130~250ms）。
 *
 * <p>UI 相关的后续动作（隐私协议弹窗等）仍由调用方在主线程完成。
 */
public final class HostsLoader {

    private static final String TAG = "HostsLoader";

    private static final String KEY_CACHE = "hosts_cache";
    private static final String KEY_LAST_UPDATE = "hosts_last_update";
    private static final String HOSTS_URL = "https://raw.hellogithub.com/hosts.json";
    /** 缓存有效期：7 天 */
    private static final long CACHE_TTL_MS = 7L * 24 * 60 * 60 * 1000;

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "hosts-loader");
        t.setDaemon(true);
        return t;
    });

    private static volatile Future<Boolean> sPending;
    private static volatile boolean sLoaded;

    private HostsLoader() {
    }

    /** 是否已经加载完成过（缓存命中或网络返回） */
    public static boolean isLoaded() {
        return sLoaded;
    }

    /**
     * 在后台线程开始加载，可重复调用（只会真正执行一次）。
     */
    public static synchronized void preload(@NonNull Context context) {
        if (sLoaded) {
            return;
        }
        if (sPending != null && !sPending.isDone()) {
            return;
        }
        final Context app = context.getApplicationContext();
        sPending = EXECUTOR.submit(() -> loadBlocking(app));
    }

    /**
     * 等待加载完成（仅在确实需要结果时调用）。
     *
     * @return true 表示已加载完成；false 表示超时或尚未开始
     */
    public static boolean await(long timeoutMs) {
        Future<Boolean> f = sPending;
        if (f == null) {
            return false;
        }
        try {
            return f.get(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            Log.w(TAG, "等待 hosts 加载超时");
        } catch (Exception e) {
            Log.w(TAG, "等待 hosts 加载失败", e);
        }
        return false;
    }

    /**
     * 同步执行加载：优先用缓存，缓存过期则请求网络。
     *
     * @return 是否成功拿到并应用了数据
     */
    private static boolean loadBlocking(@NonNull Context context) {
        long t0 = System.currentTimeMillis();
        try {
            MMKV mmkv = MMKV.defaultMMKV();
            long lastUpdate = mmkv.decodeLong(KEY_LAST_UPDATE, 0);
            String cached = mmkv.decodeString(KEY_CACHE, "");

            if (System.currentTimeMillis() - lastUpdate < CACHE_TTL_MS && cached != null && !cached.isEmpty()) {
                try {
                    applyHosts(cached);
                    markLoaded(t0, "cache");
                    return true;
                } catch (Exception e) {
                    Log.w(TAG, "缓存解析失败，转为请求网络", e);
                }
            }

            String fresh = fetchFromNetwork();
            if (fresh == null) {
                Log.w(TAG, "网络获取 hosts 失败");
                return false;
            }
            mmkv.encode(KEY_CACHE, fresh);
            mmkv.encode(KEY_LAST_UPDATE, System.currentTimeMillis());
            applyHosts(fresh);
            markLoaded(t0, "network");
            return true;
        } catch (Exception e) {
            Log.e(TAG, "hosts 加载异常", e);
            return false;
        }
    }

    @Nullable
    private static String fetchFromNetwork() {
        OkHttpClient client = new OkHttpClient();
        Request request = new Request.Builder().url(HOSTS_URL).build();
        try (Response response = client.newCall(request).execute()) {
            if (response.isSuccessful() && response.body() != null) {
                return response.body().string();
            }
            Log.w(TAG, "hosts 请求失败: " + response.code());
        } catch (IOException e) {
            Log.w(TAG, "hosts 请求异常", e);
        }
        return null;
    }

    /** 解析 hosts JSON 并填充 {@link HostsDns#hostMap} */
    private static void applyHosts(@NonNull String json) throws UnknownHostException {
        JSONArray array = JSONArray.parseArray(json);
        for (int i = 0; i < array.size(); i++) {
            JSONArray pair = array.getJSONArray(i);
            String ip = pair.getString(0);
            String host = pair.getString(1);
            InetAddress address = InetAddress.getByName(ip);
            HostsDns.hostMap.computeIfAbsent(host, k -> new ArrayList<>()).add(address);
        }
    }

    private static void markLoaded(long startMs, @NonNull String source) {
        sLoaded = true;
        Log.d(TAG, "hosts 加载完成(" + source + ") 耗时 " + (System.currentTimeMillis() - startMs) + "ms");
    }
}
