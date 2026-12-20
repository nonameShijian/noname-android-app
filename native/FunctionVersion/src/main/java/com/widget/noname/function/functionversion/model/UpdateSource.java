package com.widget.noname.function.functionversion.model;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * 一个「更新源」配置。
 *
 * <p>对应「配置更新源」对话框里的五个字段：名称 / 用户名 / 仓库 / 分支 / 文件名。
 * 每个源互相独立 —— 各有一份自己的检测结果。
 */
public class UpdateSource {

    public static final int STATE_IDLE = 0;      // 还没检测过
    public static final int STATE_CHECKING = 1;  // 正在检测
    public static final int STATE_OK = 2;        // 检测成功，拿到了最新版本号
    public static final int STATE_FAILED = 3;    // 检测失败

    @NonNull
    public String name = "";
    @NonNull
    public String username = "";
    @NonNull
    public String repo = "";
    @NonNull
    public String branch = "";
    @NonNull
    public String filename = "";

    /** 检测到的最新版本号（仅 STATE_OK 时有值） */
    @Nullable
    private String latestVersion = null;
    /** 最近一次检测的状态 */
    private int checkState = STATE_IDLE;
    /** 检测失败时的错误信息 */
    @Nullable
    private String errorMessage = null;

    public UpdateSource() {
    }

    public UpdateSource(@NonNull String name, @NonNull String username, @NonNull String repo,
                        @NonNull String branch, @NonNull String filename) {
        this.name = name;
        this.username = username;
        this.repo = repo;
        this.branch = branch;
        this.filename = filename;
    }

    /**
     * 拼出原始下载地址（GitHub raw）。
     *
     * <p>与原来保持一致 —— 改动拼接方式会让用户已配好的源失效。
     */
    @NonNull
    public String toRawUrl() {
        return "https://raw.githubusercontent.com/" + username + "/" + repo
                + "/" + branch + "/" + filename;
    }

    /** 显示用的「用户名/仓库」 */
    @NonNull
    public String label() {
        String u = username == null ? "" : username;
        String r = repo == null ? "" : repo;
        return u + "/" + r;
    }

    // ---- 检测状态 ----

    public int getCheckState() {
        return checkState;
    }

    @Nullable
    public String getLatestVersion() {
        return latestVersion;
    }

    @Nullable
    public String getErrorMessage() {
        return errorMessage;
    }

    public void setChecking() {
        checkState = STATE_CHECKING;
        errorMessage = null;
    }

    public void setChecked(@NonNull String latestVersion) {
        this.latestVersion = latestVersion;
        checkState = STATE_OK;
        errorMessage = null;
    }

    public void setFailed(@Nullable String message) {
        checkState = STATE_FAILED;
        errorMessage = message;
    }

    public void resetCheck() {
        checkState = STATE_IDLE;
        latestVersion = null;
        errorMessage = null;
    }

    @NonNull
    public String toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("name", name);
            o.put("username", username);
            o.put("repo", repo);
            o.put("branch", branch);
            o.put("filename", filename);
        } catch (Exception ignored) {
        }
        return o.toString();
    }

    @Nullable
    public static UpdateSource fromJson(@Nullable String json) {
        if (json == null || json.isEmpty()) {
            return null;
        }
        try {
            JSONObject o = new JSONObject(json);
            return new UpdateSource(
                    o.optString("name", ""),
                    o.optString("username", ""),
                    o.optString("repo", ""),
                    o.optString("branch", ""),
                    o.optString("filename", ""));
        } catch (Exception e) {
            return null;
        }
    }

    @NonNull
    public static String toArrayJson(@NonNull List<UpdateSource> list) {
        JSONArray arr = new JSONArray();
        for (UpdateSource s : list) {
            try {
                arr.put(new JSONObject(s.toJson()));
            } catch (Exception ignored) {
            }
        }
        return arr.toString();
    }

    @NonNull
    public static List<UpdateSource> fromArrayJson(@Nullable String json) {
        List<UpdateSource> out = new ArrayList<>();
        if (json == null || json.isEmpty()) {
            return out;
        }
        try {
            JSONArray arr = new JSONArray(json);
            for (int i = 0; i < arr.length(); i++) {
                UpdateSource s = fromJson(arr.optJSONObject(i) == null
                        ? null : arr.optJSONObject(i).toString());
                if (s != null) {
                    out.add(s);
                }
            }
        } catch (Exception ignored) {
        }
        return out;
    }
}
