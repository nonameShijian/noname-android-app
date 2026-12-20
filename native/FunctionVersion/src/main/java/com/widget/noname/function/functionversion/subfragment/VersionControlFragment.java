package com.widget.noname.function.functionversion.subfragment;

import static android.content.Context.MODE_PRIVATE;
import static com.kongzue.dialogx.dialogs.PopTip.tip;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AnimationUtils;
import android.widget.Button;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.FileProvider;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.kongzue.dialogx.DialogX;
import com.kongzue.dialogx.dialogs.MessageDialog;
import com.kongzue.dialogx.dialogs.WaitDialog;
import com.kongzue.dialogx.util.DialogListBuilder;
import com.permissionx.guolindev.PermissionX;
import com.tencent.mmkv.MMKV;
import com.widget.noname.MyApplication;
import com.widget.noname.Settings;
import com.widget.noname.TutorialFragment;
import com.widget.noname.function.functionversion.R;
import com.widget.noname.function.functionversion.adapter.VersionListRecyclerAdapter;
import com.widget.noname.common.util.FileConstant;
import com.widget.noname.common.util.NonameCompatLauncher;
import com.widget.noname.common.util.TutorialConstant;
import com.widget.noname.tutorial.Tutorial;
import com.widget.noname.function.functionlibrary.data.VersionData;
import com.widget.noname.eventbus.MsgVersionControl;
import com.widget.noname.function.functionlibrary.listener.VersionControlItemListener;
import com.widget.noname.common.util.ApkUtil;
import com.widget.noname.common.util.FileUtil;
import com.widget.noname.common.util.JavaPathUtil;

import org.greenrobot.eventbus.EventBus;
import org.greenrobot.eventbus.Subscribe;
import org.greenrobot.eventbus.ThreadMode;

import java.io.File;
import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.List;

import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Observable;
import io.reactivex.rxjava3.schedulers.Schedulers;

public class VersionControlFragment extends TutorialFragment implements View.OnClickListener, VersionControlItemListener {
    private static final String TAG = "VersionControlFragment";

    private final DateFormat dateTimeFormat = SimpleDateFormat.getDateTimeInstance();

    private RecyclerView versionListView = null;
    private VersionListRecyclerAdapter adapter = null;
    private TextView loadingText = null;
    private TextView emptyView = null;

    protected int getFragmentPosition() {
        return 1;
    }

    @NonNull
    @Override
    protected Tutorial buildTutorial() {
        return Tutorial
                .builder(TutorialConstant.TUTORIAL_IN_FUNCTION_VERSION_VERSION_CONTROL_FRAGMENT,
                        com.widget.noname.function.functionlibrary.R.string.tutorial_page_version_control)
                .message(com.widget.noname.function.functionlibrary.R.string.tutorial_version_control_01)
                .message(com.widget.noname.function.functionlibrary.R.string.tutorial_version_control_02)
                .message(com.widget.noname.function.functionlibrary.R.string.tutorial_version_control_03)
                .build();
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_version_control, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        // 整页套主题：本页原本完全没有主题化，换深色主题时会是一整块白底
        com.widget.noname.theme.ThemedStyler.applyPageTheme(view, requireContext(), false);

        Button startButton = view.findViewById(R.id.import_game_button);
        startButton.setTypeface(MyApplication.getTypeface());
        startButton.setOnClickListener(this);

        loadingText = view.findViewById(R.id.loading_text);
        emptyView = view.findViewById(R.id.empty_view);
        emptyView.setTypeface(MyApplication.getTypeface());
        loadingText.setTypeface(MyApplication.getTypeface());


        versionListView = view.findViewById(R.id.version_list_recycler);
        adapter = new VersionListRecyclerAdapter(getContext());
        adapter.setItemClickListener(this);
        LinearLayoutManager mLinearLayoutManager = new LinearLayoutManager(getContext(), LinearLayoutManager.VERTICAL, false);
        versionListView.setLayoutManager(mLinearLayoutManager);
        versionListView.setLayoutAnimation(AnimationUtils.loadLayoutAnimation(getContext(), R.anim.versioin_list_anim));
        versionListView.setAdapter(adapter);
        String json = MMKV.defaultMMKV().decodeString(FileConstant.VERSION_LIST_KEY);
        JSONArray array = JSON.parseArray(json);

        if (array != null) {
            List<VersionData> lists = array.toJavaList(VersionData.class);
            // 缓存里的版本行可能是旧版本写下的（例如当时还没读出 update.js），
            // 这里按当前主体重新读一次再落盘，避免必须手动刷新才显示版本
            refreshVersionLines(lists, MMKV.defaultMMKV().getString(FileConstant.GAME_PATH_KEY, null));
            adapter.replaceList(lists);
            // 用缓存填充后按实际内容决定显示「暂无游戏主体」还是列表。
            // 原来这里只把 loading 隐藏掉，emptyView 从没被设置过 ——
            // 缓存里是空列表时界面会一片空白，既没列表也没提示。
            showLoading(false);
            showEmpty(lists.isEmpty());
        } else {
            onClick(startButton);
        }
    }

