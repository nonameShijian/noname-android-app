package com.widget.noname.function.functionlibrary.data;

import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import java.util.ArrayList;
import java.util.List;

public class ImportEventViewModel extends ViewModel {
    /** 动态进度行（导入百分比）的固定 id，每次更新只改这一行的文字 */
    public static final long PROGRESS_LOG_ID = -1L;
    /** 动态进度行（当前正在解压的文件）的固定 id */
    public static final long CURRENT_FILE_LOG_ID = -2L;

    private final MutableLiveData<NavigationEvent> navigationEvent = new MutableLiveData<>();

    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private final MutableLiveData<List<LogEntry>> logList = new MutableLiveData<>();
    private final List<LogEntry> logs = new ArrayList<>();

    private long logEntryCounter = 0;

    public LiveData<List<LogEntry>> getLogList() {
        return logList;
    }

    public LiveData<NavigationEvent> getNavigationEvent() {
        return navigationEvent;
    }

    /**
     * 请求切到某个功能页的某个子页。
     *
     * <p>参数改为结构化对象，接收方直接读字段，不必再 split 字符串。
     */
    public void navigateTo(@NonNull String functionName, @NonNull String tabName) {
        navigationEvent.postValue(new NavigationEvent(functionName, tabName));
    }

    /**
     * 追加一条日志。
     *
     * <p>切到主线程执行，因为 {@link MutableLiveData#setValue} 只在主线程可用。
     */
    public void postLogEvent(@NonNull String msg) {
        mainHandler.post(() -> {
            LogEntry entry = new LogEntry(msg);
            entry.setId(logEntryCounter++);
            logs.add(entry);
            logList.setValue(new ArrayList<>(logs));
        });
    }

    /** 更新「导入进度 X%」这一行（不追加新行；内容没变时什么都不做） */
    public void postProgressEvent(@NonNull String msg) {
        postUpdateDynamicLog(PROGRESS_LOG_ID, msg);
    }

    /** 更新「正在解压: xxx」这一行（不追加新行；内容没变时什么都不做） */
    public void postCurrentFileEvent(@NonNull String msg) {
        postUpdateDynamicLog(CURRENT_FILE_LOG_ID, msg);
    }

    private void postUpdateDynamicLog(long id, @NonNull String msg) {
        mainHandler.post(() -> updateDynamicLog(id, msg));
    }

    private void updateDynamicLog(long id, @NonNull String msg) {
        for (LogEntry entry : logs) {
            if (entry.getId() == id) {
                if (msg.equals(entry.getMessage())) {
                    return; // 进度 / 文件名没变，不触发列表刷新
                }
                entry.setMessage(msg);
                logList.setValue(new ArrayList<>(logs));
                return;
            }
        }
        // 第一次出现：占一个固定位置，之后一直原地更新
        LogEntry entry = new LogEntry(id, msg);
        logs.add(entry);
        logList.setValue(new ArrayList<>(logs));
    }
}
