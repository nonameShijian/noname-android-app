package com.widget.noname.function.functionversion.model;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.tencent.mmkv.MMKV;

import java.util.List;

/**
 * 更新源的持久化。
 *
 * <p>存成一个 JSON 数组（{@link UpdateSource#toArrayJson}），key 用新的
 * {@link #KEY_SOURCES}，不复用旧的 {@code UPDATE_URL_KEY} ——
 * 旧值只有一个 URL 字符串，格式不同，强行兼容会把老用户的数据弄坏。
 *
 * <p><b>默认源</b>：列表为空时返回一个内置的 Github 源，
 * 满足「现有的默认为第一个」。它不写回磁盘 —— 用户没改过配置时
 * 每次读到的都是这份内置的，改了才落盘。
 */
public final class UpdateSourceStore {

    private static final String KEY_SOURCES = "update_source_list_v1";
    /** 旧版本内置默认源的名称，用于把已持久化的老数据迁移到新名称 */
    private static final String LEGACY_DEFAULT_NAME = "Github";

    /** 内置的默认源（原来的 Github 源） */
    @NonNull
    public static UpdateSource defaultSource() {
        // 与 AssetFragment.DEFAULT_UPDATE_URL_GITHUB 用同一份来源（DownloadSettings），
        // 避免两处硬编码出不一致的默认源。
        com.widget.noname.Settings.DownloadSettings ds =
                new com.widget.noname.Settings.DownloadSettings();
        return new UpdateSource(
                ds.getGitConfigName(),
                ds.getGitUserName(),
                ds.getGitRepo(),
                ds.getGitBranch(),
                ds.getGitDownloadFileName());
    }

    private UpdateSourceStore() {
    }

    /** 读取全部更新源；列表为空时返回含默认源的单元素列表 */
    @NonNull
    public static List<UpdateSource> load(@NonNull Context context) {
        List<UpdateSource> list = UpdateSource.fromArrayJson(
                MMKV.defaultMMKV().getString(KEY_SOURCES, null));
        if (list.isEmpty()) {
            list.add(defaultSource());
        } else {
            migrateLegacyDefaultName(list);
        }
        return list;
    }

    /**
     * 老版本会把内置默认源以 name="Github" 落盘。
     * 如果某个源的其它字段正好是内置默认源的配置、名称仍是旧名字，
     * 就把名称换成新的默认名称（只改内存，下次保存时自然落盘）。
     */
    private static void migrateLegacyDefaultName(@NonNull List<UpdateSource> list) {
        for (UpdateSource s : list) {
            if (LEGACY_DEFAULT_NAME.equals(s.name)
                    && com.widget.noname.Settings.DEFAULT_GIT_USERNAME.equals(s.username)
                    && com.widget.noname.Settings.DEFAULT_GIT_REPO.equals(s.repo)
                    && com.widget.noname.Settings.DEFAULT_GIT_BRANCH.equals(s.branch)
                    && com.widget.noname.Settings.DEFAULT_GIT_DOWNLOAD_FILE_NAME.equals(s.filename)) {
                s.name = com.widget.noname.Settings.DEFAULT_GIT_CONFIG_NAME;
            }
        }
    }

    public static void save(@NonNull Context context, @NonNull List<UpdateSource> sources) {
        MMKV.defaultMMKV().putString(KEY_SOURCES, UpdateSource.toArrayJson(sources));
        // 列表的第一个就是「当前生效的更新源」。
        // 既有的下载逻辑全部读 Settings.DownloadSettings，
        // 所以这里把它同步成第一个源 —— 不用改动任何下载代码，
        // 「第一个是默认源」这件事就自动成立了。
        if (!sources.isEmpty()) {
            UpdateSource first = sources.get(0);
            com.widget.noname.Settings.DownloadSettings ds =
                    new com.widget.noname.Settings.DownloadSettings();
            ds.setGitConfigName(first.name);
            ds.setGitUserName(first.username);
            ds.setGitRepo(first.repo);
            ds.setGitBranch(first.branch);
            ds.setGitDownloadFileName(first.filename);
        }
    }

    @Nullable
    public static UpdateSource getDefault(@NonNull Context context) {
        List<UpdateSource> list = load(context);
        return list.isEmpty() ? null : list.get(0);
    }
}