    /**
     * 在「正在加载」与「暂无数据」两种提示之间切换。
     *
     * <p>两个提示在布局里是重叠在同一位置的，必须互斥，否则会同时显示。
     * 之前只有 loading 被显式控制，empty 只在扫盘完成时设过一次，
     * 于是第二次刷新时 loading 被打开而 empty 还留着，两个文本叠在一起。
     */
    /**
     * 这个目录是不是「无名杀本体」。
     *
     * <p>判据与 {@code FileUtil.checkIfGamePath} 里的本体分支一致：
     * 目录下有 {@code game/game.js}。
     */
    private static boolean isNonameBody(@NonNull java.io.File dir) {
        java.io.File gameDir = new java.io.File(dir, "game");
        return gameDir.isDirectory() && new java.io.File(gameDir, "game.js").isFile();
    }

    /**
     * 读无名杀本体的资源版本。
     *
     * <p>版本号来自 {@code window.noname_update.version}，它是游戏本体在
     * WebView 里加载出来的；数据在 WebView 中，只能对当前运行的主体读到，
     * 所以调用方只对「当前主体」调用。
     *
     * <p>这里退一步从文件读：{@code game/package.json} 或
     * {@code game/game.js} 里出现的 {@code version} 字段作为兜底。
     * 读不到返回 null（卡片就不显示这一行）。
     */
    @Nullable
    private static String readNonameVersion(@NonNull java.io.File dir) {
        java.io.File gameDir = new java.io.File(dir, "game");
        // 无名杀本体真正的版本号在 game/update.js：
        // window.noname_update = { version: "1.11.6.2", ... }
        String v = readVersionFromJs(new java.io.File(gameDir, "update.js"));
        if (v != null) {
            return v;
        }
        // 兼容带 package.json 的项目
        try {
            java.io.File pkg = new java.io.File(gameDir, "package.json");
            if (pkg.isFile()) {
                String json = new String(java.nio.file.Files.readAllBytes(pkg.toPath()),
                        java.nio.charset.StandardCharsets.UTF_8);
                java.util.regex.Matcher m = java.util.regex.Pattern
                        .compile("\"version\"\\s*:\\s*\"([^\"]+)\"").matcher(json);
                if (m.find()) {
                    return m.group(1);
                }
            }
        } catch (Throwable ignored) {
        }
        // 最后再试 game.js 里的 version 字段
        return readVersionFromJs(new java.io.File(gameDir, "game.js"));
    }

