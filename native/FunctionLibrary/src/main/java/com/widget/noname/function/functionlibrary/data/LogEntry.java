package com.widget.noname.function.functionlibrary.data;

public class LogEntry {
    /** 动态进度行允许原地修改文字（例如「导入进度 42%」），不追加新行 */
    private String message;
    private long timestamp;

    private long id;

    public LogEntry(String message) {
        this.message = message;
        this.timestamp = System.currentTimeMillis();
    }

    public LogEntry(long id, String message) {
        this.id = id;
        this.message = message;
        this.timestamp = System.currentTimeMillis();
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
        this.timestamp = System.currentTimeMillis();
    }

    public long getTimestamp() {
        return timestamp;
    }

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }
}
