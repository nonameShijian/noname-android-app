package com.widget.noname.function.functionversion.subfragment;

import static android.content.Context.MODE_PRIVATE;
import static com.kongzue.dialogx.dialogs.PopTip.tip;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.AppCompatButton;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.alibaba.fastjson.JSONException;
import com.alibaba.fastjson.JSONObject;
import com.kongzue.dialogx.DialogX;
import com.kongzue.dialogx.dialogs.MessageDialog;
import com.kongzue.dialogx.dialogs.PopMenu;
import com.kongzue.dialogx.interfaces.OnMenuItemClickListener;
import com.kongzue.dialogx.style.MaterialStyle;
import com.kongzue.dialogx.util.DialogListBuilder;
import com.tencent.mmkv.MMKV;
import com.widget.noname.MyApplication;
import com.widget.noname.Settings;
import com.widget.noname.TutorialFragment;
import com.widget.noname.common.util.TutorialConstant;
import com.widget.noname.function.functionlibrary.bridge.OnJsBridgeCallback;
import com.widget.noname.common.util.FileConstant;
import com.widget.noname.function.functionlibrary.data.ExtensionInfo;
import com.widget.noname.eventbus.UpdateExtListEvent;
import com.widget.noname.function.functionversion.R;
import com.widget.noname.function.functionversion.adapter.ExtensionListAdapter;
import com.widget.noname.function.functionversion.dialog.ExtensionDetailDialog;
import com.widget.noname.tutorial.Tutorial;

