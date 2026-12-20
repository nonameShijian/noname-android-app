package com.widget.noname.function.functiontheme.dialog;

import android.annotation.SuppressLint;
import android.content.Intent;
import androidx.annotation.Nullable;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.text.TextUtils;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.widget.AppCompatButton;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import com.alibaba.fastjson.JSONObject;
import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.google.android.material.tabs.TabLayout;
import com.google.android.material.tabs.TabLayoutMediator;
import com.kongzue.dialogx.dialogs.FullScreenDialog;
import com.kongzue.dialogx.dialogs.MessageDialog;
import com.kongzue.dialogx.dialogs.PopTip;
import com.kongzue.dialogx.interfaces.OnBindView;
import com.widget.noname.Settings;
import com.widget.noname.function.functiontheme.R;
import com.widget.noname.function.functiontheme.adapter.PreviewImageAdapter;
import com.widget.noname.common.util.FileUtil;
import com.widget.noname.theme.ThemedStyler;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class ThemeDetailDialog {
    private static final String TAG = "ThemeDetailDialog";
    private static Settings.ThemeSettings themeSettings;
    private static JSONObject themeInfo;
    // 存储用户选择的背景图
    private static String selectedBackground;
    private static ExoPlayer videoPlayer;

    public static void show(String themeName) {
        themeSettings = new Settings.ThemeSettings(themeName);
        themeInfo = readManifestFile(themeSettings.getThemeManifestFile());
        Log.e("ThemeDetailDialog", "themeName: " + themeName);
        Log.e("ThemeDetailDialog", "themeInfo: " + themeInfo);

        // 初始化选中的背景图为当前设置
        selectedBackground = getBackgroundFileNameFromPath(themeSettings.getCustomBackgroundPath());

        // 确保之前的播放器已释放
        releaseVideoPlayer();

        FullScreenDialog.show(new OnBindView<>(R.layout.fragment_theme_detail) {
                    @Override
                    public void onBind(FullScreenDialog dialog, View v) {
                        initViews(v, themeName, dialog);
                    }
                })
                .onDismiss(dialog -> {
                    releaseVideoPlayer();
                });
    }

    private static void initViews(View view, String themeName, FullScreenDialog dialog) {
        // 初始化视图
        ViewPager2 viewPagerPreview = view.findViewById(R.id.view_pager_preview);
        TabLayout tabLayoutIndicator = view.findViewById(R.id.tab_layout_indicator);
        TextView tvThemeName = view.findViewById(R.id.tv_theme_name);
        TextView tvAuthor = view.findViewById(R.id.tv_author);
        TextView tvDescription = view.findViewById(R.id.tv_description);
        TextView tvVersion = view.findViewById(R.id.tv_version);
        TextView tvSize = view.findViewById(R.id.tv_size);
        AppCompatButton btnApply = view.findViewById(R.id.btn_apply);
        LinearLayout containerBackgrounds = view.findViewById(R.id.container_backgrounds);

        TextView tvCurrentVideo = view.findViewById(R.id.tv_current_video);
        LinearLayout containerVideoPreview = view.findViewById(R.id.container_video_preview);
        PlayerView playerView = view.findViewById(R.id.player_view);
        // 应用图标容器
        LinearLayout containerAppIcons = view.findViewById(R.id.container_app_icons);

        applyThemeColors(view);

        // 设置主题名称
        tvThemeName.setText(themeName);

        // 加载所有预览图片
        loadAllPreviewImages(viewPagerPreview, tabLayoutIndicator, themeName, view.getContext());

        // 加载主题信息
        loadThemeInfo(view.getContext(), themeName, tvAuthor, tvDescription, tvVersion, tvSize);

        // 初始化背景图选择
        loadBackgroundImages(containerBackgrounds, themeName, view.getContext());

        // 设置视频预览
        setupVideoPreview(playerView, tvCurrentVideo, themeName, view.getContext(), dialog);

        // 加载应用图标预览
        loadAppIconPreview(containerAppIcons, themeName, view.getContext());

        // 设置按钮事件
        setupButtons(btnApply, themeName, dialog);

        // 分享：导出为可导入的 zip
        AppCompatButton btnExport = view.findViewById(R.id.btn_export);
        setupExportButton(btnExport, themeName);
    }

    /**
     * 「分享这个主题」：把主题目录打包成 zip，然后走系统分享。
     *
     * <p>包内结构与导入格式一致（manifest.json / assets/ / preview/ 平铺在根上），
     * 对方拿到后直接「从SD卡导入主题」就能用。
     */
    private static void setupExportButton(@Nullable AppCompatButton btnExport,
                                          @NonNull String themeName) {
        if (btnExport == null) {
            return;
        }
        Context context = btnExport.getContext();
        ThemedStyler.primaryButton(btnExport, context);

        btnExport.setOnClickListener(v -> {
            if (!com.widget.noname.theme.ThemeExporter.canExport(context, themeName)) {
                com.widget.noname.theme.SoundEffects.playError(context);
                PopTip.tip(context.getString(R.string.theme_export_failed, "主题目录不完整"))
                        .iconError().show();
                return;
            }
            // 打包在主线程做：主题包最大也就几十 MB，且用户点了按钮就有预期。
            // 放后台线程会让「正在打包」提示来不及显示就消失了。
            try {
                File cacheDir = new File(context.getCacheDir(), "theme_export");
                if (!cacheDir.isDirectory() && !cacheDir.mkdirs()) {
                    throw new java.io.IOException("无法创建缓存目录");
                }
                File out = new File(cacheDir,
                        com.widget.noname.theme.ThemeExporter.defaultFileName(themeName));
                com.widget.noname.theme.ThemeExporter.export(context, themeName, out);

                PopTip.tip(context.getString(R.string.theme_export_done, out.getName()))
                        .iconSuccess().show();
                com.widget.noname.theme.SoundEffects.playSuccess(context);
                shareFile(context, out);
            } catch (Exception e) {
                com.widget.noname.theme.SoundEffects.playError(context);
                PopTip.tip(context.getString(R.string.theme_export_failed,
                        String.valueOf(e.getMessage()))).iconError().show();
            }
        });
    }

    private static void shareFile(@NonNull Context context, @NonNull File file) {
        try {
            Uri uri = androidx.core.content.FileProvider.getUriForFile(
                    context, context.getPackageName() + ".fileprovider", file);
            Intent intent = new Intent(Intent.ACTION_SEND);
            intent.setType("application/zip");
            intent.putExtra(Intent.EXTRA_STREAM, uri);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            Intent chooser = Intent.createChooser(intent,
                    context.getString(R.string.theme_export_share_title));
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(chooser);
        } catch (Exception e) {
            // 没有可分享的应用、或 FileProvider 没配好时，退回只提示路径
            PopTip.tip("文件已保存到 " + file.getAbsolutePath()).show();
        }
    }

    /**
     * 按当前主题的取值给本页套色。
     *
     * <p>这是「阶段 3 全局元素」的第一个落地页：原来这个布局里有 9 处硬编码颜色
     * （标题栏 #F5F5F5、信息区白底、#666666 的次要文字、#EEEEEE 的分割线…），
     * 现在统一走 {@link com.widget.noname.theme.ThemedStyler}，主题换了这里就跟着变。
     *
     * <p>预览图 / 视频占位区保持中性灰，因为它们展示的是素材本身，不该被主题染色。
     */
    private static void applyThemeColors(View view) {
        Context context = view.getContext();
        ThemedStyler.background(view, context);
        ThemedStyler.surface(view.findViewById(R.id.title_bar), context, 0f);
        ThemedStyler.surface(view.findViewById(R.id.pane_theme_info), context, 0f);
        ThemedStyler.divider(view.findViewById(R.id.divider_info), context);

        // 主题字号：标题键用大号，其余正文用 body_size。
        // 只在主题声明了对应键时才覆盖，否则保持布局里原本的 sp。
        for (int id : new int[]{R.id.tv_detail_title, R.id.tv_theme_name}) {
            ThemedStyler.textTitle(view.findViewById(id), context);
        }
        for (int id : new int[]{R.id.tv_description, R.id.tv_author, R.id.tv_version}) {
            ThemedStyler.textBody(view.findViewById(id), context);
        }
        ThemedStyler.textButton(view.findViewById(R.id.btn_apply), context);

        // 标题：详情标题 + 主题名 + 各分区标题
        for (int id : new int[]{
                R.id.tv_detail_title,
                R.id.tv_theme_name,
                R.id.header_description,
                R.id.tv_header_background,
                R.id.tv_header_icon,
                R.id.tv_header_video}) {
            ThemedStyler.textPrimary(view.findViewById(id), context);
        }
        // 次要文字：作者 / 描述 / 版本 / 大小 / 各分区说明 / 当前视频
        for (int id : new int[]{
                R.id.tv_author,
                R.id.tv_description,
                R.id.tv_version,
                R.id.tv_size,
                R.id.tv_hint_background,
                R.id.tv_hint_icon,
                R.id.tv_current_video}) {
            ThemedStyler.textSecondary(view.findViewById(id), context);
        }
    }

    private static void loadAllPreviewImages(ViewPager2 viewPager, TabLayout tabLayout,
                                             String themeName, Context context) {
        List<File> previewFiles = getAllPreviewImageFiles(context, themeName);
        Log.e(TAG, "themeName: " + themeName  + ", previewFiles: " + previewFiles);
        if (previewFiles.isEmpty()) {
            // 如果没有预览图，显示默认图片
            ImageView defaultImageView = new ImageView(context);
            defaultImageView.setLayoutParams(new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
            ));
            defaultImageView.setScaleType(ImageView.ScaleType.CENTER_CROP);
            File bgFile = new File(themeSettings.getCustomBackgroundPath());
            if (!bgFile.exists() || bgFile.isDirectory()) {
                bgFile = new File(themeSettings.getThemeBackgroundDir(), "background.png");
            }
            if (bgFile.exists()) {
                Glide.with(context)
                        .load(bgFile)
                        .diskCacheStrategy(DiskCacheStrategy.NONE)
                        .error(com.widget.noname.function.functionlibrary.R.drawable.launch_layout_bg)
                        .into(defaultImageView);
            } else {
                Glide.with(context)
                        .load(com.widget.noname.function.functionlibrary.R.drawable.launch_layout_bg)
                        .diskCacheStrategy(DiskCacheStrategy.NONE)
                        .into(defaultImageView);
            }

            // 创建一个简单的适配器
            viewPager.setAdapter(new RecyclerView.Adapter<RecyclerView.ViewHolder>() {
                @NonNull
                @Override
                public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                    return new RecyclerView.ViewHolder(defaultImageView) {};
                }

                @Override
                public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {}

                @Override
                public int getItemCount() {
                    return 1;
                }
            });

        }
        else {
            // 使用适配器显示所有预览图
            PreviewImageAdapter adapter = new PreviewImageAdapter(context, previewFiles);
            viewPager.setAdapter(adapter);

            // 设置指示器
            new TabLayoutMediator(tabLayout, viewPager, (tab, position) -> {
                TextView textView = new TextView(context);
                textView.setText(String.valueOf(position + 1));
                textView.setTextSize(24);
                ThemedStyler.textSecondary(textView, context);
                textView.setGravity(Gravity.CENTER);

                // 设置到 tab
                tab.setCustomView(textView);
                tab.setContentDescription(context.getString(com.widget.noname.function.functionlibrary.R.string.common_image) + (position + 1));
            }).attach();

            // 设置自动轮播
            setupAutoScroll(viewPager, adapter.getItemCount());
        }
    }

    private static List<File> getAllPreviewImageFiles(Context context, String themeName) {
        List<File> previewFiles = new ArrayList<>();

        File previewDir = themeSettings.getThemePreviewDir();

        if (previewDir.exists() && previewDir.isDirectory()) {
            File[] files = previewDir.listFiles((dir, name) ->
                    name.toLowerCase().endsWith(".jpg") ||
                            name.toLowerCase().endsWith(".jpeg") ||
                            name.toLowerCase().endsWith(".png") ||
                            name.toLowerCase().endsWith(".webp") ||
                            name.toLowerCase().endsWith(".gif"));

            if (files != null) {
                // 按文件名排序
                Arrays.sort(files, (f1, f2) -> f1.getName().compareToIgnoreCase(f2.getName()));
                previewFiles.addAll(Arrays.asList(files));
            }
        }

        return previewFiles;
    }

    private static void setupAutoScroll(ViewPager2 viewPager, int itemCount) {
        if (itemCount <= 1) return;

        final Handler handler = new Handler();
        final Runnable runnable = new Runnable() {
            @Override
            public void run() {
                int currentItem = viewPager.getCurrentItem();
                int nextItem = currentItem + 1;
                if (nextItem >= itemCount) {
                    nextItem = 0;
                }
                viewPager.setCurrentItem(nextItem, true);
                handler.postDelayed(this, 3000); // 3秒切换一次
            }
        };

        viewPager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                handler.removeCallbacks(runnable);
                handler.postDelayed(runnable, 3000);
            }
        });

        // 开始自动轮播
        handler.postDelayed(runnable, 3000);
    }

    private static void loadBackgroundImages(LinearLayout container, String themeName, Context context) {
        List<File> backgroundFiles = getAllBackgroundFiles(context, themeName);

        // 没有背景图，隐藏选择区域
        if (backgroundFiles.isEmpty()) {
            View cardView = (View) container.getParent().getParent();
            cardView.setVisibility(View.GONE);
            return;
        }

        container.removeAllViews();

        for (File backgroundFile : backgroundFiles) {
            View backgroundItem = createBackgroundItemView(context, backgroundFile);
            container.addView(backgroundItem);
        }
    }

    private static List<File> getAllBackgroundFiles(Context context, String themeName) {
        List<File> backgroundFiles = new ArrayList<>();

        File themeBackgroundDir = themeSettings.getThemeBackgroundDir();
        if (themeBackgroundDir.exists() && themeBackgroundDir.isDirectory()) {
            // 获取所有图片文件
            File[] files = themeBackgroundDir.listFiles((dir, name) ->
                    name.toLowerCase().endsWith(".jpg") ||
                            name.toLowerCase().endsWith(".jpeg") ||
                            name.toLowerCase().endsWith(".png") ||
                            name.toLowerCase().endsWith(".webp"));

            if (files != null) {
                // 优先显示默认图片
                List<File> backgroundNamed = new ArrayList<>();
                List<File> otherImages = new ArrayList<>();

                for (File file : files) {
                    String name = file.getName().toLowerCase();
                    if (themeInfo.containsKey("defaultBackgroundImageName") &&
                            name.equals(themeInfo.getString("defaultBackgroundImageName"))) {
                        backgroundNamed.add(file);
                    }
                    else if (name.startsWith("background.png")) {
                        backgroundNamed.add(file);
                    }
                    else {
                        otherImages.add(file);
                    }
                }

                // 按文件名排序
                backgroundNamed.sort((f1, f2) -> f1.getName().compareToIgnoreCase(f2.getName()));
                otherImages.sort((f1, f2) -> f1.getName().compareToIgnoreCase(f2.getName()));

                backgroundFiles.addAll(backgroundNamed);
                backgroundFiles.addAll(otherImages);
            }
        }

        return backgroundFiles;
    }

    private static View createBackgroundItemView(Context context, File backgroundFile) {
        // 创建背景图项布局
        LinearLayout itemLayout = new LinearLayout(context);
        itemLayout.setOrientation(LinearLayout.VERTICAL);
        itemLayout.setPadding(dpToPx(4, context), dpToPx(4, context), dpToPx(4, context), dpToPx(4, context));

        // 图片容器
        FrameLayout imageContainer = new FrameLayout(context);
        int imageSize = dpToPx(80, context);
        LinearLayout.LayoutParams containerParams = new LinearLayout.LayoutParams(imageSize, imageSize);
        containerParams.setMargins(dpToPx(4, context), 0, dpToPx(4, context), 0);
        imageContainer.setLayoutParams(containerParams);

        // 背景图片
        ImageView imageView = new ImageView(context);
        imageView.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));
        imageView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        imageView.setBackgroundResource(R.drawable.bg_item_border);

        // 加载图片
        if (backgroundFile.exists() && backgroundFile.canRead()) {
            // 加载图片
            Glide.with(context)
                    .load(backgroundFile)
                    .diskCacheStrategy(DiskCacheStrategy.NONE)
                    .error(com.widget.noname.function.functionlibrary.R.drawable.launch_layout_bg)
                    .thumbnail(0.1f) // 缩略图
                    .override(imageSize, imageSize)
                    .centerCrop()
                    .into(imageView);
        } else {
            // 文件不存在，加载默认图片
            Glide.with(context)
                    .load(com.widget.noname.function.functionlibrary.R.drawable.launch_layout_bg)
                    .diskCacheStrategy(DiskCacheStrategy.NONE)
                    .override(imageSize, imageSize)
                    .centerCrop()
                    .into(imageView);
        }

        // 选中标记
        ImageView checkIcon = new ImageView(context);
        FrameLayout.LayoutParams checkParams = new FrameLayout.LayoutParams(
                dpToPx(20, context),
                dpToPx(20, context)
        );
        checkParams.gravity = Gravity.TOP | Gravity.RIGHT;
        checkParams.setMargins(0, dpToPx(4, context), dpToPx(4, context), 0);
        checkIcon.setLayoutParams(checkParams);
        checkIcon.setImageResource(R.drawable.ic_check_circle);
        checkIcon.setVisibility(View.GONE);

        // 文件名
        TextView fileNameView = new TextView(context);
        LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        textParams.gravity = Gravity.CENTER_HORIZONTAL;
        textParams.topMargin = dpToPx(4, context);
        fileNameView.setLayoutParams(textParams);
        fileNameView.setText(getShortFileName(backgroundFile.getName()));
        fileNameView.setTextSize(10);
        ThemedStyler.textSecondary(fileNameView, context);
        fileNameView.setMaxWidth(imageSize);
        fileNameView.setEllipsize(TextUtils.TruncateAt.END);
        fileNameView.setSingleLine(true);

        imageContainer.addView(imageView);
        imageContainer.addView(checkIcon);
        itemLayout.addView(imageContainer);
        itemLayout.addView(fileNameView);

        // 设置点击事件
        itemLayout.setOnClickListener(v -> {
            // 更新选中状态
            selectedBackground = backgroundFile.getName();

            // 更新所有项的选中状态
            updateBackgroundSelection((ViewGroup) itemLayout.getParent());
        });

        // 设置初始选中状态
        if (backgroundFile.getName().equals(selectedBackground)) {
            checkIcon.setVisibility(View.VISIBLE);
            imageView.setBackgroundResource(R.drawable.bg_item_border_selected);
        }

        return itemLayout;
    }

    private static void updateBackgroundSelection(ViewGroup container) {
        for (int i = 0; i < container.getChildCount(); i++) {
            View child = container.getChildAt(i);
            if (child instanceof LinearLayout) {
                LinearLayout itemLayout = (LinearLayout) child;
                FrameLayout imageContainer = (FrameLayout) itemLayout.getChildAt(0);
                ImageView imageView = (ImageView) imageContainer.getChildAt(0);
                ImageView checkIcon = (ImageView) imageContainer.getChildAt(1);

                // 获取文件名
                TextView fileNameView = (TextView) itemLayout.getChildAt(1);
                String fileName = getFullFileName(fileNameView.getText().toString());

                if (fileName.equals(selectedBackground)) {
                    checkIcon.setVisibility(View.VISIBLE);
                    imageView.setBackgroundResource(R.drawable.bg_item_border_selected);
                } else {
                    checkIcon.setVisibility(View.GONE);
                    imageView.setBackgroundResource(R.drawable.bg_item_border);
                }
            }
        }
    }

    private static String getShortFileName(String fileName) {
        if (fileName.length() > 10) {
            return fileName.substring(0, 7) + "...";
        }
        return fileName;
    }

    private static String getFullFileName(String shortName) {
        // 这里需要根据实际逻辑恢复完整文件名
        // 简化处理：存储完整文件名
        return shortName;
    }

    private static String getBackgroundFileNameFromPath(String path) {
        if (path == null || path.isEmpty()) {
            return "";
        }
        File file = new File(path);
        return file.getName();
    }

    private static int dpToPx(int dp, Context context) {
        return (int) (dp * context.getResources().getDisplayMetrics().density);
    }

    private static void setupVideoPreview(PlayerView playerView,
                                          TextView tvCurrentVideo,
                                          String themeName,
                                          Context context,
                                          FullScreenDialog dialog) {

        File videoFile = new File(themeSettings.getCustomVideoPath());

        if (!videoFile.exists()) {
            // 默认值
            videoFile = new File(themeSettings.getThemeVideoDir(), "splash_video.mp4");
        }

        // 显示当前视频文件名
        tvCurrentVideo.setText(context.getString(
                com.widget.noname.function.functionlibrary.R.string.theme_current_video,
                videoFile.getName()));

        try {
            // 初始化 ExoPlayer
            if (videoPlayer == null) {
                videoPlayer = new ExoPlayer.Builder(context).build();
            }

            // 设置播放器到 PlayerView
            playerView.setPlayer(videoPlayer);

            // 设置视频源
            MediaItem mediaItem;

            // 自定义主题：播放文件中的视频
            Uri videoUri;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                videoUri = androidx.core.content.FileProvider.getUriForFile(
                        context,
                        context.getPackageName() + ".fileprovider",
                        videoFile
                );
            } else {
                videoUri = Uri.fromFile(videoFile);
            }
            mediaItem = MediaItem.fromUri(videoUri);

            // 设置媒体项
            videoPlayer.setMediaItem(mediaItem);
            videoPlayer.prepare();

            // 设置播放器监听器
            videoPlayer.addListener(new Player.Listener() {
                @Override
                public void onPlaybackStateChanged(int playbackState) {
                    if (playbackState == Player.STATE_ENDED) {
                        // 播放结束时重置到开始
                        videoPlayer.seekTo(0);
                        videoPlayer.setPlayWhenReady(false);
                    }
                }

                @Override
                public void onPlayerError(PlaybackException error) {
                    Log.e(TAG, "视频播放错误: " + error.getMessage());
                }
            });

            // 初始状态设置为暂停
            videoPlayer.setPlayWhenReady(false);

        } catch (Exception e) {
            Log.e(TAG, "初始化视频播放器失败", e);
        }
    }

    // 释放播放器资源
    private static void releaseVideoPlayer() {
        if (videoPlayer != null) {
            try {
                videoPlayer.release();
            } catch (Exception e) {
                Log.e(TAG, "释放播放器失败", e);
            } finally {
                videoPlayer = null;
            }
        }
    }

    // 加载应用图标预览
    private static void loadAppIconPreview(LinearLayout container, String themeName, Context context) {
        container.removeAllViews();

        // 从manifest.json读取icon字段
        String iconResourceName = null;
        if (themeInfo != null && themeInfo.containsKey("icon")) {
            iconResourceName = themeInfo.getString("icon");
        }

        String[] iconArray = context.getResources().getStringArray(com.widget.noname.function.functionlibrary.R.array.app_icon_values);
        List<String> iconList = Arrays.asList(iconArray);
        Log.e("iconArray", Arrays.toString(iconArray));
        Log.e("iconResourceName", String.valueOf(iconResourceName));

        if (iconResourceName == null || iconResourceName.isEmpty()) {
            iconResourceName = "ic_launcher";
        }
        else if (!iconList.contains(iconResourceName)) {
            iconResourceName = "ic_launcher";
        }

        View iconItem = createIconPreviewView(context, iconResourceName);
        container.addView(iconItem);
    }

    // 新增：创建图标预览视图
    private static View createIconPreviewView(Context context, String iconResourceName) {
        LinearLayout itemLayout = new LinearLayout(context);
        itemLayout.setOrientation(LinearLayout.VERTICAL);
        itemLayout.setPadding(dpToPx(8, context), dpToPx(8, context), dpToPx(8, context), dpToPx(8, context));

        // 图标容器
        FrameLayout iconContainer = new FrameLayout(context);
        int iconSize = dpToPx(64, context);
        LinearLayout.LayoutParams containerParams = new LinearLayout.LayoutParams(iconSize, iconSize);
        containerParams.gravity = Gravity.CENTER_HORIZONTAL;
        iconContainer.setLayoutParams(containerParams);

        // 应用图标
        ImageView iconView = new ImageView(context);
        iconView.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));
        iconView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iconView.setBackgroundResource(R.drawable.bg_app_icon_preview);

        // 获取图标资源ID并显示
        int iconResId = getIconResourceId(context, iconResourceName);
        if (iconResId != 0) {
            iconView.setImageResource(iconResId);
        } else {
            // 如果找不到资源，显示默认图标
            iconView.setImageResource(com.widget.noname.function.functionlibrary.R.mipmap.ic_launcher);
        }

        // 标签
        TextView labelView = new TextView(context);
        LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        textParams.gravity = Gravity.CENTER_HORIZONTAL;
        textParams.topMargin = dpToPx(8, context);
        labelView.setLayoutParams(textParams);
        labelView.setText(context.getString(com.widget.noname.function.functionlibrary.R.string.theme_app_icon));
        labelView.setTextSize(12);
        ThemedStyler.textSecondary(labelView, context);

        iconContainer.addView(iconView);
        itemLayout.addView(iconContainer);
        itemLayout.addView(labelView);

        return itemLayout;
    }

    private static void loadThemeInfo(Context context, String themeName,
                                      TextView tvAuthor, TextView tvDescription,
                                      TextView tvVersion, TextView tvSize) {
        // 作者信息
        String author = getThemeAuthor(context, themeName);
        tvAuthor.setText(context.getString(com.widget.noname.function.functionlibrary.R.string.theme_author, author));

        // 描述信息
        String description = getThemeDescription(context, themeName);
        tvDescription.setText(description);

        // 版本信息
        String version = getThemeVersion(context, themeName);
        tvVersion.setText(context.getString(com.widget.noname.function.functionlibrary.R.string.theme_version, version));

        // 大小信息
        String size = getThemeSize(context, themeName);
        tvSize.setText(context.getString(com.widget.noname.function.functionlibrary.R.string.theme_size, size));
    }

    private static String getThemeAuthor(Context context, String themeName) {
        if (themeInfo != null) {
            return themeInfo.getString("author");
        }
        return "Unknown";
    }

    private static String getThemeDescription(Context context, String themeName) {
        if (themeInfo != null) {
            return themeInfo.getString("description");
        }
        return context.getString(com.widget.noname.function.functionlibrary.R.string.custom_theme_default_description);
    }

    private static String getThemeVersion(Context context, String themeName) {
        if (themeInfo != null) {
            return themeInfo.getString("version");
        }
        return "1.0";
    }

    private static String getThemeSize(Context context, String themeName) {
        File themeDir = new File(context.getFilesDir(), "theme_package/" + themeName);
        if (themeDir.exists()) {
            long sizeBytes = getFolderSize(themeDir);
            return formatFileSize(sizeBytes);
        }
        return "0 MB";
    }

    private static long getFolderSize(File folder) {
        long size = 0;
        if (folder.exists() && folder.isDirectory()) {
            File[] files = folder.listFiles();
            if (files != null) {
                for (File file : files) {
                    if (file.isDirectory()) {
                        size += getFolderSize(file);
                    } else {
                        size += file.length();
                    }
                }
            }
        }
        return size;
    }

    @SuppressLint("DefaultLocale")
    private static String formatFileSize(long size) {
        if (size <= 0) return "0 B";

        final String[] units = new String[] { "B", "KB", "MB", "GB", "TB" };
        int digitGroups = (int) (Math.log10(size) / Math.log10(1024));
        return String.format("%.1f %s", size / Math.pow(1024, digitGroups), units[digitGroups]);
    }

    private static void setupButtons(AppCompatButton btnApply,
                                     String themeName, FullScreenDialog dialog) {

        // 应用主题按钮
        btnApply.setOnClickListener(v -> {

            // 保存选中的背景图
            if (selectedBackground != null && !selectedBackground.isEmpty()) {
                themeSettings.setCustomBackgroundPath(selectedBackground);
            }

            Settings.setCustomTheme(themeName);
            // 主题解析层要立刻切到新主题，否则本次运行期内的取色/取字体还是旧主题
            com.widget.noname.theme.ThemeResolver.reload(btnApply.getContext());
            // 对话框样式若跟随主题，也要立刻换成新主题的 dialogx 段
            com.widget.noname.MyApplication.applyDialogTheme();
            // 音效缓存的是旧主题的文件路径，换主题后要重新按新主题加载
            com.widget.noname.theme.SoundEffects.reloadAndPreload(btnApply.getContext());

            // 设置应用图标
            if (themeInfo != null && themeInfo.containsKey("icon")) {
                String iconResourceName = themeInfo.getString("icon");
                int iconResId = getIconResourceId(btnApply.getContext(), iconResourceName);
                if (iconResId != 0) {
                    int currentIconResId = getIconResourceId(btnApply.getContext(), Settings.getAppIcon());
                    if (currentIconResId == 0 || currentIconResId != iconResId) {

                        String message = btnApply.getContext().getString(com.widget.noname.function.functionlibrary.R.string.common_info_change_icon_restart);
                        if ((btnApply.getContext().getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
                            message += "\n" + btnApply.getContext().getString(com.widget.noname.function.functionlibrary.R.string.common_warning_debug_mode_icon);
                        }
                        MessageDialog.build()
                                .setTitle(com.widget.noname.function.functionlibrary.R.string.common_tip)
                                .setMessage(message)
                                .setOkButton(android.R.string.ok, (baseDialog, view) -> {
                                    Settings.setAppIcon(iconResourceName);
                                    return false;
                                })
                                .show();
                    }
                }
            }

            // 显示应用成功提示
            com.kongzue.dialogx.dialogs.PopTip.show(
                            btnApply.getContext().getString(com.widget.noname.function.functionlibrary.R.string.theme_applied_successfully))
                    .iconSuccess()
                    .show();

            // 延迟关闭对话框
            btnApply.postDelayed(dialog::dismiss, 800);

            // 重启 Activity 让新主题真正生效。
            //
            // 为什么必须重启：上面的 reload() 只更新了「主题解析缓存」，
            // 已经渲染出来的 View 不会自己重画 —— 功能页容器、设置页、Tab 颜色
            // 都是在各自 onViewCreated 里一次性套上去的，热更新要逐个页面订阅
            // 主题变化事件，容易漏、也更脆弱。重启 Activity 与「换应用图标」
            // 的处理方式一致，简单可靠。
            //
            // 等对话框收起动画走完再重启，避免闪屏叠在一起。
            btnApply.postDelayed(() -> restartActivity(btnApply.getContext()), 900);
        });
    }

    /**
     * 重建当前 Activity，让主题改动生效。
     *
     * <p>不保留任何状态：主题属于「整体观感」变化，重建后由各页面的
     * {@code onViewCreated} 重新按新主题套色。
     */
    private static void restartActivity(android.content.Context context) {
        if (!(context instanceof android.app.Activity)) {
            return;
        }
        android.app.Activity activity = (android.app.Activity) context;
        android.content.Intent intent = activity.getIntent();
        if (intent == null) {
            intent = new android.content.Intent();
        }
        // 关掉转场动画，避免重建时出现一段多余的滑动
        intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NO_ANIMATION);
        activity.finish();
        activity.overridePendingTransition(0, 0);
        activity.startActivity(intent);
        activity.overridePendingTransition(0, 0);
    }

    private static JSONObject readManifestFile(File manifestFile) {
        if (!manifestFile.exists()) {
            return null;
        }
        try {
            String json = FileUtil.readFileToString(manifestFile);
            return JSONObject.parseObject(json);

        } catch (Exception e) {
            e.printStackTrace();
        }
        return null;
    }

    private static int getIconResourceId(Context context, String iconValue) {
        if (iconValue == null || iconValue.isEmpty()) {
            return 0;
        }

        try {
            // 处理完整路径，提取文件名（去除扩展名）
            String resourceName = iconValue;

            // 如果是完整路径，提取最后一部分
            if (resourceName.contains("/")) {
                resourceName = resourceName.substring(resourceName.lastIndexOf("/") + 1);
            }

            // 去除文件扩展名
            if (resourceName.contains(".")) {
                resourceName = resourceName.substring(0, resourceName.lastIndexOf("."));
            }

            // 去除可能的前缀
            resourceName = resourceName.replace("@mipmap/", "").replace("@drawable/", "");

            // 查找资源ID
            int resId = context.getResources().getIdentifier(
                    resourceName, "mipmap", context.getPackageName());

            // 如果mipmap中找不到，尝试在drawable中查找
            if (resId == 0) {
                resId = context.getResources().getIdentifier(
                        resourceName, "drawable", context.getPackageName());
            }

            Log.d("IconPicker", "Parsed resource name: " + resourceName + ", Resource ID: " + resId);
            return resId;
        } catch (Exception e) {
            Log.e("IconPicker", "Error parsing icon resource: " + iconValue, e);
            return 0;
        }
    }
}