package com.widget.noname.function.functionversion.subfragment;

import static com.kongzue.dialogx.dialogs.PopTip.tip;

import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.widget.noname.TutorialFragment;
import com.widget.noname.common.util.TutorialConstant;
import com.widget.noname.function.functionversion.R;
import com.widget.noname.tutorial.Tutorial;
import com.widget.noname.function.functionversion.model.UpdateSource;
import com.widget.noname.function.functionversion.model.UpdateSourceStore;
import com.widget.noname.okhttp.DownloadStatusManager;
import com.widget.noname.theme.ThemedStyler;
import com.widget.noname.util.GitHubUtil;

import java.util.ArrayList;
import java.util.List;

/**
 * 「更新源」页：列出所有更新源，每个一张卡片。
 *
 * <p>每个源互相独立 —— 各自检测自己的更新，互不影响。
 * 检测只由用户手动点击触发（不做自动轮询）。
 */
public class UpdateSourceFragment extends TutorialFragment {

    private static final String TAG = "UpdateSourceFragment";

    @Override
    protected int getFragmentPosition() {
        return 0;
    }

    @NonNull
    @Override
    protected Tutorial buildTutorial() {
        return Tutorial
                .builder(TutorialConstant.TUTORIAL_IN_FUNCTION_VERSION_UPDATE_SOURCE_FRAGMENT,
                        com.widget.noname.function.functionlibrary.R.string
                                .tutorial_page_version_update_source)
                .message(com.widget.noname.function.functionlibrary.R.string
                        .tutorial_update_source_01)
                .message(com.widget.noname.function.functionlibrary.R.string
                        .tutorial_update_source_02)
                .build();
    }

    private final List<UpdateSource> sources = new ArrayList<>();
    private LinearLayout listContainer;

