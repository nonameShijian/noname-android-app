package com.widget.noname.function.functionimport.subfragment;

import static android.content.Context.MODE_PRIVATE;
import static com.kongzue.dialogx.dialogs.PopTip.tip;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import androidx.annotation.Nullable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;

import com.alibaba.fastjson.JSON;
import com.kongzue.dialogx.DialogX;
import com.kongzue.dialogx.dialogs.CustomDialog;
import com.kongzue.dialogx.dialogs.GuideDialog;
import com.kongzue.dialogx.dialogs.MessageDialog;
import com.kongzue.dialogx.util.DialogListBuilder;
import com.widget.noname.File;
import com.kongzue.filedialog.FileDialog;
import com.kongzue.filedialog.interfaces.FileSelectCallBack;
import com.tencent.mmkv.MMKV;
import com.widget.noname.Settings;
import androidx.annotation.NonNull;

import com.widget.noname.TutorialFragment;
import com.widget.noname.common.util.FileConstant;
import com.widget.noname.common.util.TutorialConstant;
import com.widget.noname.tutorial.Tutorial;
import com.widget.noname.common.util.DialogXUtil;
import com.widget.noname.common.util.StorageHelper;
import com.widget.noname.function.functionimport.event.DirectoryAddedEvent;
import com.widget.noname.function.functionimport.R;

import org.greenrobot.eventbus.EventBus;

import java.util.ArrayList;
import java.util.List;

public class ManualDirectorySelectFragment extends TutorialFragment {
    private static final String TAG = "ManualDirectorySelectFragment";
    private static final int REQUEST_CODE_OPEN_DOCUMENT_TREE = 1003;
    private EditText tabNameEditText;
    private Button selectDirectoryButton;
    private Button selectSAFDirectoryButton;
    private Button saveButton;
    private String selectedDirectoryPath;
    private Uri selectedDirectoryUri;
    private LinearLayout selectDirectoryLayout;

    protected int getFragmentPosition() {
        return 1;
    };

    @NonNull
    @Override
    protected Tutorial buildTutorial() {
        return Tutorial
                .builder(TutorialConstant.TUTORIAL_IN_FUNCTION_IMPORT_MANUAL_DIRECTORY_SELECT_FRAGMENT,
                        com.widget.noname.function.functionlibrary.R.string.tutorial_page_import_manual_dir)
                .message(com.widget.noname.function.functionlibrary.R.string.tutorial_import_manual_dir_01)
                .guide(tabNameEditText)
                .message(com.widget.noname.function.functionlibrary.R.string.tutorial_import_manual_dir_02)
                .guide(selectDirectoryLayout)
                .message(com.widget.noname.function.functionlibrary.R.string.tutorial_import_manual_dir_03)
                .guide(saveButton)
                .message(com.widget.noname.function.functionlibrary.R.string.tutorial_import_manual_dir_04)
                .build();
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.sub_fragment_manual_directory_select, container, false);

        initViews(view);
        setupListeners();

