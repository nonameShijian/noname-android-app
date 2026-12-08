package com.widget.noname.startup;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;

import com.widget.noname.common.util.FileUtil;

import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 启动期后台任务调度。
 *
 * <p>这些工作都满足三个条件：不依赖 UI、失败不影响启动、越早做完越有用，
 * 因此可以在启动页阶段就并行执行，而不是等 LaunchActivity 起来后串行处理。
 *
 * <p>启动页可能被用户在设置里关闭，此时不会有这段"免费时间"，
 * 调用方应保证即使全部任务都没来得及执行，功能依然正确（只是慢一点）。
 */
public final class StartupTasks {

    private static final String TAG = "StartupTasks";

    private static final ExecutorService BACKGROUND = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "startup-task");
        t.setDaemon(true);
        return t;
    });

    private static volatile boolean sStarted;

    private StartupTasks() {
    }

    /**
     * 启动后台任务。可重复调用，只会执行一次。
     *
     * <p>建议在启动页 onCreate 中调用；若启动页被关闭，
     * 由 LaunchActivity 在同样位置兜底调用一次。
     */
    public static synchronized void preload(@NonNull Context context) {
        if (sStarted) {
            return;
        }
        sStarted = true;
        final Context app = context.getApplicationContext();

        // hosts：网络 + 解析，实测 130~250ms，是这批任务里收益最大的
        HostsLoader.preload(app);

        // 清理下载缓存：文件 IO，缓存大时可能较慢
        BACKGROUND.execute(() -> {
            long t0 = System.currentTimeMillis();
            try {
                FileUtil.deleteFolderRecursively(new File(app.getCacheDir(), "download"));
            } catch (Exception e) {
                Log.w(TAG, "清理下载缓存失败", e);
            }
            long cost = System.currentTimeMillis() - t0;
            if (cost >= 5) {
                Log.d(TAG, "清理下载缓存耗时 " + cost + "ms");
            }
        });
    }
}