    @Nullable
    private static String readVersionFromJs(@NonNull java.io.File file) {
        try {
            if (!file.isFile()) {
                return null;
            }
            String content = new String(java.nio.file.Files.readAllBytes(file.toPath()),
                    java.nio.charset.StandardCharsets.UTF_8);
            java.util.regex.Matcher m = java.util.regex.Pattern
                    .compile("(?:^|[^A-Za-z0-9_])version\\s*:\\s*[\"']([^\"']+)[\"']")
                    .matcher(content);
            if (m.find()) {
                return m.group(1);
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /**
     * 重新计算每张卡片的版本行：只有「当前主体」且是「无名杀本体」才显示版本，
     * 其它卡片清空（避免切换主体后旧版本号还留在别的卡片上）。
     */
    private static void refreshVersionLines(@NonNull List<VersionData> list,
                                            @Nullable String currentPath) {
        for (VersionData item : list) {
            java.io.File dir = new java.io.File(item.getPath());
            if (currentPath != null && currentPath.equals(item.getPath())
                    && isNonameBody(dir)) {
                item.setVersion(readNonameVersion(dir));
            } else {
                item.setVersion(null);
            }
        }
    }


    private void showLoading(boolean loading) {
        if (loadingText != null) {
            loadingText.setVisibility(loading ? View.VISIBLE : View.GONE);
        }
        // 进入加载状态时先收起空提示，等扫盘结果回来再按实际情况决定
        if (loading) {
            showEmpty(false);
        }
    }

    private void showEmpty(boolean empty) {
        if (emptyView != null) {
            emptyView.setVisibility(empty ? View.VISIBLE : View.GONE);
        }
    }

    private void findAllGameFileInRootView(boolean includeSd) {
        MyApplication.getThreadPool().execute(() -> {
            File root = JavaPathUtil.getAppRoot(getContext());
            List<File> list = new ArrayList<>(FileUtil.findGameInPath(root));
            // 包括documents/noname目录，高版本安卓不支持使用File读取
            if (includeSd) {
                File sd = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS);

                if (sd != null) {
                    File noname = new File(sd.getAbsoluteFile() + "/noname");

                    if (!noname.exists()) {
                        noname.mkdirs();
                    }
                    list.addAll(FileUtil.findGameInPath(noname));
                }
            }

        List<VersionData> verList = new ArrayList<>();
        String currentGamePath = com.tencent.mmkv.MMKV.defaultMMKV()
                .getString(com.widget.noname.common.util.FileConstant.GAME_PATH_KEY, null);

            for (int i = 0; i < list.size(); i++) {
                File file = list.get(i);
                VersionData data = new VersionData();
                data.setDate(dateTimeFormat.format(file.lastModified()));
                data.setName(file.getName());
                data.setPath(file.getPath());
            // 资源大小：和原资源页显示「资源大小」用的是同一算法
            data.setSize(FileUtil.getFileSize(file));
            // 资源版本：只有「无名杀本体」且是「当前主体」时才显示。
            // 版本号来自 window.noname_update.version，由游戏自己在 WebView 里加载，
            // 数据隔离在 WebView 中，所以只能对当前运行的那个主体读到。
            if (file.getPath().equals(currentGamePath) && isNonameBody(file)) {
                data.setVersion(readNonameVersion(file));
            }
                verList.add(data);
            }

            versionListView.post(() -> {
                adapter.replaceList(verList);
                showLoading(false);
                // 没有找到任何游戏主体时给出提示，避免页面一片空白
                showEmpty(verList.isEmpty());
            });
        });
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onExtraZipFile(MsgVersionControl msg) {
        if (msg.getMsgType() == MsgVersionControl.MSG_TYPE_UPDATE_LIST) {
            updateVersionList();
        } else if (msg.getMsgType() == MsgVersionControl.MSG_TYPE_CHANGE_ASSET_FINISH) {
            Settings.askForRestart(getContext());
        }
    }

    @Override
    public void onStop() {
        super.onStop();
        EventBus.getDefault().unregister(this);
    }

    public void updateVersionList() {
        PermissionX.init(this)
                .permissions(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
                .request((allGranted, grantedList, deniedList) -> findAllGameFileInRootView(allGranted));
    }

    @Override
    public void onStart() {
        super.onStart();

        EventBus.getDefault().register(this);
    }

    @Override
    public void onClick(View v) {
        if (v.getId() == R.id.import_game_button) {
            // showLoading(true) 会同时收起「暂无游戏主体」，
            // 避免两个提示叠在一起
            showLoading(true);
            adapter.clearAll();
            updateVersionList();
        }
    }

    @SuppressLint("NotifyDataSetChanged")
    @Override
    public void onSetPathItemClick(VersionData data) {
        MMKV.defaultMMKV().putString(FileConstant.GAME_PATH_KEY, data.getPath());
        adapter.setCurrentPath(data.getPath());
        data.setSelected(true);
        // 切换主体后立即刷新版本行并写回缓存，不用等下一次扫盘 / 重启
        refreshVersionLines(adapter.getItems(), data.getPath());
        adapter.saveList();
        adapter.notifyDataSetChanged();

        // MSG_TYPE_CHANGE_ASSET_FINISH触发重启询问
        MsgVersionControl msg = new MsgVersionControl();
        msg.setMsgType(MsgVersionControl.MSG_TYPE_CHANGE_ASSET_FINISH);
        EventBus.getDefault().post(msg);
    }

    @Override
    public void onItemOpen(VersionData data) {
        if (ApkUtil.isAppInstalled(getContext(), "bin.mt.plus")) {
            try {
                Intent intent = new Intent(Intent.ACTION_VIEW);
                intent.setPackage("bin.mt.plus");
                // 使用 FileProvider 转换 URI
                File file = new File(data.getPath());
                Uri uri = FileProvider.getUriForFile(getContext(), getContext().getPackageName() + ".fileprovider", file);
                intent.setData(uri);
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                startActivity(intent);
                getActivity().overridePendingTransition(
                        android.R.anim.fade_in,    // 新 Activity 进入动画
                        android.R.anim.fade_out    // 当前 Activity 退出动画
                );
            } catch (Exception e) {
                tip(getString(com.widget.noname.function.functionlibrary.R.string.common_error_cannot_open_file, e.getMessage()));
                e.printStackTrace();
            }
        }
        else {
            tip(com.widget.noname.function.functionlibrary.R.string.common_error_not_install_mt);
        }
    }

    @SuppressLint("CheckResult")
    @Override
    public void onItemDelete(VersionData data) {
        WaitDialog.show("Please Wait!");
        Context context = this.getContext();
        Observable.create(emitter -> {
            try {
                File file = new File(data.getPath());
                File WebViewDataDir = new File(context.getDataDir(), "app_webview_" + data.getName());
                File WebViewCacheDir = new File(context.getCacheDir(), "app_webview_" + data.getName());
                delete(file);
                delete(WebViewDataDir);
                delete(WebViewCacheDir);
                emitter.onNext(true);
            } catch (Exception e) {
                emitter.onError(e);
            }
        }).subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(obj -> {
                    tip(com.widget.noname.function.functionlibrary.R.string.common_status_delete_success).iconSuccess().show();
                    String path = new File(data.getPath()).getAbsolutePath();

                    // 目录没了，对应的「是不是无名杀本体」标识也一起清掉，
                    // 否则以后在同一路径重新放东西时会被这个旧标识误导。
                    NonameCompatLauncher.clearIsNonameRoot(path);

                    if (path.equals(MMKV.defaultMMKV().getString(FileConstant.GAME_PATH_KEY, null))) {
                        MMKV.defaultMMKV().putString(FileConstant.GAME_PATH_KEY, null);
                    }

                    updateVersionList();
                    WaitDialog.dismiss();
                }, throwable -> {
                    tip(com.widget.noname.function.functionlibrary.R.string.common_error_delete_failed).iconError().show();
                    WaitDialog.dismiss();
                    throwable.printStackTrace();
                });
    }

    public void delete(File file) {
        if (!file.exists()) return;

        if (!file.isFile() && file.list() != null) {
            File[] files = file.listFiles();

            if (files != null) {
                for (File a : files) {
                    delete(a);
                }
            }
        }

        file.delete();
        Log.e(TAG, "删除了" + file.getName());
    }
}
