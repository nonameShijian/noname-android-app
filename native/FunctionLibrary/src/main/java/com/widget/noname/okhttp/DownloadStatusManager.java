package com.widget.noname.okhttp;

import android.os.Handler;
import android.os.Looper;

import androidx.lifecycle.MutableLiveData;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class DownloadStatusManager {
    private static final DownloadStatusManager INSTANCE = new DownloadStatusManager();
    public final MutableLiveData<DownloadEvent> downloadEvent = new MutableLiveData<>();

    /** 当前正在进行的下载任务 id 集合（允许同时存在多个下载任务） */
    private final Set<String> activeIds = ConcurrentHashMap.newKeySet();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private DownloadStatusManager() {}

    public static DownloadStatusManager getInstance() {
        return INSTANCE;
    }

    /** 是否有任意下载正在进行 */
    public boolean isDownloading() {
        return !activeIds.isEmpty();
    }

    /** 指定的下载任务是否正在进行（用于区分不同更新源 / 不同下载任务） */
    public boolean isDownloading(String downloadId) {
        return downloadId != null && activeIds.contains(downloadId);
    }

    /** 下载开始（DownloadService 已接手）时调用 */
    public void postStart(String downloadId) {
        activeIds.add(downloadId);
        dispatch(new DownloadEvent(DownloadEvent.Type.START, downloadId, ""), false);
    }

    public void postSuccess(String downloadId, String path) {
        activeIds.remove(downloadId);
        dispatch(new DownloadEvent(DownloadEvent.Type.SUCCESS, downloadId, path), false);
    }

    public void postFailure(String downloadId, String message) {
        activeIds.remove(downloadId);
        dispatch(new DownloadEvent(DownloadEvent.Type.FAILURE, downloadId, message), false);
    }

    public void postProgress(String downloadId, String progress) {
        // 收到进度说明下载仍在进行
        activeIds.add(downloadId);
        // 进度事件可以合并（postValue 会丢掉中间值），终态事件不能
        dispatch(new DownloadEvent(DownloadEvent.Type.PROGRESS, downloadId, progress), true);
    }

    /**
     * @param coalesce true 表示这是可以合并的高频事件（进度），用 postValue；
     *                 false 表示 START / SUCCESS / FAILURE，必须逐个送达，不能被合并丢掉
     */
    private void dispatch(DownloadEvent event, boolean coalesce) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            downloadEvent.setValue(event);
        } else if (coalesce) {
            downloadEvent.postValue(event);
        } else {
            mainHandler.post(() -> downloadEvent.setValue(event));
        }
    }

    public static class DownloadEvent {
        public enum Type { START, SUCCESS, FAILURE, PROGRESS }
        public final Type type;
        /** 产生该事件的下载任务 id（多任务并发时用于区分） */
        public final String downloadId;
        public final String data;

        public DownloadEvent(Type type, String downloadId, String data) {
            this.type = type;
            this.downloadId = downloadId;
            this.data = data;
        }
    }
}