    /**
     * 已点击确定、但 DownloadService 还没真正开始的任务（例如在等通知权限弹窗）。
     * 服务开始后以 DownloadStatusManager 的任务状态为准。
     */
    private final java.util.Set<String> pendingDownloadIds =
            java.util.Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<>());

    /** 每个更新源对应一个固定的下载任务 id（按源地址区分，不同源互不影响） */
    @NonNull
    private static String downloadTaskId(@NonNull UpdateSource src) {
        return "source:" + src.toRawUrl();
    }

    /** 这个源自己是否正在下载（别的源下载不影响它） */
    private boolean isSourceDownloading(@NonNull UpdateSource src) {
        String taskId = downloadTaskId(src);
        return pendingDownloadIds.contains(taskId)
                || DownloadStatusManager.getInstance().isDownloading(taskId);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_update_source, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        listContainer = view.findViewById(R.id.update_source_list);
        ThemedStyler.applyPageTheme(view, requireContext(), false);
        view.findViewById(R.id.btn_add_update_source)
                .setOnClickListener(v -> showEditDialog(-1));
        // 监听下载任务状态：各源按自己的任务 id 独立显示 / 恢复按钮
        DownloadStatusManager.getInstance().downloadEvent.observe(getViewLifecycleOwner(),
                event -> {
                    if (event.type == DownloadStatusManager.DownloadEvent.Type.START) {
                        renderCards();
                    } else if (event.type == DownloadStatusManager.DownloadEvent.Type.SUCCESS
                            || event.type == DownloadStatusManager.DownloadEvent.Type.FAILURE) {
                        pendingDownloadIds.remove(event.downloadId);
                        renderCards();
                    }
                });
        reload();
    }

    /**
     * 检测这个源有没有更新。
     *
     * <p>每个源独立：只查这一个仓库的最新版本，结果也只写到这一个源自己身上
     * （{@link UpdateSource#setChecked} / {@link UpdateSource#setFailed}）。
     * 其它源的状态不受影响。
     */
    private void checkUpdate(UpdateSource src) {
        // 这个源自己正在下载：不允许再检测更新（按钮此时也是禁用状态，这里再兜一层）
        if (isSourceDownloading(src)) {
            return;
        }
        // 同一个源正在检测中：忽略重复点击，避免弹出多个更新对话框
        if (src.getCheckState() == UpdateSource.STATE_CHECKING) {
            return;
        }
        src.setChecking();
        renderCards();

        GitHubUtil.getLatestVersionFromGitHub(src.username, src.repo, null,
                new GitHubUtil.CallbackWrapper<GitHubUtil.GitHubRelease>() {
                    @Override
                    public void onSuccess(GitHubUtil.GitHubRelease release) {
                        String version = release == null ? null : release.tag_name;
                        if (version == null || version.isEmpty()) {
                            src.setFailed("没有拿到版本号");
                        } else {
                            src.setChecked(version);
                        }
                        if (getActivity() != null) {
                            getActivity().runOnUiThread(() -> {
                                renderCards();
                                // 这个源自己正在下载就不再弹「发现新版本」对话框；
                                // 其它源正在下载不影响它
                                if (!isSourceDownloading(src)
                                        && version != null && !version.isEmpty()) {
                                    handleRemoteVersionInfo(src, release);
                                }
                            });
                        }
                    }

                    @Override
                    public void onFailure(Exception e) {
                        Log.w(TAG, "检测更新失败: " + src.label(), e);
                        src.setFailed(e.getMessage() == null ? "网络错误" : e.getMessage());
                        if (getActivity() != null) {
                            getActivity().runOnUiThread(() -> renderCards());
                        }
                    }
                });
    }

    /**
     * 拿到远端版本后的处理：直接弹「发现新版本」对话框。
     *
     * <p>不比较本地版本 —— 下载的是压缩包，导入路径也是用户自己选的，
     * 所以只要远端有版本就直接提示。
     *
     * <p>流程：发现新版本 → 弹 MessageDialog（标题「有新版本 X 可用，是否下载？」
     * + 更新日志）→ 点确定 → 下载 zip → 交给导入流程。
     */
    private void handleRemoteVersionInfo(@NonNull UpdateSource src,
                                         @NonNull GitHubUtil.GitHubRelease release) {
        // 弹「发现新版本」对话框
        String title = getString(com.widget.noname.function.functionlibrary.R.string
                .notification_update_dialog_new_version_available, release.tag_name);
        String info = release.body == null ? "" : release.body;

        com.kongzue.dialogx.dialogs.MessageDialog dialog =
                com.kongzue.dialogx.dialogs.MessageDialog.build()
                        .setTitle(title)
                        .setMessage(info)
                        .setOkButton(android.R.string.ok, (baseDialog, view) -> {
                            goUpdate(src, release);
                            return false;
                        })
                        .setCancelButton(android.R.string.cancel);
        com.widget.noname.common.util.DialogXUtil
                .setupMarkdownForMessage(dialog);
        dialog.show();
    }

    /**
     * 读取本地版本号（当前游戏主体的 game/update.js）。
     *
     * @return 本地版本号，读不到返回 null
     */
    @Nullable

    /**
     * 点「确定」后：下载 zip，然后走导入流程。
     *
     * <p>原实现下载完不就地解压，而是 EventBus.post(UriReceivedEvent) 交给导入页。
     */
    private void goUpdate(@NonNull UpdateSource src,
                          @NonNull GitHubUtil.GitHubRelease release) {
        if (getContext() == null) {
            return;
        }
        // 这个源自己已有下载在进行：不再重复发起（不同源可以同时下载）
        if (isSourceDownloading(src)) {
            return;
        }
        // 选下载文件：源配置里的 filename 对应 release 的 asset；找不到就用 zipball
        String url = null;
        String filename = src.filename;
        if (release.assets != null && filename != null) {
            for (GitHubUtil.GitHubRelease.Asset asset : release.assets) {
                if (filename.equals(asset.name)) {
                    url = asset.browser_download_url;
                    break;
                }
            }
        }
        if (url == null) {
            url = release.zipball_url;
        }

        java.io.File cacheDir = getContext().getCacheDir();
        java.io.File downloadDir = new java.io.File(cacheDir, "download");
        if (!downloadDir.exists()) {
            downloadDir.mkdirs();
        }
        java.io.File downloadFile;
        try {
            downloadFile = java.io.File.createTempFile(
                    "dl_" + System.currentTimeMillis(), ".zip", downloadDir);
        } catch (java.io.IOException e) {
            Log.e(TAG, "创建下载文件失败", e);
            tip(getString(com.widget.noname.function.functionlibrary.R.string
                    .notification_status_download_failed)).iconError().show();
            return;
        }

        // 进入下载态：只禁用这个源的「检测更新」按钮，直到成功 / 失败回调
        final String taskId = downloadTaskId(src);
        pendingDownloadIds.add(taskId);
        renderCards();

        GitHubUtil.downloadFile(url, downloadFile,
                new GitHubUtil.DownloadFileListener() {
                    @Override
                    public void onProgress(long received, long total) {
                        // 进度条由导入流程负责显示，这里不更新每张卡片的状态
                    }

                    @Override
                    public void onSuccess(java.io.File file) {
                        if (getActivity() == null) {
                            finishDownload(taskId);
                            return;
                        }
                        getActivity().runOnUiThread(() -> {
                            finishDownload(taskId);
                            tip(com.widget.noname.function.functionlibrary.R.string
                                    .notification_status_download_complete)
                                    .iconSuccess().show();
                            // 交给导入流程（与原实现一致）
                            org.greenrobot.eventbus.EventBus.getDefault().post(
                                    new com.widget.noname.eventbus.UriReceivedEvent(
                                            android.net.Uri.fromFile(file)));
                        });
                    }

                    @Override
                    public void onFailure(Exception e) {
                        Log.e(TAG, "下载失败: " + e.getMessage());
                        if (getActivity() == null) {
                            finishDownload(taskId);
                            return;
                        }
                        getActivity().runOnUiThread(() -> {
                            finishDownload(taskId);
                            tip(getString(
                                    com.widget.noname.function.functionlibrary.R.string
                                            .notification_status_download_failed_reason,
                                    e.getMessage())).iconError().show();
                        });
                    }
                }, taskId);
    }

    /** 下载结束（成功 / 失败 / 取消）：解除该源的下载态并恢复检测按钮 */
    private void finishDownload(@NonNull String taskId) {
        pendingDownloadIds.remove(taskId);
        renderCards();
    }

    /**
     * 显示更新源编辑对话框。
     *
     * @param editIndex -1 表示新增；否则编辑这个下标的源
     */
    private void showEditDialog(int editIndex) {
        UpdateSource editing = editIndex >= 0 && editIndex < sources.size()
                ? sources.get(editIndex) : null;
        boolean isNew = editing == null;

        com.kongzue.dialogx.dialogs.MessageDialog dialog =
                com.kongzue.dialogx.dialogs.MessageDialog.build()
                        .setTitle(requireContext().getString(
                                com.widget.noname.function.functionlibrary.R.string
                                        .common_title_update_source))
                        // DialogX 的 setCustomView 只认 OnBindingView 包装，
                        // 而且它会自己 inflate 一份视图 ——
                        // 回填与读取都必须走 dialog.getDialogView()。
                        .setCustomView(new com.kongzue.dialogx.interfaces.OnBindingView<
                                com.kongzue.dialogx.dialogs.MessageDialog,
                                com.widget.noname.function.functionversion.databinding
                                        .UpdateSourceConfigDialogBinding>() {
                            @Override
                            public void onBind(com.kongzue.dialogx.dialogs.MessageDialog d,
                                               View view,
                                               com.widget.noname.function.functionversion
                                                       .databinding.UpdateSourceConfigDialogBinding
                                                       b) {
                                if (editing != null) {
                                    b.editTextConfigname.setText(editing.name);
                                    b.editTextUsername.setText(editing.username);
                                    b.editTextRepo.setText(editing.repo);
                                    b.editTextBranch.setText(editing.branch);
                                    b.editTextFilename.setText(editing.filename);
                                }
                            }
                        })
                        .setOkButton(android.R.string.ok, (d, v) -> {
                            View dv = d.getDialogView();
                            android.widget.EditText name = dv.findViewById(R.id.edit_text_configname);
                            android.widget.EditText user = dv.findViewById(R.id.edit_text_username);
                            android.widget.EditText repo = dv.findViewById(R.id.edit_text_repo);
                            android.widget.EditText branch = dv.findViewById(R.id.edit_text_branch);
                            android.widget.EditText file = dv.findViewById(R.id.edit_text_filename);

                            String n = name.getText().toString().trim();
                            String u = user.getText().toString().trim();
                            String r = repo.getText().toString().trim();
                            String b = branch.getText().toString().trim();
                            String f = file.getText().toString().trim();

                            // 五个字段都必填 —— 少一个拼不出有效的下载地址
                            if (n.isEmpty() || u.isEmpty() || r.isEmpty()
                                    || b.isEmpty() || f.isEmpty()) {
                                com.kongzue.dialogx.dialogs.PopTip.tip(requireContext()
                                        .getString(com.widget.noname.function.functionlibrary
                                                .R.string.common_source_error_fields_required))
                                        .iconError().show();
                                return true;
                            }

                            UpdateSource src = new UpdateSource(n, u, r, b, f);
                            if (isNew) {
                                sources.add(src);
                            } else {
                                sources.set(editIndex, src);
                            }
                            UpdateSourceStore.save(requireContext(), sources);
                            reload();
                            return false;
                        })
                        .setCancelButton(android.R.string.cancel);
        dialog.show();
    }

    @Override
    public void onResume() {
        super.onResume();
        reload();
    }

    private void reload() {
        if (listContainer == null || getContext() == null) {
            Log.w(TAG, "reload 跳过：listContainer=" + (listContainer == null)
                    + " context=" + (getContext() == null));
            return;
        }
        // 先把内存里已有的检测状态存下来 —— reload() 会从 MMKV 重新读列表，
        // 而检测状态是内存态、不持久化。若不保留，页面一重建（申请权限、
        // Activity 重建、切 Tab 回来）检测结果就全没了，退回「未检测」。
        java.util.Map<String, UpdateSource> prev = new java.util.HashMap<>();
        for (UpdateSource s : sources) {
            prev.put(s.toRawUrl(), s);
        }

        try {
            sources.clear();
            sources.addAll(UpdateSourceStore.load(requireContext()));
        } catch (Throwable t) {
            Log.e(TAG, "读取更新源失败", t);
            return;
        }

        // 把上次的检测状态还回去（按 URL 匹配同一个源）
        for (int i = 0; i < sources.size(); i++) {
            UpdateSource old = prev.get(sources.get(i).toRawUrl());
            if (old != null) {
                sources.set(i, old);
            }
        }

        Log.d(TAG, "reload 源数量=" + sources.size());
        renderCards();
    }

    /** 按当前 sources 重绘卡片列表（检测状态变化后也调它） */
    private void renderCards() {
        if (listContainer == null || getContext() == null) {
            return;
        }
        listContainer.removeAllViews();

        LayoutInflater inflater = LayoutInflater.from(requireContext());
        for (int i = 0; i < sources.size(); i++) {
            UpdateSource src = sources.get(i);
            View card = inflater.inflate(R.layout.item_update_source, listContainer, false);

            TextView name = card.findViewById(R.id.tv_source_name);
            TextView repo = card.findViewById(R.id.tv_source_repo);
            TextView url = card.findViewById(R.id.tv_source_url);
            TextView current = card.findViewById(R.id.tv_source_current);
            TextView checkResult = card.findViewById(R.id.tv_source_check_result);

            name.setText(src.name == null || src.name.isEmpty() ? src.label() : src.name);
            repo.setText(src.label() + "  (" + src.branch + ")");
            url.setText(src.toRawUrl());
            // 第一个是默认源
            current.setVisibility(i == 0 ? View.VISIBLE : View.GONE);

            // 检测结果 —— 每个源各看各的状态
            bindCheckResult(checkResult, src);

            final int index = i;
            View checkButton = card.findViewById(R.id.btn_source_check);
            // 只禁用正在下载 / 正在检测的这个源；其它源仍可检测、下载
            checkButton.setEnabled(!isSourceDownloading(src)
                    && src.getCheckState() != UpdateSource.STATE_CHECKING);
            checkButton.setOnClickListener(v -> checkUpdate(sources.get(index)));
            card.findViewById(R.id.btn_source_edit).setOnClickListener(v -> showEditDialog(index));
            card.findViewById(R.id.btn_source_delete).setOnClickListener(v -> {
                if (sources.size() <= 1) {
                    // 至少留一个源，否则更新功能无法使用
                    return;
                }
                sources.remove(index);
                UpdateSourceStore.save(requireContext(), sources);
                reload();
            });

            listContainer.addView(card);
        }
    }

    private void bindCheckResult(@NonNull TextView tv, @NonNull UpdateSource src) {
        // 这个源正在下载：显示「正在下载」，覆盖检测结果
        if (isSourceDownloading(src)) {
            tv.setText(com.widget.noname.function.functionlibrary.R.string
                    .notification_progress_downloading);
            return;
        }
        int state = src.getCheckState();
        if (state == UpdateSource.STATE_CHECKING) {
            tv.setText(com.widget.noname.function.functionlibrary.R.string.update_source_checking);
        } else if (state == UpdateSource.STATE_OK) {
            tv.setText(getString(com.widget.noname.function.functionlibrary.R.string
                    .update_source_latest_version, src.getLatestVersion()));
        } else if (state == UpdateSource.STATE_FAILED) {
            String msg = src.getErrorMessage();
            tv.setText(getString(com.widget.noname.function.functionlibrary.R.string
                    .update_source_check_failed) + ": " + (msg == null ? "" : msg));
        } else {
            tv.setText(com.widget.noname.function.functionlibrary.R.string.update_source_state_idle);
        }
    }
}
