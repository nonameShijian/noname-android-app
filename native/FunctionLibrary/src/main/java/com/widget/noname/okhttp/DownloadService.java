package com.widget.noname.okhttp;

import static com.kongzue.dialogx.dialogs.PopTip.tip;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.os.*;
import android.util.Log;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

import com.widget.noname.function.functionlibrary.R;
import com.widget.noname.util.GitHubUtil;
import com.widget.noname.common.util.VPNDetectionHelper;

import okhttp3.*;

import java.io.*;
import java.net.SocketException;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public class DownloadService extends Service {
    public static final int PROGRESS_NOTIFICATION_ID = 1;
    public static final int SUCCESS_NOTIFICATION_ID = 2;
    public static final int FAILURE_NOTIFICATION_ID = 3;
    public static final int CANCEL_NOTIFICATION_ID = 4;
    public static final String CHANNEL_ID = "DownloadChannel";
    public static final String EXTRA_DOWNLOAD_ID = "downloadId";
    public static final String ACTION_CANCEL_DOWNLOAD = "ACTION_CANCEL_DOWNLOAD";

    /** 每个下载任务独立的通知 ID 从这里开始分配，避免多任务的通知互相覆盖 */
    private static final int TASK_NOTIFICATION_BASE = 1000;
    private static final AtomicInteger nextTaskNotificationId =
            new AtomicInteger(TASK_NOTIFICATION_BASE);
    /** 本进程发过的任务通知 id，便于一键清理 */
    private static final Set<Integer> issuedNotificationIds = ConcurrentHashMap.newKeySet();

    private OkHttpClient client;

    /** 当前正在进行的下载任务：downloadId -> 任务（允许多个任务同时下载） */
    private final Map<String, DownloadTask> tasks = new ConcurrentHashMap<>();
    /** 最近一次 onStartCommand 的 startId，用于避免任务收尾与新任务启动的竞态 */
    private int lastStartId = -1;

    private static class DownloadTask {
        final String id;
        final String url;
        final String filepath;
        final int notificationId;
        volatile boolean canceled = false;
        volatile Call call;
        volatile long received = 0;
        volatile long total = -1;

        DownloadTask(String id, String url, String filepath) {
            this.id = id;
            this.url = url;
            this.filepath = filepath;
            this.notificationId = nextTaskNotificationId.getAndIncrement();
            issuedNotificationIds.add(notificationId);
        }
    }

    public static void createNotificationChannel(Context context) {
        NotificationManagerCompat notificationManager = NotificationManagerCompat.from(context);
        if (!notificationManager.areNotificationsEnabled()) {
            tip(context.getString(R.string.permission_notification_denied));
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.notification_channel_downloads_name),
                    NotificationManager.IMPORTANCE_LOW
            );
            channel.setDescription(context.getString(R.string.notification_channel_updates_description));
            NotificationManager nm = context.getSystemService(NotificationManager.class);
            nm.createNotificationChannel(channel);
        }
    }

    public static void start(Context context, String url, String filename) {
        start(context, url, filename, UUID.randomUUID().toString());
    }

    public static void start(Context context, String url, String filename, String downloadId) {
        Log.e("DownloadService", "start: " + downloadId);

        Intent intent = new Intent(context, DownloadService.class);
        intent.putExtra("url", url);
        intent.putExtra("filepath", filename);
        intent.putExtra(EXTRA_DOWNLOAD_ID, downloadId);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(intent);
        } else {
            context.startService(intent);
        }
    }

    /** 清除本应用发出的所有下载通知（进度 / 成功 / 失败 / 取消 / 各任务通知） */
    public static void clearAllNotifications(Context context) {
        NotificationManager nm = (NotificationManager) context.getSystemService(NOTIFICATION_SERVICE);
        if (nm == null) {
            return;
        }
        nm.cancel(PROGRESS_NOTIFICATION_ID);
        nm.cancel(SUCCESS_NOTIFICATION_ID);
        nm.cancel(FAILURE_NOTIFICATION_ID);
        nm.cancel(CANCEL_NOTIFICATION_ID);
        for (Integer id : issuedNotificationIds) {
            nm.cancel(id);
        }
    }

    @Override
    public void onCreate() {
        Log.e("DownloadService", "onCreate");
        super.onCreate();
        createNotificationChannel();

        boolean isVpnConnected = VPNDetectionHelper.isVPNConnected(this);
        OkHttpClient.Builder builder = new OkHttpClient.Builder();
        if (isVpnConnected) {
            builder.dns(new HostsDns(true));
        }
        client = builder
                .connectTimeout(60, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .build();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        Log.e("DownloadService", "onStartCommand");
        if (intent == null) return START_NOT_STICKY;

        // 处理取消下载的 Action
        if (ACTION_CANCEL_DOWNLOAD.equals(intent.getAction())) {
            String id = intent.getStringExtra(EXTRA_DOWNLOAD_ID);
            if (id != null) {
                Log.e("DownloadService", "用户取消下载: " + id);
                cancelTask(id);
            } else {
                Log.e("DownloadService", "用户取消全部下载");
                cancelAllTasks();
            }
            return START_NOT_STICKY;
        }

        String url = intent.getStringExtra("url");
        String filepath = intent.getStringExtra("filepath");
        String downloadId = intent.getStringExtra(EXTRA_DOWNLOAD_ID);
        if (url == null || filepath == null) {
            return START_NOT_STICKY;
        }
        if (downloadId == null || downloadId.isEmpty()) {
            downloadId = UUID.randomUUID().toString();
        }

        DownloadTask task;
        synchronized (tasks) {
            lastStartId = startId;
            if (tasks.containsKey(downloadId)) {
                // 同一个任务重复启动（不同更新源使用各自的 downloadId，可以并存）
                Log.w("DownloadService", "下载任务已存在，忽略重复启动: " + downloadId);
                return START_NOT_STICKY;
            }
            task = new DownloadTask(downloadId, url, filepath);
            tasks.put(downloadId, task);
        }
        // 通知界面：该任务已开始
        DownloadStatusManager.getInstance().postStart(downloadId);

        // 前台通知：所有任务共用一条聚合进度通知
        Notification notification = buildProgressNotification();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(PROGRESS_NOTIFICATION_ID, notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
        } else {
            startForeground(PROGRESS_NOTIFICATION_ID, notification);
        }

        // 每个任务独立线程，允许多个源同时下载
        new Thread(() -> downloadFile(task), "download-" + task.id).start();

        return START_NOT_STICKY;
    }

    private void downloadFile(DownloadTask task) {
        Log.e("DownloadService", "downloadFile: " + task.id);
        File outputFile = new File(task.filepath);

        // 随机77到143其中一个整数
        int randomNumber = new Random().nextInt(67) + 77;

        Request request = new Request.Builder()
                .url(task.url)
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/" + randomNumber + ".0.0.0 Safari/537.36")
                .build();

        try {
            Call call = client.newCall(request);
            task.call = call;
            try (Response response = call.execute()) {
                if (task.canceled) {
                    throw new IOException("canceled");
                }
                if (!response.isSuccessful()) {
                    throw new IOException("Unexpected code " + response);
                }

                ResponseBody body = response.body();
                if (body == null) {
                    throw new IOException("Empty response body");
                }

                long fileLength = body.contentLength();
                task.total = fileLength;
                try (InputStream inputStream = body.byteStream();
                     FileOutputStream outputStream = new FileOutputStream(outputFile)) {
                    byte[] buffer = new byte[4096];
                    long total = 0;
                    int count;

                    while ((count = inputStream.read(buffer)) != -1) {
                        if (task.canceled) break; // 支持取消
                        total += count;
                        outputStream.write(buffer, 0, count);
                        task.received = total;
                        updateNotificationProgress(task);
                    }
                    outputStream.flush();
                }

                if (task.canceled) {
                    throw new IOException("canceled");
                }
            }

            String path = outputFile.getAbsolutePath();
            DownloadStatusManager.getInstance().postSuccess(task.id, path);
            onDownloadSuccess(task, outputFile);
        } catch (Exception e) {
            if (task.canceled) {
                // 用户取消：删除残留文件，按取消结果通知
                if (outputFile.exists()) {
                    boolean deleted = outputFile.delete();
                    Log.e("DownloadService", "文件删除" + (deleted ? "成功" : "失败"));
                }
                String msg = getString(R.string.notification_status_download_canceled);
                DownloadStatusManager.getInstance().postFailure(task.id, msg);
                onDownloadCanceled(task, msg);
            } else {
                Log.e("DownloadService", "Download failed: " + task.id, e);
                String errorMsg = getString(R.string.notification_status_download_failed_reason, e.getMessage());
                if (e instanceof SocketException &&
                        e.getMessage() != null &&
                        e.getMessage().contains("Software caused connection abort")) {
                    errorMsg = getString(R.string.notification_status_download_interrupted);
                }
                DownloadStatusManager.getInstance().postFailure(task.id, errorMsg);
                onDownloadFailure(task, errorMsg);
            }
        } finally {
            task.call = null;
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            synchronized (tasks) {
                tasks.remove(task.id);
                if (tasks.isEmpty()) {
                    stopForeground(true);
                    if (nm != null) {
                        nm.cancel(PROGRESS_NOTIFICATION_ID);
                    }
                    // 用 startId 停止：若期间有新任务启动，stopSelf(startId) 不会把服务停掉
                    stopSelf(lastStartId);
                } else if (nm != null) {
                    // 还有别的任务在下载：刷新聚合进度通知
                    nm.notify(PROGRESS_NOTIFICATION_ID, buildProgressNotification());
                }
            }
        }
    }

    private void updateNotificationProgress(DownloadTask task) {
        DownloadStatusManager.getInstance().postProgress(task.id, task.received + "," + task.total);
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm != null && !tasks.isEmpty()) {
            nm.notify(PROGRESS_NOTIFICATION_ID, buildProgressNotification());
        }
    }

    /** 所有任务共用的聚合进度通知（单任务时就是该任务的进度） */
    private Notification buildProgressNotification() {
        int count = tasks.size();
        long received = 0;
        long total = 0;
        boolean totalKnown = true;
        for (DownloadTask task : tasks.values()) {
            received += task.received;
            if (task.total > 0) {
                total += task.total;
            } else {
                totalKnown = false;
            }
        }
        int progress = (totalKnown && total > 0)
                ? (int) Math.min(100, received * 100 / total) : 0;

        String title = getString(R.string.notification_channel_progress_downloading);
        String text;
        if (totalKnown && total > 0) {
            text = getString(R.string.notification_channel_status_download_progress,
                    progress, GitHubUtil.formatFileSize(received), GitHubUtil.formatFileSize(total));
        } else {
            text = getString(R.string.common_status_preparing);
        }
        if (count > 1) {
            title = getString(R.string.notification_progress_downloading) + " (" + count + ")";
        }

        // 创建取消下载的Intent（取消全部正在进行的下载）
        Intent cancelIntent = new Intent(this, DownloadService.class);
        cancelIntent.setAction(ACTION_CANCEL_DOWNLOAD);
        PendingIntent cancelPendingIntent = PendingIntent.getService(
                this,
                0,
                cancelIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle(title)
                .setContentText(text)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setProgress(100, progress, !(totalKnown && total > 0))
                .addAction(android.R.drawable.ic_delete, getString(android.R.string.cancel), cancelPendingIntent)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .build();
    }

    private PendingIntent buildLaunchPendingIntent(DownloadTask task, String extraKey, String extraValue) {
        Intent appIntent = new Intent(this, com.widget.noname.LaunchActivity.class);
        appIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        appIntent.putExtra(extraKey, extraValue);
        appIntent.putExtra("from_notification", true);
        // 不同任务用不同 requestCode，避免 PendingIntent 的 extras 被复用
        return PendingIntent.getActivity(
                this,
                task.notificationId,
                appIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
    }

    private void onDownloadSuccess(DownloadTask task, File file) {
        Log.e("DownloadService", "onDownloadSuccess: " + task.id);
        PendingIntent pendingIntent =
                buildLaunchPendingIntent(task, "download_path", file.getAbsolutePath());

        Notification notification = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle(getString(R.string.notification_status_download_complete))
                .setContentText(getString(R.string.notification_action_click_to_install))
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setAutoCancel(false)
                .setOngoing(false)
                .setContentIntent(pendingIntent)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .build();

        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm != null) {
            nm.notify(task.notificationId, notification);
        }
    }

    private void onDownloadFailure(DownloadTask task, String errorMsg) {
        Log.e("DownloadService", "onDownloadFailure: " + task.id);
        PendingIntent pendingIntent = buildLaunchPendingIntent(task, "download_error", errorMsg);

        Notification notification = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle(getString(R.string.notification_status_download_failed))
                .setContentText(errorMsg)
                .setSmallIcon(android.R.drawable.stat_notify_error)
                .setAutoCancel(false)
                .setOngoing(false)
                .setContentIntent(pendingIntent)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setWhen(System.currentTimeMillis())
                .setShowWhen(true)
                .build();

        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm != null) {
            nm.notify(task.notificationId, notification);
        }
    }

    private void onDownloadCanceled(DownloadTask task, String msg) {
        Log.e("DownloadService", "onDownloadCanceled: " + task.id);
        PendingIntent pendingIntent = buildLaunchPendingIntent(task, "download_error", msg);

        Notification notification = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle(getString(R.string.notification_status_download_canceled))
                .setContentText(getString(R.string.notification_reason_download_user_canceled))
                .setSmallIcon(android.R.drawable.ic_delete)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setOnlyAlertOnce(true)
                .build();

        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm != null) {
            nm.notify(task.notificationId, notification);
        }
    }

    /** 取消指定下载任务 */
    private void cancelTask(String id) {
        DownloadTask task = tasks.get(id);
        if (task == null) {
            return;
        }
        task.canceled = true;
        Call call = task.call;
        if (call != null) {
            call.cancel();
        }
    }

    /** 取消全部正在进行的下载任务 */
    private void cancelAllTasks() {
        for (DownloadTask task : tasks.values()) {
            task.canceled = true;
            Call call = task.call;
            if (call != null) {
                call.cancel();
            }
        }
    }

    @Override
    public void onDestroy() {
        // 服务被销毁时取消仍在进行的下载，避免线程悬空、状态卡在“下载中”
        for (DownloadTask task : tasks.values()) {
            task.canceled = true;
            Call call = task.call;
            if (call != null) {
                call.cancel();
            }
        }
        super.onDestroy();
    }

    private void createNotificationChannel() {
        Log.e("DownloadService", "createNotificationChannel");
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.notification_channel_downloads_name),
                    NotificationManager.IMPORTANCE_LOW
            );
            channel.setDescription(getString(R.string.notification_channel_updates_description));
            NotificationManager nm = getSystemService(NotificationManager.class);
            nm.createNotificationChannel(channel);
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