        return view;
    }

    private void initViews(View view) {
        tabNameEditText = view.findViewById(R.id.tab_name_edit_text);
        selectSAFDirectoryButton = view.findViewById(R.id.select_saf_directory_button);
        selectDirectoryButton = view.findViewById(R.id.select_directory_button);
        saveButton = view.findViewById(R.id.save_button);
        selectDirectoryLayout = view.findViewById(R.id.select_directory_layout);
    }

    private void setupListeners() {
        selectSAFDirectoryButton.setOnClickListener(v -> selectSAFDirectory());

        // 选择目录按钮
        selectDirectoryButton.setOnClickListener(v -> selectDirectory());

        // 保存按钮
        saveButton.setOnClickListener(v -> saveDirectory());
    }

    private void selectSAFDirectory() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        startActivityForResult(intent, REQUEST_CODE_OPEN_DOCUMENT_TREE);
    }

    private void selectDirectory() {
        FileDialog.build()
                .setMaxSelectionNumber(1)
                .setTitle(getString(com.widget.noname.function.functionlibrary.R.string.import_action_select_directory))
                .setShowFileDate(true)
                .selectFolder(new FileSelectCallBack() {
                    public void onSelect(File file, String filePath) {
                        tip(getString(com.widget.noname.function.functionlibrary.R.string.import_status_directory_selected) + ": " + filePath).iconSuccess().show();
                        selectedDirectoryUri = Uri.fromFile(file);
                        selectedDirectoryPath = filePath;
                        selectDirectoryButton.setText(com.widget.noname.function.functionlibrary.R.string.import_status_directory_selected);
                        Log.e(TAG, "getScheme: " + selectedDirectoryUri.getScheme());
                    }
                });
    }

    @Override
    public void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == REQUEST_CODE_OPEN_DOCUMENT_TREE && resultCode == Activity.RESULT_OK) {
            if (data != null && data.getData() != null) {
                selectedDirectoryUri = data.getData();
                selectedDirectoryPath = selectedDirectoryUri.toString();
                selectDirectoryButton.setText(com.widget.noname.function.functionlibrary.R.string.import_status_directory_selected);
            }
        }
    }

    private void saveDirectory() {
        if (!Settings.hasAgreedToPrivacyPolicy()) {
            tip(com.widget.noname.function.functionlibrary.R.string.permission_require_privacy_agreement).iconError().show();
            return;
        }
        String tabName = tabNameEditText.getText().toString().trim();
        if (tabName.isEmpty()) {
            tip(com.widget.noname.function.functionlibrary.R.string.config_hint_input_tag_name).iconError().show();
            return;
        }

        if (selectedDirectoryPath == null) {
            tip(com.widget.noname.function.functionlibrary.R.string.common_prompt_select_directory).iconError().show();
            return;
        }

        saveSelectedDirectory(tabName, selectedDirectoryUri);
        tip(com.widget.noname.function.functionlibrary.R.string.config_toast_save_success).iconSuccess().show();
        // 返回到导入页面
        getParentFragmentManager().popBackStack();
    }

    private void saveSelectedDirectory(String tabName, Uri treeUri) {
        MMKV mmkv = MMKV.defaultMMKV();

        // 1. 保存 tab名称 -> URI 的映射
        String importUriKey = FileConstant.IMPORT_URI + tabName;
        mmkv.putString(importUriKey, treeUri.toString());

        // 2. 更新 IMPORT_PATHS 列表
        if (!updateImportPathsList(tabName)) {
            return;
        }

        // 3. 获取持久化权限
        StorageHelper.takePersistableUriPermission(requireContext(), treeUri);

        if (getActivity() != null && !getActivity().isFinishing()) {
            getParentFragmentManager().popBackStack();
        }

        // 延迟返回，让用户看到提示
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            if (getActivity() != null && !getActivity().isFinishing()) {
                // 5. 提示可以删除
                tip(getString(com.widget.noname.function.functionlibrary.R.string.import_toast_directory_added, tabName)).iconSuccess().show();
                tip(com.widget.noname.function.functionlibrary.R.string.import_hint_long_press_delete).show();
            }

            // 5. 使用 EventBus 通知刷新
            EventBus.getDefault().post(new DirectoryAddedEvent(tabName));
        }, 500);
    }

    private boolean updateImportPathsList(String newTabName) {
        MMKV mmkv = MMKV.defaultMMKV();

        // 读取现有的导入路径名列表
        List<String> existingNames;
        if (mmkv.containsKey(FileConstant.IMPORT_PATHS)) {
            existingNames = JSON.parseArray(
                    mmkv.getString(FileConstant.IMPORT_PATHS, "[]"),
                    String.class
            );
        }
        else {
            existingNames = new ArrayList<>();
        }

        // 检查新名称是否已存在
        for (String name : existingNames) {
            if (name.equals(newTabName)) {
                tip(com.widget.noname.function.functionlibrary.R.string.config_error_tag_exists).iconError().show();
                return false;
            }
        }

        // 如果不存在，则添加到列表中
        List<String> namesList = new ArrayList<>(existingNames);
        namesList.add(newTabName);
        String[] updatedNames = namesList.toArray(new String[0]);
        mmkv.putString(FileConstant.IMPORT_PATHS, JSON.toJSONString(updatedNames));

        // 如果是shizuku选择的file协议目录
        if ("file".equals(selectedDirectoryUri.getScheme())) {
            String importPath = FileConstant.IMPORT_PATH + newTabName;
            MMKV.defaultMMKV().putString(importPath, selectedDirectoryPath);
        }
        return true;
    }


    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        // 整页套主题：本页原本完全没有主题化，换深色主题时会是一整块白底
        com.widget.noname.theme.ThemedStyler.applyPageTheme(view, requireContext(), false);
    }}