import org.greenrobot.eventbus.EventBus;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ExtManageFragment extends TutorialFragment {
    private static final String TAG = "ExtManageFragment";
    private ExtensionListAdapter adapter;
    public List<ExtensionInfo> extensionList = new ArrayList<>();
    private OnJsBridgeCallback bridgeCallback;
    private TextView noExtensionsText = null;

    // 忽略的扩展列表
    private static final List<String> IGNORED_EXTENSIONS = Arrays.asList(new String[] {
            "boss", "cardpile", "coin"
    });

    protected int getFragmentPosition() {
        return 2;
    }

    @NonNull
    @Override
    protected Tutorial buildTutorial() {
        return Tutorial
                .builder(TutorialConstant.TUTORIAL_IN_FUNCTION_VERSION_VERSION_EXT_MANAGE_FRAGMENT,
                        com.widget.noname.function.functionlibrary.R.string.tutorial_page_version_ext_manage)
                .message(com.widget.noname.function.functionlibrary.R.string.tutorial_version_ext_manage_01)
                .message(com.widget.noname.function.functionlibrary.R.string.tutorial_version_ext_manage_02)
                .build();
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_extension_manage, container, false);
        setHasOptionsMenu(true);
        return view;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        // 整页套主题：本页原本完全没有主题化，换深色主题时会是一整块白底
        com.widget.noname.theme.ThemedStyler.applyPageTheme(view, requireContext(), false);

        noExtensionsText = view.findViewById(R.id.no_extensions);
        noExtensionsText.setTypeface(MyApplication.getTypeface());
        noExtensionsText.setVisibility(View.GONE);

        // 设置排序按钮
        AppCompatButton btnSort = view.findViewById(R.id.btn_sort);
        btnSort.setOnClickListener(this::showSortMenu);

        RecyclerView recyclerView = view.findViewById(R.id.extension_recycler_view);
        recyclerView.setLayoutManager(new LinearLayoutManager(getContext()));

        adapter = new ExtensionListAdapter(getContext());
        adapter.setActionListener(new ExtensionListAdapter.OnExtensionActionListener() {
            @Override
            public void onToggleEnable(ExtensionInfo extension, boolean enable) {
                Log.e(TAG, "toggle enable: " + extension.getName() + " " + enable);
                extension.setEnabled(enable);
                if (bridgeCallback != null) {
                    if (enable) {
                        bridgeCallback.onExtensionEnable(extension.getName());
                    } else {
                        bridgeCallback.onExtensionDisable(extension.getName());
                    }
                }
            }

            @Override
            public void onRemove(ExtensionInfo extension) {
                if (bridgeCallback != null) {
                    MessageDialog.build()
                            .setTitle(com.widget.noname.function.functionlibrary.R.string.common_confirm_delete)
                            .setMessage(getString(com.widget.noname.function.functionlibrary.R.string.common_extension_dialog_confirm_delete, extension.getName()))
                            .setOkButton(android.R.string.ok, (baseDialog, view) -> {
                                String gameRootPath = MMKV.defaultMMKV().getString(FileConstant.GAME_PATH_KEY, null);
                                if (gameRootPath != null) {
                                    File extensionDir = new File(new File(gameRootPath, "extension"), extension.getName());
                                    boolean deleted = deleteDirectory(extensionDir);
                                    if (!deleted && extensionDir.exists()) {
                                        // 目录没删掉就别假装成功了：磁盘上还在，
                                        // 下次刷新列表它又会出现，用户会以为删除没生效。
                                        Log.e(TAG, "删除扩展目录失败: " + extensionDir);
                                        tip(com.widget.noname.function.functionlibrary.R.string.common_error_delete_failed)
                                                .iconError().show();
                                        return false;
                                    }
                                }
                                if (bridgeCallback != null) {
                                    bridgeCallback.onExtensionRemove(extension.getName());
                                }
                                // 重新扫描磁盘重建列表，而不是只从内存里移除这一项：
                                // 这样列表和磁盘一定一致，也不会因为对象引用对不上而漏删。
                                updateExtensionList();
                                return false;
                            })
                            .setCancelButton(android.R.string.cancel)
                            .show();
                }
            }

        });

        recyclerView.setAdapter(adapter);

        // 添加点击事件打开详情页
        adapter.setOnItemClickListener(extension -> {
            ExtensionDetailDialog.show(extension, bridgeCallback);
        });
    }

    public void setBridgeCallback(OnJsBridgeCallback callback) {
        this.bridgeCallback = callback;
    }

    /**
     * 重新扫描游戏目录下的扩展。
     * 注意：这里必须重建整个列表，因此要先把每个扩展已经同步过来的开关状态记下来，
     * 否则新建的 ExtensionInfo 默认 enabled = false，列表会显示成「全部关闭」，
     * 再叠加 Adapter 在 onBindViewHolder 里 setChecked(false) 触发的回调，
     * 就会把「关闭」真的写进数据库。详见 {@link ExtensionListAdapter} 中的状态防抖说明。
     */
    public void updateExtensionList() {
        String gameRootPath = MMKV.defaultMMKV().getString(FileConstant.GAME_PATH_KEY, null);
        if (gameRootPath == null) {
            // 还没有设置游戏主体：清空列表并给出空提示，避免页面一片空白
            extensionList.clear();
            adapter.setExtensionList(extensionList);
            updateEmptyView();
            return;
        }
        File extensionsDir = new File(gameRootPath, "extension");
        if (extensionsDir.exists() && extensionsDir.isDirectory()) {
            // 先备份旧列表中已经确定过的开关状态，重建后再按名字还原
            Map<String, Boolean> previousStates = new HashMap<>();
            for (ExtensionInfo old : extensionList) {
                if (old.isStateKnown()) {
                    previousStates.put(old.getName(), old.isEnabled());
                }
            }

            extensionList.clear();
            String[] extensions = extensionsDir.list();
            if (extensions == null) {
                extensionList.clear();
                adapter.setExtensionList(extensionList);
                updateEmptyView();
                return;
            }
            for (String ext : extensions) {
                if (IGNORED_EXTENSIONS.contains(ext)) {
                    continue;
                }
                File extDir = new File(extensionsDir, ext);
                if (extDir.exists() && extDir.isDirectory()) {
                    File infoFile = new File(extDir, "info.json");
                    File extensionFile = new File(extDir, "extension.js");
                    File extensionTsFile = new File(extDir, "extension.ts");
                    if (infoFile.exists()) {
                        try {
                            String infoJson = readFileToString(infoFile);
                            addExtensionInfo(ext, infoJson);
                        } catch (IOException e) {
                            Log.e(TAG, "读取 info.json 文件失败：" + e.getMessage());
                        }
                    }
                    else if (extensionFile.exists() || extensionTsFile.exists()) {
                        ExtensionInfo info = new ExtensionInfo();
                        info.setName(ext);
                        info.setIntro(getString(com.widget.noname.function.functionlibrary.R.string.common_extension_error_no_info_json));
                        info.setAuthor("null");
                        info.setDiskURL("null");
                        info.setForumURL("null");
                        info.setVersion("null");
                        extensionList.add(info);
                    }
                }
            }

            // 还原状态；没有历史记录的保持「未知」，等待 WebView 回报真实状态
            List<String> needQuery = new ArrayList<>();
            for (ExtensionInfo info : extensionList) {
                Boolean known = previousStates.get(info.getName());
                if (known != null) {
                    info.setEnabled(known);
                    info.setStateKnown(true);
                }
                else {
                    info.setEnabled(false);
                    info.setStateKnown(false);
                    needQuery.add(info.getName());
                }
            }

            applySortType(Settings.getExtensionSortType());
            adapter.setExtensionList(extensionList);

            // 列表重建会把「还没同步过状态」的项显示成关闭。
            // 导入扩展后回到本页面就会走到这里 —— 若不主动补查，
            // 原本开着的扩展会一直显示成关闭，看起来像是被自动关掉了。
            // 这里对未知项逐个向 WebView 查询真实状态。
            if (!needQuery.isEmpty() && bridgeCallback != null) {
                for (String name : needQuery) {
                    bridgeCallback.onExtensionStateQuery(name);
                }
            }
        }
        else {
            extensionList.clear();
        }
        updateEmptyView();
        EventBus.getDefault().post(new UpdateExtListEvent("获取扩展列表"));
    }

    /**
     * 按当前列表是否为空切换空状态提示的显示。
     *
     * <p>列表为空时页面会什么都没有，这里统一给出提示；样式与加载提示一致。
     */
    private void updateEmptyView() {
        if (noExtensionsText == null) {
            return;
        }
        noExtensionsText.setVisibility(extensionList.isEmpty() ? View.VISIBLE : View.GONE);
    }

    // 排序方法
    private void sortExtensionsByName() {
        extensionList.sort(Comparator.comparing(ExtensionInfo::getName));
    }

    private void sortByAuthor() {
        extensionList.sort(Comparator.comparing(ExtensionInfo::getAuthor));
    }

    private void sortByVersion() {
        extensionList.sort(Comparator.comparing(ExtensionInfo::getVersion));
    }

    // 应用排序类型
    private void applySortType(Settings.ExtensionSortType sortType) {
        switch (sortType) {
            case BY_NAME:
                sortExtensionsByName();
                break;
            case BY_AUTHOR:
                sortByAuthor();
                break;
            case BY_VERSION:
                sortByVersion();
                break;
        }
    }

    // 显示排序菜单
    private void showSortMenu(View anchor) {
        PopMenu.show(anchor, new String[]{
                        getContext().getString(com.widget.noname.function.functionlibrary.R.string.common_sort_by_name),
                        getContext().getString(com.widget.noname.function.functionlibrary.R.string.common_sort_by_author),
                        getContext().getString(com.widget.noname.function.functionlibrary.R.string.common_sort_by_version)
                })
                // .setStyle(MaterialStyle.style())
                .setOverlayBaseView(false)
                .setOnMenuItemClickListener(new OnMenuItemClickListener<PopMenu>() {
                    @Override
                    public boolean onClick(PopMenu dialog, CharSequence text, int index) {
                        Settings.ExtensionSortType newSortType;
                        switch (index) {
                            case 0:
                                newSortType = Settings.ExtensionSortType.BY_NAME;
                                sortExtensionsByName();
                                break;
                            case 1:
                                newSortType = Settings.ExtensionSortType.BY_AUTHOR;
                                sortByAuthor();
                                break;
                            case 2:
                                newSortType = Settings.ExtensionSortType.BY_VERSION;
                                sortByVersion();
                                break;
                            default:
                                newSortType = Settings.ExtensionSortType.BY_NAME;
                                break;
                        }
                        // 保存排序设置
                        Settings.setExtensionSortType(newSortType);
                        adapter.setExtensionList(extensionList);
                        return false;
                    }
                })
                .onShow(dialog -> {
                    if (Settings.getDialogTheme().equals("com.kongzue.dialogx.style.MIUIStyle")) {
                        dialog.setWidth(650);
                    }
                });
    }

    public void addExtensionInfo(String extName, String infoJson) {
        Log.d(TAG, "addExtensionInfo: " + extName);
        ExtensionInfo info = new ExtensionInfo();
        try {
            JSONObject jsonObject = JSONObject.parseObject(infoJson);
            if (jsonObject.getString("name") != null) {
                info.setName(jsonObject.getString("name"));
            }
            else {
                info.setName(extName);
            }
            info.setIntro(jsonObject.getString("intro"));
            info.setAuthor(jsonObject.getString("author"));
            info.setDiskURL(jsonObject.getString("diskURL"));
            info.setForumURL(jsonObject.getString("forumURL"));
            info.setVersion(jsonObject.getString("version"));

        } catch (JSONException e) {
            e.printStackTrace();

            info.setName(extName);
            info.setIntro(getString(com.widget.noname.function.functionlibrary.R.string.common_extension_error_no_info_json));
            info.setAuthor("null");
            info.setDiskURL("null");
            info.setForumURL("null");
            info.setVersion("null");
        }

        extensionList.add(info);
    }

    public void changeExtensionInfo(ExtensionInfo info, String extName, String infoJson) {
        Log.d(TAG, "changeExtensionInfo: " + extName);
        try {
            JSONObject jsonObject = JSONObject.parseObject(infoJson);
            if (jsonObject.getString("name") != null) {
                info.setName(jsonObject.getString("name"));
            }
            else {
                info.setName(extName);
            }
            info.setIntro(jsonObject.getString("intro"));
            info.setAuthor(jsonObject.getString("author"));
            info.setDiskURL(jsonObject.getString("diskURL"));
            info.setForumURL(jsonObject.getString("forumURL"));
            info.setVersion(jsonObject.getString("version"));

        } catch (JSONException e) {
            e.printStackTrace();

            info.setName(extName);
            info.setIntro(getString(com.widget.noname.function.functionlibrary.R.string.common_extension_error_no_info_json));
            info.setAuthor("null");
            info.setDiskURL("null");
            info.setForumURL("null");
            info.setVersion("null");
        }
    }

    public void updateExtensionState(String extName, boolean enabled) {
        if (getActivity() == null) {
            return;
        }
        getActivity().runOnUiThread(() -> {
            for (ExtensionInfo info : extensionList) {
                if (info.getName().equals(extName)) {
                    info.setEnabled(enabled);
                    info.setStateKnown(true);
                    adapter.setExtensionList(extensionList);
                    break;
                }
            }
        });
    }

    private String readFileToString(File file) throws IOException {
        StringBuilder content = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
            String line;
            while ((line = reader.readLine()) != null) {
                content.append(line);
            }
        }
        return content.toString();
    }

    private boolean deleteDirectory(File dir) {
        if (dir.isDirectory()) {
            String[] children = dir.list();
            if (children != null) {
                for (String child : children) {
                    boolean success = deleteDirectory(new File(dir, child));
                    if (!success) {
                        return false;
                    }
                }
            }
        }
        return dir.delete();
    }

    @Override
    public void onResume() {
        super.onResume();
        String gameRootPath = MMKV.defaultMMKV().getString(FileConstant.GAME_PATH_KEY, null);
        if (gameRootPath == null) {
            tip(com.widget.noname.function.functionlibrary.R.string.gamemain_error_not_set).iconError().show();
        }
        else {
            updateExtensionList();
        }
    }
}

