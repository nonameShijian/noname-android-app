package com.widget.noname.function.functiontheme.subfragment;

import static android.content.Context.MODE_PRIVATE;
import static com.kongzue.dialogx.dialogs.PopTip.tip;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.AppCompatButton;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleEventObserver;
import androidx.lifecycle.LifecycleOwner;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.kongzue.dialogx.DialogX;
import com.kongzue.dialogx.dialogs.MessageDialog;
import com.kongzue.dialogx.dialogs.PopTip;
import com.kongzue.dialogx.util.DialogListBuilder;
import com.widget.noname.LaunchActivity;
import com.widget.noname.Settings;
import com.widget.noname.TutorialFragment;
import com.widget.noname.common.util.TutorialConstant;
import com.widget.noname.tutorial.Tutorial;
import com.widget.noname.eventbus.SettingsChangeEvent;
import com.widget.noname.eventbus.ThemeRefreshEvent;
import com.widget.noname.function.functiontheme.R;
import com.widget.noname.function.functiontheme.adapter.ThemeSwitchAdapter;
import com.widget.noname.function.functiontheme.dialog.ThemeDetailDialog;
import com.widget.noname.common.util.DialogXUtil;
import com.widget.noname.common.util.FileUtil;
import com.widget.noname.theme.ThemedStyler;

import org.greenrobot.eventbus.EventBus;
import org.greenrobot.eventbus.Subscribe;
import org.greenrobot.eventbus.ThreadMode;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

public class ThemeSwitchFragment extends TutorialFragment {
    private static final int REQUEST_CODE_PICK_ZIP = 1005;

    private RecyclerView recyclerView;
    private ThemeSwitchAdapter adapter;
    private ArrayList<String> themes = new ArrayList<>();
    private String currentTheme;
    // 内置主题名单统一由 BuiltInThemes 维护：
    // 之前这里单独写了一份字面量，编辑器的「不可修改」判定又要一份，
    // 两处各写一份迟早会出现「这里禁止删除、那里却允许编辑」的漏洞。
    private static final ArrayList<String> defaultThemesName =
            new ArrayList<>(com.widget.noname.theme.BuiltInThemes.names());

    public ThemeSwitchFragment() {

    }

    @Override
    public void onStart() {
        super.onStart();
        EventBus.getDefault().register(this);
    }

    @Override
    public void onStop() {
        super.onStop();
        EventBus.getDefault().unregister(this);
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_theme_switch, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        initViews(view);
        loadThemes();
        setupAdapter();
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onThemeRefreshEvent(ThemeRefreshEvent event) {
        Log.d(TAG, "收到主题刷新事件");
        updateThemes();
    }

    private void initViews(View view) {
        recyclerView = view.findViewById(R.id.recycler_view);
        // 主题页和主界面一样浮在半透明面板上，用面板色而不是页面背景色 ——
        // 用 background（#FFFFFF）会让这一块在默认主题下变成不透明的白底，
        // 与原布局（跟着容器 #66000000 走）不一致。
        ThemedStyler.panel(view, requireContext());
        // 主题字体优先（没设置则继续用内置 xingkai）。
        // 字号不在这里统一改：卡片标题/副标题/名字各有语义，
        // 混用一个字号会让层级消失。
        ThemedStyler.typefaceRecursive(view, requireContext());

        // 网格布局
        // 横屏时显示2列
        int spanCount = 2;
        recyclerView.setLayoutManager(new GridLayoutManager(requireContext(), spanCount));
        // 添加间距
        int spacing = 25; // dp
        recyclerView.addItemDecoration(new GridSpacingItemDecoration(spanCount, spacing, true));

        AppCompatButton importThemeButton = view.findViewById(R.id.btn_import);
        ThemedStyler.primaryButton(importThemeButton, requireContext());
        importThemeButton.setOnClickListener(v -> {
            selectZipFile();
        });
    }

    private void selectZipFile() {
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.setType("application/zip");
        intent.addCategory(Intent.CATEGORY_OPENABLE);

        // 兼容Android 7.0及以上版本
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
            intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, false);
        }

        try {
            startActivityForResult(
                    Intent.createChooser(intent, "选择ZIP主题包"),
                    REQUEST_CODE_PICK_ZIP
            );
        } catch (ActivityNotFoundException e) {
            tip("未找到文件管理器").iconError().show();
        }
    }

    @Override
    public void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == REQUEST_CODE_PICK_ZIP && resultCode == Activity.RESULT_OK) {
            if (data != null && data.getData() != null) {
                Uri zipUri = data.getData();
                // 创建Intent传递给LaunchActivity
                Intent launchIntent = new Intent(getActivity(), LaunchActivity.class);
                launchIntent.setAction(Intent.ACTION_VIEW);
                launchIntent.setData(zipUri);
                launchIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                startActivity(launchIntent);
            }
        }
    }

    private void loadThemes() {
        List<String> allThemes = Settings.getAllCustomThemes();
        currentTheme = Settings.getCustomTheme();

        // 使用自定义排序
        allThemes.sort((theme1, theme2) -> {
            // 当前主题排第一
            if (theme1.equals(currentTheme) && !theme2.equals(currentTheme)) {
                return -1;
            }
            if (!theme1.equals(currentTheme) && theme2.equals(currentTheme)) {
                return 1;
            }

            // 默认主题排第二（如果当前主题不是默认主题）
            String defaultTheme = getString(com.widget.noname.function.functionlibrary.R.string.theme_name_default);
            if (theme1.equals(defaultTheme) && !theme2.equals(defaultTheme) && !theme2.equals(currentTheme)) {
                return -1;
            }
            if (!theme1.equals(defaultTheme) && theme2.equals(defaultTheme) && !theme1.equals(currentTheme)) {
                return 1;
            }

            // 其他按字母排序
            return theme1.compareToIgnoreCase(theme2);
        });

        // ⚠️ 原地更新，不要 themes = new ArrayList<>(...)。
        // adapter 构造时持有的是 themes 这个<b>对象引用</b>；一旦给 themes
        // 重新赋值，adapter 仍指向旧列表，界面永远不刷新 ——
        // 表现为「新建/删除主题后列表没变化」。
        themes.clear();
        themes.addAll(allThemes);
    }

    private void setupAdapter() {
        adapter = new ThemeSwitchAdapter(getContext(), themes, currentTheme);

        adapter.setOnDeleteClickListener((themeName, position) -> {
            if (defaultThemesName.contains(themeName)) {
                PopTip.show(getString(com.widget.noname.function.functionlibrary.R.string.theme_cannot_delete_default)).iconWarning().show();
                return;
            }
            showDeleteConfirmationDialog(themeName, position);
        });

        // 添加item点击事件
        adapter.setOnItemClickListener((themeName, position) -> {
            // 打开主题详情Fragment
            openThemeDetail(themeName);
        });

        recyclerView.setAdapter(adapter);
        // 本页按钮挂主题音效（列表项是卡片，不做点击音，避免滑动误触）
        com.widget.noname.theme.SoundEffects.attachClickSounds(recyclerView.getRootView());
    }

    public void onResume() {
        super.onResume();
        // 每次回到这一页都重新扫一遍主题目录。
        // 列表原本只在 onViewCreated 里加载：在编辑器里「新增主题」之后
        // 切回来，新主题不会出现，看起来像没创建成功。
        //
        // 注意 loadThemes 只是把 themes 重新赋值，adapter 仍持有旧的那个列表对象，
        // 所以必须重建 adapter，否则界面照旧。
        loadThemes();
        if (recyclerView != null) {
            setupAdapter();
        }
    }

    /**
     * 把某个主题声明的图标应用出去。
     *
     * <p>删掉正在使用的主题后要切回默认主题，图标必须一起切 ——
     * 否则桌面图标会一直停在被删主题设的那个，且无从追溯。
     */
    private void applyIconOfTheme(@NonNull String themeName) {
        try {
            File manifest = new File(new File(requireContext().getFilesDir(),
                    com.widget.noname.theme.ThemeIntegrity.THEME_PACKAGE_DIR),
                    themeName + "/manifest.json");
            if (!manifest.isFile()) {
                return;
            }
            String json = new String(java.nio.file.Files.readAllBytes(manifest.toPath()),
                    java.nio.charset.StandardCharsets.UTF_8);
            String icon = com.widget.noname.theme.ThemeManifestEditor.topLevelValue(json, "icon");
            if (icon != null && !icon.isEmpty()) {
                Settings.setAppIcon(icon);
            }
        } catch (Exception e) {
            // 切图标失败不该影响删除主题本身
            android.util.Log.w("ThemeSwitch", "切换图标失败: " + themeName, e);
        }
    }

    private void openThemeDetail(String themeName) {
        ThemeDetailDialog.show(themeName);
    }

    private void showDeleteConfirmationDialog(String themeName, int position) {
        MessageDialog.build()
                .setTitle(getString(com.widget.noname.function.functionlibrary.R.string.theme_delete_title))
                .setMessage(getString(com.widget.noname.function.functionlibrary.R.string.theme_delete_message, themeName))
                .setOkButton(com.widget.noname.function.functionlibrary.R.string.common_action_delete, (dialog, view) -> {
                    deleteTheme(themeName, position);
                    return false;
                })
                .setCancelButton(android.R.string.cancel)
                .show();
    }

    private void deleteTheme(String themeName, int position) {
        try {
            // 走 ThemePackageStore 而不是自己删目录：
            // 那边会拒绝内置主题，并顺带清掉该主题的 MMKV 设置
            // （自定义背景图/启动视频等）。只删目录的话，以后建同名主题
            // 会「继承」上一个主题的资源，看起来像串了。
            boolean ok = com.widget.noname.theme.ThemePackageStore
                    .delete(requireContext(), themeName);

            if (ok) {
                themes.remove(position);
                adapter.notifyItemRemoved(position);
                PopTip.show(getString(com.widget.noname.function.functionlibrary.R.string.theme_deleted_successfully)).iconSuccess().show();
            } else {
                com.widget.noname.theme.SoundEffects.playError(requireContext());
                PopTip.show(getString(com.widget.noname.function.functionlibrary.R.string.theme_delete_failed)).iconError().show();
            }
            // 如果删除的是当前主题，切换回默认主题
            if (themeName.equals(currentTheme)) {
                String defaultTheme = getString(
                        com.widget.noname.function.functionlibrary.R.string.theme_name_default);
                Settings.setCustomTheme(defaultTheme);
                currentTheme = defaultTheme;
                com.widget.noname.theme.ThemeResolver.reload(requireContext());
                com.widget.noname.MyApplication.applyDialogTheme();
                com.widget.noname.theme.SoundEffects.reloadAndPreload(requireContext());

                // 图标也要跟着切回默认主题的。
                // 之前只切了主题，桌面图标仍停在被删主题设的那个 ——
                // 用户重新进应用会发现图标还是旧的，而且再找不到它属于哪个主题。
                applyIconOfTheme(defaultTheme);

                adapter.setSelectedTheme(currentTheme);
            }
        } catch (Exception e) {
            e.printStackTrace();
            com.widget.noname.theme.SoundEffects.playError(requireContext());
            PopTip.show(getString(com.widget.noname.function.functionlibrary.R.string.theme_delete_error)).iconError().show();
        }
    }

    @Override
    protected int getFragmentPosition() {
        return 0;
    }

    @NonNull
    @Override
    protected Tutorial buildTutorial() {
        return Tutorial
                .builder(TutorialConstant.TUTORIAL_IN_FUNCTION_THEME_THEME_SWITCH_FRAGMENT,
                        com.widget.noname.function.functionlibrary.R.string.tutorial_page_theme_switch)
                .markdown(com.widget.noname.function.functionlibrary.R.string.tutorial_theme_switch_01)
                .markdown(com.widget.noname.function.functionlibrary.R.string.tutorial_theme_switch_02)
                .build();
    }

    private void updateThemes() {
        // 刷新主题列表
        loadThemes();
        if (adapter != null) {
            adapter.updateThemes(themes, currentTheme);
        }
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onSettingsChangeEvent(SettingsChangeEvent event) {
        switch (event.getKey()) {
            case Settings.KEY_CUSTOM_THEME:
            case Settings.KEY_CUSTOM_BACKGROUND_PATH: {
                updateThemes();
                break;
            }
        }
    }

    public static class GridSpacingItemDecoration extends RecyclerView.ItemDecoration {
        private final int spanCount;
        private final int spacing;
        private final boolean includeEdge;

        public GridSpacingItemDecoration(int spanCount, int spacing, boolean includeEdge) {
            this.spanCount = spanCount;
            this.spacing = spacing;
            this.includeEdge = includeEdge;
        }

        @Override
        public void getItemOffsets(@NonNull Rect outRect, @NonNull View view, RecyclerView parent, @NonNull RecyclerView.State state) {
            int position = parent.getChildAdapterPosition(view);
            int column = position % spanCount;

            if (includeEdge) {
                outRect.left = spacing - column * spacing / spanCount;
                outRect.right = (column + 1) * spacing / spanCount;
                if (position < spanCount) {
                    outRect.top = spacing;
                }
                outRect.bottom = spacing;
            } else {
                outRect.left = column * spacing / spanCount;
                outRect.right = spacing - (column + 1) * spacing / spanCount;
                if (position >= spanCount) {
                    outRect.top = spacing;
                }
            }
        }
    }
}