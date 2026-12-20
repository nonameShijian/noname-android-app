package com.widget.noname.function.functiontheme.subfragment;

import static com.kongzue.dialogx.dialogs.PopTip.tip;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import android.content.Intent;
import android.widget.ImageView;
import com.widget.noname.theme.IconChoices;
import com.widget.noname.theme.ThemeMeta;
import java.io.IOException;
import java.io.InputStream;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.android.material.slider.Slider;
import com.google.android.material.tabs.TabLayout;
import com.widget.noname.Settings;
import com.widget.noname.function.functiontheme.R;
import com.widget.noname.function.functiontheme.widget.ColorSlider;
import com.widget.noname.theme.BuiltInThemes;
import com.widget.noname.theme.ContrastColors;
import com.widget.noname.theme.ThemeIntegrity;
import com.widget.noname.theme.ThemeManifestEditor;
import com.widget.noname.theme.ThemeNaming;
import com.widget.noname.theme.ThemePackageStore;
import com.widget.noname.theme.ThemeResolver;
import com.widget.noname.theme.ThemedStyler;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 主题编辑器：直接改当前主题的 manifest，右侧实时预览。
 *
 * <h3>为什么「直接改当前主题」需要额外保护</h3>
 *
 * 内置主题在磁盘上的副本会和 APK 内的清单逐个比对大小，不一致就整批删除重放。
 * 用户在这里改了当前主题，如果不打标记，下一次启动就被还原，改动全丢。
 * 所以保存时会调 {@link ThemeIntegrity#markCustomized}，之后的启动会跳过校验。
 *
 * <h3>预览为什么不用真的重启</h3>
 *
 * 每次拖滑杆都重启 Activity 显然不行。这里用一个「预览 override」：
 * 编辑中的取值直接画到右侧的示意控件上，不经过 ThemeResolver。
 * 保存后才写盘、reload、由用户决定什么时候应用。
 */
public class ThemeEditorFragment extends Fragment {

    /**
     * 颜色键 → 说明文字资源；顺序即界面顺序。
     *
     * <p>只列<b>审计确认真正生效</b>的键（见 {@link com.widget.noname.theme.ThemeKeys}）。
     * 之前列过 divider_on_panel 等，但全项目没有任何读取点，
     * 摆出来只会让人改了看不到变化、误以为是 bug。
     */
    private static final String[][] COLOR_KEYS = {
            {"primary", "theme_color_primary"},
            {"on_primary", "theme_color_on_primary"},
            {"background", "theme_color_background"},
            {"surface", "theme_color_surface"},
            {"surface_panel", "theme_color_surface_panel"},
            {"on_surface", "theme_color_on_surface"},
            {"on_surface_dim", "theme_color_on_surface_dim"},
            {"on_surface_disabled", "theme_color_on_surface_disabled"},
            {"divider", "theme_color_divider"},
            {"on_panel", "theme_color_on_panel"},
            {"on_panel_dim", "theme_color_on_panel_dim"},
            {"divider_on_panel", "theme_color_divider_on_panel"},
            {"success", "theme_color_success"},
            {"warning", "theme_color_warning"},
            {"error", "theme_color_error"},
    };

    /** 实际要渲染的颜色键：再按 ThemeKeys 过滤一次，名单改动后自动生效 */
    @NonNull
    private static String[][] wiredColorKeys() {
        java.util.List<String[]> out = new java.util.ArrayList<>();
        for (String[] entry : COLOR_KEYS) {
            if (com.widget.noname.theme.ThemeKeys.isWired(entry[0])) {
                out.add(entry);
            }
        }
        return out.toArray(new String[0][]);
    }

    /** 形状键（dimens 段）：段名 / 键 / 显示名 / 最小值 / 最大值 */
    private static final Object[][] SHAPE_KEYS = {
            {ThemeManifestEditor.SECTION_DIMENS, "corner_radius", "圆角", 0f, 32f},
            {ThemeManifestEditor.SECTION_DIMENS, "corner_radius_small", "小圆角", 0f, 24f},
            {ThemeManifestEditor.SECTION_DIMENS, "card_elevation", "卡片阴影", 0f, 16f},
            {ThemeManifestEditor.SECTION_DIMENS, "spacing_unit", "间距基准", 2f, 24f},
            {ThemeManifestEditor.SECTION_DIMENS, "icon_size", "图标尺寸", 12f, 48f},
    };

    /** 字号键（typography 段） */
    private static final Object[][] TYPOGRAPHY_KEYS = {
            {ThemeManifestEditor.SECTION_TYPOGRAPHY, "title_size", "标题字号", 10f, 30f},
            {ThemeManifestEditor.SECTION_TYPOGRAPHY, "body_size", "正文字号", 10f, 28f},
            {ThemeManifestEditor.SECTION_TYPOGRAPHY, "button_size", "按钮字号", 10f, 28f},
    };

    private LinearLayout boxColors;
    private LinearLayout boxNumbers;
    private LinearLayout boxTypography;
    private LinearLayout boxMeta;
    private LinearLayout boxAssets;
    private LinearLayout boxPreview;
    private LinearLayout boxBuiltinNotice;
    private LinearLayout paneInfo;
    private LinearLayout paneAssets;
    private LinearLayout paneTypography;
    private LinearLayout paneShape;
    private LinearLayout paneColors;
    private android.widget.ScrollView scrollEditor;
    private TextView tvEditingTheme;
    private Button btnSave;
    private Button btnRevert;
    private Button btnDuplicate;

    /** 磁盘上的原始 manifest（「还原」用） */
    private String originalManifest;
    /** 编辑中的 manifest */
    private String workingManifest;
    private String themeName;

    /** 当前正在编辑的色板：colors / colors_dark */
    private String editingSection = ThemeManifestEditor.SECTION_COLORS;

    /** 颜色键 → 视图，切色板时整体重建 */
    private final Map<String, View> colorRows = new LinkedHashMap<>();
    private final Map<String, View> numberRows = new LinkedHashMap<>();

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_theme_editor, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        Context context = requireContext();

        ThemedStyler.panel(view, context);
        tvEditingTheme = view.findViewById(R.id.tv_editing_theme);
        btnSave = view.findViewById(R.id.btn_save);
        btnRevert = view.findViewById(R.id.btn_revert);
        btnDuplicate = view.findViewById(R.id.btn_duplicate);
        boxColors = view.findViewById(R.id.box_colors);
        boxNumbers = view.findViewById(R.id.box_numbers);
        boxTypography = view.findViewById(R.id.box_typography);
        boxMeta = view.findViewById(R.id.box_meta);
        boxAssets = view.findViewById(R.id.box_assets);
        boxPreview = view.findViewById(R.id.box_preview);
        boxBuiltinNotice = view.findViewById(R.id.box_builtin_notice);
        paneInfo = view.findViewById(R.id.pane_info);
        paneAssets = view.findViewById(R.id.pane_assets);
        paneTypography = view.findViewById(R.id.pane_typography);
        paneShape = view.findViewById(R.id.pane_shape);
        paneColors = view.findViewById(R.id.pane_colors);
        scrollEditor = view.findViewById(R.id.scroll_editor);

        ThemedStyler.textOnPanel(tvEditingTheme, context);
        ThemedStyler.textOnPanel(view.findViewById(R.id.tv_section_colors), context, true);
        ThemedStyler.textOnPanel(view.findViewById(R.id.tv_section_shape), context, true);
        ThemedStyler.textOnPanel(view.findViewById(R.id.tv_section_typography), context, true);
        ThemedStyler.textOnPanel(view.findViewById(R.id.tv_section_meta), context, true);
        ThemedStyler.textOnPanel(view.findViewById(R.id.tv_section_assets), context, true);
        ThemedStyler.textOnPanel(view.findViewById(R.id.tv_builtin_notice), context, true);
        ThemedStyler.primaryButton(btnSave, context);
        ThemedStyler.primaryButton(btnDuplicate, context);
        // 「还原」是次要操作：用描边样式，和实心的「保存」区分主次。
        // 之前漏了这个按钮，它一直是系统默认外观，换深色主题时特别突兀。
        ThemedStyler.outlineButton(btnRevert, context);

        // 分组标签：信息 / 资源 / 字号 / 形状 / 浅色 / 深色
        TabLayout tabPalette = view.findViewById(R.id.tab_palette);
        ThemedStyler.tabsOnPanel(tabPalette, context);
        tabPalette.addTab(tabPalette.newTab().setText(R.string.theme_editor_tab_info));
        tabPalette.addTab(tabPalette.newTab().setText(R.string.theme_editor_tab_assets));
        tabPalette.addTab(tabPalette.newTab().setText(R.string.theme_editor_tab_typography));
        tabPalette.addTab(tabPalette.newTab().setText(R.string.theme_editor_tab_shape));
        tabPalette.addTab(tabPalette.newTab().setText(R.string.theme_editor_tab_light));
        tabPalette.addTab(tabPalette.newTab().setText(R.string.theme_editor_tab_dark));
        tabPalette.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                showPane(tab.getPosition());
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {
            }

            @Override
            public void onTabReselected(TabLayout.Tab tab) {
            }
        });

        btnSave.setOnClickListener(v -> save());
        btnRevert.setOnClickListener(v -> revert());
        btnDuplicate.setOnClickListener(v -> showDuplicateDialog());

        loadCurrentTheme();
    }

    // ------------------------------------------------------------ 加载

    /**
     * 切换编辑器分组。
     *
     * <p>浅色 / 深色两页共用同一个容器，靠 {@code editingSection} 决定渲染哪套色板 ——
     * 两套色板的键名一致、行数一样，没有必要维护两份视图。
     */
    private void showPane(int position) {
        if (paneInfo == null) {
            return;
        }
        paneInfo.setVisibility(position == TAB_INFO ? View.VISIBLE : View.GONE);
        paneAssets.setVisibility(position == TAB_ASSETS ? View.VISIBLE : View.GONE);
        paneTypography.setVisibility(position == TAB_TYPOGRAPHY ? View.VISIBLE : View.GONE);
        paneShape.setVisibility(position == TAB_SHAPE ? View.VISIBLE : View.GONE);
        boolean colors = position == TAB_LIGHT || position == TAB_DARK;
        paneColors.setVisibility(colors ? View.VISIBLE : View.GONE);

        if (colors) {
            editingSection = position == TAB_DARK
                    ? ThemeManifestEditor.SECTION_COLORS_DARK
                    : ThemeManifestEditor.SECTION_COLORS;
            rebuildColorRows();
        }
        // 切页后回到顶部，否则会停在上一页的滚动位置
        if (scrollEditor != null) {
            scrollEditor.scrollTo(0, 0);
        }
        refreshPreview();
    }

    private static final int TAB_INFO = 0;
    private static final int TAB_ASSETS = 1;
    private static final int TAB_TYPOGRAPHY = 2;
    private static final int TAB_SHAPE = 3;
    private static final int TAB_LIGHT = 4;
    private static final int TAB_DARK = 5;

    private void loadCurrentTheme() {
        themeName = Settings.getCustomTheme();
        File manifest = manifestFile();
        originalManifest = readFile(manifest);
        workingManifest = originalManifest;

        tvEditingTheme.setText(getString(R.string.theme_editor_editing, themeName));

        // 内置主题：只读 + 引导新增副本。
        // 它们是随 APK 分发的资源，允许编辑会导致「用户改了、更新时又被覆盖」，
        // 比直接禁止更让人困惑。
        boolean builtIn = BuiltInThemes.isBuiltIn(themeName);
        boxBuiltinNotice.setVisibility(builtIn ? View.VISIBLE : View.GONE);
        btnSave.setVisibility(builtIn ? View.GONE : View.VISIBLE);

        rebuildColorRows();
        rebuildNumberRows();
        rebuildMetaRows();
        rebuildAssetRows();
        // 默认停在「信息」页：它是主题最基础的信息，也是新用户最该先看的地方
        showPane(TAB_INFO);

        // 给本页所有可点控件挂上主题音效。
        // NButton 只覆盖主界面那几个大按钮；主题页/编辑器里的按钮是普通
        // TextView/Button，主题包里配的 click 音效对它们此前完全没生效。
        if (getView() != null) {
            com.widget.noname.theme.SoundEffects.attachClickSounds(getView());
        }

        maybeShowTutorial();
    }

    /**
     * 首次进入编辑器时展示新手教程。
     *
     * <p>编辑器页签多、概念多（浅色/深色两套色板、内置主题只读、
     * 副本机制），没有引导的话用户很容易在「改了没反应」上卡住 ——
     * 最常见的就是只改了深色页却以为是全局生效。
     */
    private void maybeShowTutorial() {
        Context context = getContext();
        if (context == null) {
            return;
        }
        if (com.widget.noname.tutorial.TutorialDirector.isCompleted(
                context, com.widget.noname.common.util.TutorialConstant
                        .TUTORIAL_IN_FUNCTION_THEME_THEME_EDITOR)) {
            return;
        }
        // 延迟一点：等页签与预览都构建完，教程浮在内容之上才不显得突兀
        if (getView() != null) {
            getView().postDelayed(this::showTutorial, 600);
        }
    }

    private void showTutorial() {
        if (!isAdded() || getContext() == null) {
            return;
        }
        com.widget.noname.tutorial.Tutorial tutorial = com.widget.noname.tutorial.Tutorial
                .builder(com.widget.noname.common.util.TutorialConstant
                                .TUTORIAL_IN_FUNCTION_THEME_THEME_EDITOR,
                        com.widget.noname.function.functionlibrary.R.string
                                .tutorial_page_theme_editor)
                .markdown(com.widget.noname.function.functionlibrary.R.string
                        .tutorial_theme_editor_01)
                .markdown(com.widget.noname.function.functionlibrary.R.string
                        .tutorial_theme_editor_02)
                .markdown(com.widget.noname.function.functionlibrary.R.string
                        .tutorial_theme_editor_03)
                .markdown(com.widget.noname.function.functionlibrary.R.string
                        .tutorial_theme_editor_04)
                .build();
        com.widget.noname.tutorial.TutorialDirector
                .build(requireContext(), tutorial, null)
                .show();
    }

    @NonNull
    private File manifestFile() {
        return new File(new File(requireContext().getFilesDir(), ThemeIntegrity.THEME_PACKAGE_DIR),
                themeName + File.separator + "manifest.json");
    }

    @Nullable
    private static String readFile(@NonNull File file) {
        if (!file.isFile()) {
            return null;
        }
        try {
            return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return null;
        }
    }

    // ------------------------------------------------------ 颜色行

    private void rebuildColorRows() {
        Context context = requireContext();
        boxColors.removeAllViews();
        colorRows.clear();

        if (workingManifest == null) {
            TextView tv = new TextView(context);
            tv.setText(R.string.theme_editor_not_theme_pack);
            ThemedStyler.textOnPanel(tv, context, true);
            boxColors.addView(tv);
            setEditingEnabled(false);
            return;
        }
        setEditingEnabled(true);

        for (String[] pair : wiredColorKeys()) {
            String key = pair[0];
            String labelRes = pair[1];
            View row = LayoutInflater.from(context).inflate(R.layout.item_theme_color, boxColors, false);
            TextView tvKey = row.findViewById(R.id.tv_color_key);
            TextView tvLabel = row.findViewById(R.id.tv_color_label);
            TextView tvValue = row.findViewById(R.id.tv_color_value);
            View swatch = row.findViewById(R.id.view_swatch);
            ColorSlider slider = row.findViewById(R.id.slider_color);
            android.widget.SeekBar seekAlpha = row.findViewById(R.id.seek_alpha);
            TextView tvAlphaLabel = row.findViewById(R.id.tv_alpha_label);
            TextView tvAlphaValue = row.findViewById(R.id.tv_alpha_value);
            android.widget.SeekBar seekLightness = row.findViewById(R.id.seek_lightness);
            TextView tvLightnessLabel = row.findViewById(R.id.tv_lightness_label);
            TextView tvLightnessValue = row.findViewById(R.id.tv_lightness_value);

            tvKey.setText(key);
            tvLabel.setText(labelText(labelRes));
            ThemedStyler.textOnPanel(tvKey, context);
            ThemedStyler.textOnPanel(tvLabel, context, true);
            ThemedStyler.textOnPanel(tvValue, context, true);
            ThemedStyler.textOnPanel(tvAlphaLabel, context, true);
            ThemedStyler.textOnPanel(tvAlphaValue, context, true);
            ThemedStyler.textOnPanel(tvLightnessLabel, context, true);
            ThemedStyler.textOnPanel(tvLightnessValue, context, true);

            String raw = ThemeManifestEditor.rawValue(workingManifest, editingSection, key);
            renderSwatch(swatch, tvValue, raw);
            // 滑杆初始位置取「当前实际生效的颜色」：raw 为空或为 @引用时，
            // 都要落到真实色值上，否则滑杆会停在无关位置。
            int initial = resolveOrFallback(key);
            slider.setColor(initial);
            int initialAlpha = (initial >>> 24) & 0xFF;
            seekAlpha.setProgress(initialAlpha);
            tvAlphaValue.setText(String.valueOf(initialAlpha));
            seekLightness.setProgress(lightnessToProgress(slider.getLightness()));
            tvLightnessValue.setText(String.valueOf(
                    Math.round(slider.getLightness() * 100)));

            // 滑杆常驻，拖动即生效。setColor 不会回调，所以初始化不会误写。
            slider.setOnColorChangedListener(color -> {
                String hex = ThemeManifestEditor.toHex(color);
                workingManifest = ThemeManifestEditor.putColor(
                        workingManifest, editingSection, key, color);
                tvValue.setText(hex);
                renderSwatch(swatch, tvValue, hex);
                int a = (color >>> 24) & 0xFF;
                seekAlpha.setProgress(a);
                tvAlphaValue.setText(String.valueOf(a));
                seekLightness.setProgress(lightnessToProgress(slider.getLightness()));
                tvLightnessValue.setText(String.valueOf(
                        Math.round(slider.getLightness() * 100)));
                refreshPreview();
            });

            // 明度：这条原本是色条下面那条「白到黑」的小条，没有任何文字说明，
            // 用户认不出来是什么。现在独立成带标签的滑杆。
            seekLightness.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(android.widget.SeekBar bar, int progress, boolean fromUser) {
                    if (!fromUser) {
                        return;
                    }
                    float l = progressToLightness(progress);
                    slider.setLightnessSilently(l);
                    int color = slider.getColor();
                    String hex = ThemeManifestEditor.toHex(color);
                    workingManifest = ThemeManifestEditor.putColor(
                            workingManifest, editingSection, key, color);
                    tvValue.setText(hex);
                    tvLightnessValue.setText(String.valueOf(Math.round(l * 100)));
                    renderSwatch(swatch, tvValue, hex);
                    refreshPreview();
                }

                @Override
                public void onStartTrackingTouch(android.widget.SeekBar bar) {
                    bar.getParent().requestDisallowInterceptTouchEvent(true);
                }

                @Override
                public void onStopTrackingTouch(android.widget.SeekBar bar) {
                    bar.getParent().requestDisallowInterceptTouchEvent(false);
                }
            });

            // 透明度：单独一条滑杆。
            // 没有它的话，surface_panel 这种 #66xxxxxx 的半透明面板色
            // 用户完全没法改 alpha，碰一下色条就变成不透明。
            seekAlpha.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(android.widget.SeekBar bar, int progress, boolean fromUser) {
                    if (!fromUser) {
                        return;
                    }
                    int rgba = (progress << 24) | (slider.getColor() & 0x00FFFFFF);
                    slider.setAlphaSilently(progress);
                    String hex = ThemeManifestEditor.toHex(rgba);
                    workingManifest = ThemeManifestEditor.putColor(
                            workingManifest, editingSection, key, rgba);
                    tvValue.setText(hex);
                    tvAlphaValue.setText(String.valueOf(progress));
                    renderSwatch(swatch, tvValue, hex);
                    refreshPreview();
                }

                @Override
                public void onStartTrackingTouch(android.widget.SeekBar bar) {
                    bar.getParent().requestDisallowInterceptTouchEvent(true);
                }

                @Override
                public void onStopTrackingTouch(android.widget.SeekBar bar) {
                    bar.getParent().requestDisallowInterceptTouchEvent(false);
                }
            });

            boxColors.addView(row);
            colorRows.put(key, row);
        }
    }

    /**
     * 明度 0..1 ↔ 滑杆进度 0..100。
     *
     * <p>映射区间是 [MIN_LIGHTNESS, MAX_LIGHTNESS] 而不是 [0, 1]：
     * 贴到纯黑/纯白后滑杆会落在最边缘，用户几乎拖不回来。区间收窄后，
     * 两端仍然「接近」黑白，但都能精确调回。
     */
    private static int lightnessToProgress(float l) {
        float span = com.widget.noname.function.functiontheme.widget.ColorSlider.MAX_LIGHTNESS
                - com.widget.noname.function.functiontheme.widget.ColorSlider.MIN_LIGHTNESS;
        float ratio = (l - com.widget.noname.function.functiontheme.widget.ColorSlider.MIN_LIGHTNESS)
                / span;
        return Math.max(0, Math.min(100, Math.round(ratio * 100)));
    }

    private static float progressToLightness(int progress) {
        float span = com.widget.noname.function.functiontheme.widget.ColorSlider.MAX_LIGHTNESS
                - com.widget.noname.function.functiontheme.widget.ColorSlider.MIN_LIGHTNESS;
        return com.widget.noname.function.functiontheme.widget.ColorSlider.MIN_LIGHTNESS
                + span * Math.max(0, Math.min(100, progress)) / 100f;
    }

    /** 色块与数值的显示：引用原样显示 @xxx，字面值显示色块 */
    private void renderSwatch(@NonNull View swatch, @NonNull TextView tvValue, @Nullable String raw) {
        tvValue.setText(raw == null ? "—" : raw);
        int color;
        if (raw == null) {
            color = Color.TRANSPARENT;
        } else if (raw.startsWith("@")) {
            // 引用：画出它当前解析到的颜色，让用户知道实际效果
            Integer resolved = resolveReference(raw);
            color = resolved != null ? resolved : Color.TRANSPARENT;
        } else {
            color = safeParse(raw);
        }
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(ThemedStyler.dp(requireContext(), 6));
        bg.setColor(color);
        bg.setStroke((int) ThemedStyler.dp(requireContext(), 1), 0x33FFFFFF);
        swatch.setBackground(bg);
    }

    @Nullable
    private Integer resolveReference(@NonNull String raw) {
        String key = raw.substring(1);
        String value = ThemeManifestEditor.rawValue(workingManifest, editingSection, key);
        if (value == null || value.startsWith("@")) {
            value = ThemeManifestEditor.rawValue(workingManifest,
                    ThemeManifestEditor.SECTION_COLORS, key);
        }
        return value == null ? null : safeParse(value);
    }

    private static int safeParse(@NonNull String hex) {
        try {
            return Color.parseColor(hex.trim());
        } catch (Exception e) {
            return Color.TRANSPARENT;
        }
    }

    /**
     * 某个键「当前实际生效的颜色」：字面色直接用，{@code @引用}就解析它，
     * 都没有时退回主色。滑杆初始位置用它。
     */
    private int resolveOrFallback(@NonNull String key) {
        String raw = ThemeManifestEditor.rawValue(workingManifest, editingSection, key);
        if (raw != null && !raw.startsWith("@")) {
            return safeParse(raw);
        }
        Integer ref = raw != null ? resolveReference(raw) : null;
        return ref != null ? ref : 0xFF3F77AD;
    }

    // ------------------------------------------------------ 数值行


    private void rebuildNumberRows() {
        // numberRows 只是按 key 记着行视图（目前无人读，留着给以后的「跳转到某项」用）。
        // 两个容器共用这张表，所以只在第一个容器构建前清空一次。
        numberRows.clear();
        rebuildNumberRows(SHAPE_KEYS, boxNumbers);
        rebuildNumberRows(TYPOGRAPHY_KEYS, boxTypography);
    }

    private void rebuildNumberRows(@NonNull Object[][] specs, @NonNull LinearLayout container) {
        Context context = requireContext();
        container.removeAllViews();
        if (workingManifest == null) {
            return;
        }        for (Object[] spec : specs) {
            String section = (String) spec[0];
            String key = (String) spec[1];
            String label = (String) spec[2];
            float min = (Float) spec[3];
            float max = (Float) spec[4];

            View row = LayoutInflater.from(context).inflate(R.layout.item_theme_number, container, false);
            TextView tvKey = row.findViewById(R.id.tv_number_key);
            TextView tvValue = row.findViewById(R.id.tv_number_value);
            android.widget.SeekBar slider = row.findViewById(R.id.slider_number);

            tvKey.setText(label);
            ThemedStyler.textOnPanel(tvKey, context);
            ThemedStyler.textOnPanel(tvValue, context, true);

            // SeekBar 只有整数进度，用「(值 - min)」做刻度
            int steps = Math.round(max - min);
            slider.setMax(Math.max(1, steps));

            String raw = ThemeManifestEditor.rawValue(workingManifest, section, key);
            float current;
            try {
                current = raw == null ? min : Float.parseFloat(raw);
            } catch (Exception e) {
                current = min;
            }
            current = Math.max(min, Math.min(max, current));
            slider.setProgress(Math.round(current - min));

            // 和色条一样：按下就独占这一串事件。
            // 不加的话，手指在滑动时稍微偏一点，事件会被父 ScrollView 或
            // 相邻的其他滑条抢走，表现为「拖 A 却把 B 改了」。
            slider.setOnTouchListener((v, e) -> {
                switch (e.getActionMasked()) {
                    case android.view.MotionEvent.ACTION_DOWN:
                    case android.view.MotionEvent.ACTION_MOVE:
                        v.getParent().requestDisallowInterceptTouchEvent(true);
                        break;
                    case android.view.MotionEvent.ACTION_UP:
                    case android.view.MotionEvent.ACTION_CANCEL:
                        v.getParent().requestDisallowInterceptTouchEvent(false);
                        break;
                    default:
                        break;
                }
                return false;
            });
            tvValue.setText(String.valueOf(Math.round(current)));

            slider.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(android.widget.SeekBar sb, int progress, boolean fromUser) {
                    int value = Math.round(min) + progress;
                    tvValue.setText(String.valueOf(value));
                    if (!fromUser) {
                        return;
                    }
                    workingManifest = ThemeManifestEditor.putNumber(
                            workingManifest, section, key, value);
                    refreshPreview();
                }

                @Override
                public void onStartTrackingTouch(android.widget.SeekBar sb) {
                }

                @Override
                public void onStopTrackingTouch(android.widget.SeekBar sb) {
                }
            });
            // ⚠️ 必须加到传进来的 container，不能写死 boxNumbers：
            // 写死的话字号行会全部跑到形状页，字号页永远是空的。
            container.addView(row);
            numberRows.put(key, row);
        }
    }

    // ------------------------------------------------------ 主题信息

    /** 描述 / 作者 / 版本号 / 最低应用版本 */
    private void rebuildMetaRows() {
        Context context = requireContext();
        boxMeta.removeAllViews();
        if (workingManifest == null) {
            return;
        }
        addMetaRow(context, R.string.theme_editor_meta_description, "description");
        addMetaRow(context, R.string.theme_editor_meta_author, "author");
        addMetaRow(context, R.string.theme_editor_meta_version, "version");
        addMetaRow(context, R.string.theme_editor_meta_min_version, "minVersionName");
    }

    private void addMetaRow(@NonNull Context context, int labelRes, @NonNull String key) {
        String current = ThemeManifestEditor.topLevelValue(workingManifest, key);
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        int pv = (int) ThemedStyler.dp(context, 8);
        row.setPadding(0, pv, 0, pv);
        row.setClickable(true);
        row.setFocusable(true);

        TextView tvLabel = new TextView(context);
        tvLabel.setText(labelRes);
        tvLabel.setTextSize(14);
        ThemedStyler.textOnPanel(tvLabel, context);
        row.addView(tvLabel, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView tvValue = new TextView(context);
        tvValue.setTextSize(13);
        tvValue.setText(current == null || current.isEmpty() ? "—" : current);
        tvValue.setGravity(android.view.Gravity.END);
        ThemedStyler.textOnPanel(tvValue, context, true);
        row.addView(tvValue);

        row.setTag(tvValue);
        row.setOnClickListener(v -> {
            com.kongzue.dialogx.dialogs.InputDialog dlg =
                    com.kongzue.dialogx.dialogs.InputDialog.show(
                            context.getString(labelRes), "", "");
            // ⚠️ show(title, message, third) 的第三个参数是**占位提示**，不是预填值。
            // 之前把当前值传在这里，看起来像填好了，其实那是灰字提示，
            // 一点就消失、点确定还会拿到空串。预填必须用 setInputText。
            dlg.setInputText(current == null ? "" : current);
            // 同上：必须显式给按钮文案，否则按钮会显示输入框里的当前值
            dlg.setOkButton(getString(android.R.string.ok), (d, view, text) -> {
                String trimmed = text == null ? "" : text.trim();
                String error = metaError(key, trimmed);
                if (error != null) {
                    tip(error).iconError().show();
                    return false;
                }
                String saved = trimmed.isEmpty() ? null : trimmed;
                workingManifest = ThemeManifestEditor.putText(workingManifest, key, saved);
                tvValue.setText(saved == null ? "—" : saved);
                refreshPreview();
                return false;
            });
            dlg.show();
        });
        boxMeta.addView(row);
    }

    @Nullable
    private static String metaError(@NonNull String key, @NonNull String value) {
        switch (key) {
            case "description":
                return ThemeMeta.descriptionError(value);
            case "author":
                return ThemeMeta.authorError(value);
            case "version":
                return ThemeMeta.versionError(value);
            case "minVersionName":
                // 必须是合法版本号，否则比较结果没有意义
                return ThemeMeta.versionError(value);
            default:
                return null;
        }
    }

    // ------------------------------------------------------------ 资源

    /**
     * 资源区：背景图（多张）/ 应用图标 / 预览图（多张）/ 启动视频。
     *
     * <p>背景图与预览图都是「可以有很多张」的，所以做成列表 + 逐项删除，
     * 而不是只显示第一个文件名 —— 那样用户既看不出有几张，也没法删。
     */
    private void rebuildAssetRows() {
        Context context = requireContext();
        boxAssets.removeAllViews();
        if (workingManifest == null) {
            return;
        }

        addMultiImageSection(context, R.string.theme_editor_asset_background,
                R.string.theme_editor_background_hint,
                "assets/images/background", ASSET_BACKGROUND);
        buildIconSection(context);
        addMultiImageSection(context, R.string.theme_editor_asset_preview,
                R.string.theme_editor_preview_hint,
                "preview", ASSET_PREVIEW);
        addVideoSection(context);
        addFileSection(context, R.string.theme_editor_asset_font,
                R.string.theme_editor_asset_font_hint,
                "assets/fonts", R.string.theme_editor_asset_pick_font, ASSET_FONT);

        addSoundSection(context);

        // 动态创建的资源行也要有音效（attachClickSounds 内部会跳过已挂过的）
        if (getView() != null) {
            com.widget.noname.theme.SoundEffects.attachClickSounds(getView());
        }
        // 音效暂不提供上传：审计发现 sounds 段只有 success 一个真实播放点，
        // click / error 都没接上。给了入口用户传了不响，反而像 bug。
        // 等播放点补齐再把它加回来。
    }

    private static final int ASSET_BACKGROUND = 1;
    private static final int ASSET_PREVIEW = 2;
    private static final int ASSET_VIDEO = 3;
    private static final int ASSET_ICON = 4;
    private static final int ASSET_FONT = 5;
    private static final int ASSET_SOUND = 6;
    private static final int ASSET_AUDIO = 7;

    /**
     * 音效区：click / success / error 三个键各一行，可上传、试听、清除。
     *
     * <p>键是约定的固定集合（见 {@link com.widget.noname.theme.SoundEffects}），
     * 所以这里按固定顺序渲染，不读目录里有什么 —— 目录里可能有孤儿文件
     * （比如从旧版本继承来的），不该出现在界面上。
     */
    private void addSoundSection(@NonNull Context context) {
        boxAssets.addView(sectionTitle(context, R.string.theme_editor_asset_sounds,
                R.string.theme_editor_asset_sounds_hint));

        for (String key : com.widget.noname.theme.SoundEffects.allKeys()) {
            boxAssets.addView(soundRow(context, key));
        }
    }

    @NonNull
    private View soundRow(@NonNull Context context, @NonNull String key) {
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        int pt = (int) ThemedStyler.dp(context, 8);
        int pb = (int) ThemedStyler.dp(context, 6);
        box.setPadding(0, pt, 0, pb);

        // 第一行：键名 + 说明
        TextView name = new TextView(context);
        name.setText(com.widget.noname.theme.SoundEffects.label(key));
        name.setTextSize(14);
        ThemedStyler.textOnPanel(name, context);
        box.addView(name);

        TextView desc = new TextView(context);
        desc.setText(com.widget.noname.theme.SoundEffects.description(key));
        desc.setTextSize(11);
        ThemedStyler.textOnPanel(desc, context, true);
        box.addView(desc);

        // 第二行：当前文件名 + 试听 + 选择
        LinearLayout actions = new LinearLayout(context);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(android.view.Gravity.CENTER_VERTICAL);

        String rel = ThemeManifestEditor.rawValue(
                workingManifest, ThemeManifestEditor.SECTION_SOUNDS, key);
        TextView value = new TextView(context);
        value.setTextSize(12);
        value.setText(rel == null || rel.isEmpty()
                ? getString(R.string.theme_editor_sound_none) : fileNameOf(rel));
        ThemedStyler.textOnPanel(value, context, true);
        actions.addView(value, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (rel != null && !rel.isEmpty()) {
            TextView tryBtn = new TextView(context);
            tryBtn.setText(R.string.theme_editor_sound_try);
            tryBtn.setTextSize(12);
            tryBtn.setTextColor(ThemeResolver.Style.textOnPanel(context));
            tryBtn.setBackground(ThemedStyler.primaryButtonBackground(context,
                    ThemeResolver.Style.primary(context)));
            int hp = (int) ThemedStyler.dp(context, 10);
            int vp = (int) ThemedStyler.dp(context, 4);
            tryBtn.setPadding(hp, vp, hp, vp);
            tryBtn.setClickable(true);
            // 试听自己放音，不让全局挂载再放一次
            com.widget.noname.theme.SoundEffects.markAudioSelfHandled(tryBtn);
            tryBtn.setOnClickListener(v -> {
                // 静音时试听必然没声音。不提示用户会以为音效文件坏了，
                // 反复重传也没用 —— 明确告诉他是手机静音了。
                if (com.widget.noname.theme.SoundEffects.isDeviceMuted(v.getContext())) {
                    tip(getString(R.string.theme_editor_sound_muted)).iconError().show();
                    return;
                }
                com.widget.noname.theme.SoundEffects.play(v.getContext(), key);
            });
            LinearLayout.LayoutParams tryLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tryLp.rightMargin = (int) ThemedStyler.dp(context, 6);
            actions.addView(tryBtn, tryLp);
        }

        TextView pick = new TextView(context);
        pick.setText(R.string.theme_editor_asset_pick_audio);
        pick.setTextSize(12);
        pick.setTextColor(ThemeResolver.Style.textOnPanel(context));
        pick.setBackground(ThemedStyler.primaryButtonBackground(context,
                ThemeResolver.Style.primary(context)));
        int hp = (int) ThemedStyler.dp(context, 10);
        int vp = (int) ThemedStyler.dp(context, 4);
        pick.setPadding(hp, vp, hp, vp);
        pick.setClickable(true);
        pick.setOnClickListener(v -> {
            // 记住点的是哪个键，onActivityResult 里要用
            pendingSoundKey = key;
            pickFile(ASSET_SOUND);
        });
        actions.addView(pick);

        box.addView(actions);
        return box;
    }

    /** 从相对路径取文件名，界面上只显示文件名即可 */
    @NonNull
    private static String fileNameOf(@NonNull String rel) {
        int slash = rel.lastIndexOf('/');
        return slash >= 0 ? rel.substring(slash + 1) : rel;
    }

    /** 正在上传的音效键；null 表示这次不是上传音效 */
    @Nullable
    private String pendingSoundKey;


    /** 单文件资源（字体、音效）：多张也无妨，逐条列出并可删 */
    private void addFileSection(@NonNull Context context, int titleRes, int hintRes,
                                @NonNull String subDir, int pickTextRes, int kind) {
        List<String> files = ThemePackageStore.listFiles(context, themeName, subDir);
        boxAssets.addView(sectionTitle(context, titleRes, hintRes));
        if (files.isEmpty()) {
            TextView empty = new TextView(context);
            empty.setText(R.string.theme_editor_asset_empty);
            empty.setTextSize(12);
            ThemedStyler.textOnPanel(empty, context, true);
            int p = (int) ThemedStyler.dp(context, 4);
            empty.setPadding(p, p, 0, p);
            boxAssets.addView(empty);
        } else {
            for (String name : files) {
                boxAssets.addView(fileRow(context, name, subDir, kind));
            }
        }
        boxAssets.addView(actionButton(context, pickTextRes,
                kind == ASSET_FONT ? ASSET_FONT : ASSET_AUDIO));
    }

    /** 一段带标题、说明、文件列表与上传按钮的资源区 */
    private void addMultiImageSection(@NonNull Context context, int titleRes, int hintRes,
                                      @NonNull String subDir, int kind) {
        List<String> files = ThemePackageStore.listFiles(context, themeName, subDir);

        boxAssets.addView(sectionTitle(context, titleRes, hintRes));
        if (files.isEmpty()) {
            TextView empty = new TextView(context);
            empty.setText(R.string.theme_editor_asset_empty);
            empty.setTextSize(12);
            ThemedStyler.textOnPanel(empty, context, true);
            int p = (int) ThemedStyler.dp(context, 4);
            empty.setPadding(p, p, 0, p);
            boxAssets.addView(empty);
        } else {
            for (String name : files) {
                boxAssets.addView(fileRow(context, name, subDir, kind));
            }
        }
        boxAssets.addView(actionButton(context, R.string.theme_editor_asset_pick_image, kind));
    }

    /** 已有文件的一行：文件名 + 删除。主界面背景图额外标出「使用中」的那张 */
    @NonNull
    private View fileRow(@NonNull Context context, @NonNull String name,
                         @NonNull String subDir, int kind) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        int pv = (int) ThemedStyler.dp(context, 4);
        row.setPadding((int) ThemedStyler.dp(context, 8), pv, 0, pv);

        TextView tv = new TextView(context);
        StringBuilder label = new StringBuilder(name);
        if (kind == ASSET_BACKGROUND) {
            // 让用户知道现在主界面用的是哪一张
            String active = new com.widget.noname.Settings.ThemeSettings(themeName)
                    .getCustomBackgroundPath();
            if (name.equals(active)) {
                label.append("  ").append(getString(R.string.theme_editor_active));
            }
        }
        tv.setText(label.toString());
        tv.setTextSize(12);
        ThemedStyler.textOnPanel(tv, context, true);
        row.addView(tv, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView del = new TextView(context);
        del.setText(R.string.theme_editor_delete);
        del.setTextSize(12);
        int hp = (int) ThemedStyler.dp(context, 8);
        int vp2 = (int) ThemedStyler.dp(context, 2);
        del.setPadding(hp, vp2, hp, vp2);
        del.setTextColor(ThemeResolver.Style.primary(context));
        del.setClickable(true);
        del.setOnClickListener(v -> confirmDelete(subDir, name, kind));
        row.addView(del);
        return row;
    }

    private void confirmDelete(@NonNull String subDir, @NonNull String name, int kind) {
        com.kongzue.dialogx.dialogs.MessageDialog.show(
                        getString(R.string.theme_editor_delete), name)
                .setCancelButton(android.R.string.cancel)
                .setOkButton(android.R.string.ok, (dialog, v) -> {
                    boolean ok;
                    if (kind == ASSET_BACKGROUND) {
                        // 背景图有固定命名约定，删除后要重新编号补洞
                        ok = ThemePackageStore.deleteBackground(requireContext(), themeName, name);
                    } else {
                        ok = ThemePackageStore.deleteFile(requireContext(), themeName, subDir, name);
                    }
                    if (ok) {
                        tip(getString(R.string.theme_editor_deleted, name)).iconSuccess().show();
                    }
                    rebuildAssetRows();
                    refreshPreview();
                    return false;
                })
                .show();
    }

    /** 应用图标：标题 + 说明 + 图标候选 */
    private void buildIconSection(@NonNull Context context) {
        boxAssets.addView(sectionTitle(context, R.string.theme_editor_asset_icon,
                R.string.theme_editor_icon_hint));
        LinearLayout boxIcons = new LinearLayout(context);
        boxIcons.setOrientation(LinearLayout.HORIZONTAL);
        int pv = (int) ThemedStyler.dp(context, 6);
        boxIcons.setPadding(0, pv, 0, pv);
        boxAssets.addView(boxIcons);
        buildIconPicker(context, boxIcons);
    }

    private void buildIconPicker(@NonNull Context context, @NonNull LinearLayout boxIcons) {
        boxIcons.removeAllViews();
        String currentIcon = ThemeManifestEditor.topLevelValue(workingManifest, "icon");
        for (String iconName : com.widget.noname.theme.IconChoices.names()) {
            int resId = IconChoices.resolve(context, iconName);
            if (resId == 0) {
                continue;
            }
            LinearLayout item = new LinearLayout(context);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
            int margin = (int) ThemedStyler.dp(context, 6);
            LinearLayout.LayoutParams itemLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            itemLp.rightMargin = margin;

            ImageView iv = new ImageView(context);
            int size = (int) ThemedStyler.dp(context, 40);
            iv.setLayoutParams(new LinearLayout.LayoutParams(size, size));
            iv.setImageResource(resId);
            // 选中的正常显示，未选中的淡一点，但不要淡到看不清 ——
            // 之前只有图标没有文字，用户不知道这排东西是干什么的
            iv.setAlpha(iconName.equals(currentIcon) ? 1f : 0.5f);
            item.addView(iv);

            TextView name = new TextView(context);
            name.setText(IconChoices.label(iconName));
            name.setTextSize(9);
            name.setMaxWidth(size);
            name.setGravity(android.view.Gravity.CENTER);
            ThemedStyler.textOnPanel(name, context, true);
            item.addView(name);

            item.setClickable(true);
            item.setOnClickListener(v -> {
                workingManifest = ThemeManifestEditor.putText(workingManifest, "icon", iconName);
                // 必须整体重建资源区，不能只调 buildIconSection：
                // 那个方法每次都会往 boxAssets 再追加一套「应用图标」标题 + 图标行，
                // 旧的不删。结果点几次就叠几份，用户看到的是最上面那份旧状态 ——
                // 表现为「选了图标但透明度没变」。
                rebuildAssetRows();
                refreshPreview();
                tip(getString(R.string.theme_editor_asset_imported, iconName)).show();
            });
            boxIcons.addView(item, itemLp);
        }
    }

    /** 启动视频：只有一个，显示文件名 + 选择 */
    private void addVideoSection(@NonNull Context context) {
        List<String> files = ThemePackageStore.listFiles(context, themeName, "assets/video");
        boxAssets.addView(sectionTitle(context, R.string.theme_editor_asset_splash,
                R.string.theme_editor_splash_hint));
        TextView tv = new TextView(context);
        tv.setText(files.isEmpty() ? getString(R.string.theme_editor_asset_empty) : files.get(0));
        tv.setTextSize(12);
        ThemedStyler.textOnPanel(tv, context, true);
        int p = (int) ThemedStyler.dp(context, 4);
        tv.setPadding((int) ThemedStyler.dp(context, 8), p, 0, p);
        boxAssets.addView(tv);
        boxAssets.addView(actionButton(context, R.string.theme_editor_asset_pick_video, ASSET_VIDEO));
    }

    @NonNull
    private View sectionTitle(@NonNull Context context, int titleRes, int hintRes) {
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        int pt = (int) ThemedStyler.dp(context, 10);
        box.setPadding(0, pt, 0, 0);

        TextView title = new TextView(context);
        title.setText(titleRes);
        title.setTextSize(14);
        ThemedStyler.textOnPanel(title, context);
        box.addView(title);

        TextView hint = new TextView(context);
        hint.setText(hintRes);
        hint.setTextSize(11);
        ThemedStyler.textOnPanel(hint, context, true);
        box.addView(hint);
        return box;
    }

    @NonNull
    private View actionButton(@NonNull Context context, int textRes, int kind) {
        TextView btn = new TextView(context);
        btn.setText(textRes);
        btn.setTextSize(12);
        btn.setTextColor(ThemeResolver.Style.onPrimary(context));
        btn.setBackground(ThemedStyler.primaryButtonBackground(context,
                ThemeResolver.Style.primary(context)));
        int hp = (int) ThemedStyler.dp(context, 12);
        int vp = (int) ThemedStyler.dp(context, 6);
        btn.setPadding(hp, vp, hp, vp);
        btn.setClickable(true);
        btn.setOnClickListener(v -> pickFile(kind));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        int mt = (int) ThemedStyler.dp(context, 6);
        lp.topMargin = mt;
        btn.setLayoutParams(lp);
        return btn;
    }

    // ------------------------------------------------------ 文件选择

    private static final int REQUEST_PICK_IMAGE = 4101;
    private static final int REQUEST_PICK_FILE = 4102;
    /** 待导入的类型，onActivityResult 里用 */
    private int pendingAssetKind = 0;

    private void pickFile(int kind) {
        if (!BuiltInThemes.isEditable(themeName)) {
            tip(R.string.theme_editor_builtin_readonly).iconError().show();
            return;
        }
        pendingAssetKind = kind;
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        switch (kind) {
            case ASSET_VIDEO:
                intent.setType("video/*");
                break;
            case ASSET_AUDIO:
                intent.setType("audio/*");
                break;
            case ASSET_FONT:
                // ttf/otf 没有统一 MIME，用 */* 再在代码里按扩展名筛
                intent.setType("*/*");
                break;
            default:
                intent.setType("image/*");
                break;
        }
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        // 图片允许多选，一次传好几张（视频/音频/字体是单个）
        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,
                kind == ASSET_BACKGROUND || kind == ASSET_PREVIEW);
        int request = (kind == ASSET_VIDEO || kind == ASSET_AUDIO || kind == ASSET_FONT)
                ? REQUEST_PICK_FILE : REQUEST_PICK_IMAGE;
        try {
            startActivityForResult(intent, request);
        } catch (ActivityNotFoundException e) {
            tip("未找到文件管理器").iconError().show();
        }
    }

    @Override
    public void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != android.app.Activity.RESULT_OK || data == null) {
            return;
        }
        if (requestCode != REQUEST_PICK_IMAGE && requestCode != REQUEST_PICK_FILE) {
            return;
        }
        final int kind = pendingAssetKind;
        Context context = requireContext();

        // 多选时 data.getData() 是空的，要遍历 clipData
        List<android.net.Uri> uris = new java.util.ArrayList<>();
        android.content.ClipData clip = data.getClipData();
        if (clip != null) {
            for (int i = 0; i < clip.getItemCount(); i++) {
                android.net.Uri u = clip.getItemAt(i).getUri();
                if (u != null) {
                    uris.add(u);
                }
            }
        } else if (data.getData() != null) {
            uris.add(data.getData());
        }
        if (uris.isEmpty()) {
            return;
        }

        int success = 0;
        String lastError = null;
        for (android.net.Uri uri : uris) {
            try {
                String name = queryDisplayName(context, uri);
                String saved;
                try (InputStream in = context.getContentResolver().openInputStream(uri)) {
                    if (in == null) {
                        throw new IOException("无法读取所选文件");
                    }
                    switch (kind) {
                        case ASSET_BACKGROUND:
                            // 背景图必须按 0/1/2… 编号，导入识别依赖 0.jpg
                            saved = ThemePackageStore.addBackground(context, themeName, in, name);
                            // 第一张自动设为当前背景，保证「传了就能看到」
                            com.widget.noname.Settings.ThemeSettings ts =
                                    new com.widget.noname.Settings.ThemeSettings(themeName);
                            if (ThemePackageStore.listFiles(context, themeName,
                                    "assets/images/background").size() == 1) {
                                ts.setCustomBackgroundPath(saved);
                            }
                            break;
                        case ASSET_PREVIEW:
                            saved = ThemePackageStore.importPreview(context, themeName, in, name);
                            break;
                        case ASSET_FONT:
                            saved = ThemePackageStore.importFont(context, themeName, in, name);
                            break;
                        case ASSET_AUDIO: {
                            // 音效按「键」存，文件名固定为 <键>.<扩展名>，
                            // 并把相对路径写进 manifest 的 sounds 段 ——
                            // 只放文件不写 manifest 的话，播放时根本找不到它。
                            String soundKey = pendingSoundKey;
                            if (soundKey == null) {
                                saved = ThemePackageStore.importSound(
                                        context, themeName, in, name);
                            } else {
                                saved = ThemePackageStore.importSoundFor(
                                        context, themeName, soundKey, in, name);
                                workingManifest = ThemeManifestEditor.putSectionText(
                                        workingManifest,
                                        ThemeManifestEditor.SECTION_SOUNDS, soundKey, saved);
                                // 立即写盘：试听读的是磁盘上的 manifest
                                persistWorkingManifest();
                            }
                            break;
                        }
                        case ASSET_VIDEO:
                        default:
                            saved = ThemePackageStore.importSplashVideo(context, themeName, in, name);
                            new com.widget.noname.Settings.ThemeSettings(themeName)
                                    .setCustomVideoPath(saved);
                            break;
                    }
                }
                success++;
            } catch (Exception e) {
                lastError = e.getMessage();
            }
        }

        if (success > 0) {
            tip(getString(R.string.theme_editor_asset_imported,
                    String.valueOf(success))).iconSuccess().show();
            com.widget.noname.theme.SoundEffects.playSuccess(context);
        } else {
            tip(getString(R.string.theme_editor_asset_import_failed,
                    String.valueOf(lastError))).iconError().show();
            com.widget.noname.theme.SoundEffects.playError(context);
        }
        // 这次的上传处理完了，清掉「正在上传哪个音效键」的标记 ——
        // 不清的话下一次选别的资源会被当成音效上传
        pendingSoundKey = null;
        rebuildAssetRows();
        refreshPreview();
    }

    /**
     * 把 workingManifest 立即写盘。
     *
     * <p>多数编辑是「攒到最后点保存」，但上传音效不行：
     * 试听与播放读的是<b>磁盘上的</b> manifest（经 ThemeResolver），
     * 不落盘的话刚传的音频会「试听不到」，用户会以为上传失败。
     */
    private void persistWorkingManifest() {
        try {
            Files.write(manifestFile().toPath(),
                    workingManifest.getBytes(StandardCharsets.UTF_8));
            originalManifest = workingManifest;
            ThemeIntegrity.markCustomized(requireContext(), themeName);
            ThemeResolver.reload(requireContext());
            // 音效缓存的是旧路径，换文件后要重新按新路径加载
            com.widget.noname.theme.SoundEffects.reloadAndPreload(requireContext());
        } catch (Exception e) {
            android.util.Log.w("ThemeEditor", "音效落盘失败", e);
        }
    }

    @NonNull
    private static String queryDisplayName(@NonNull Context context, @NonNull android.net.Uri uri) {
        try (android.database.Cursor c = context.getContentResolver()
                .query(uri, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) {
                    String n = c.getString(idx);
                    if (n != null && !n.isEmpty()) {
                        return n;
                    }
                }
            }
        } catch (Exception ignored) {
            // 查询失败时退回用路径最后一段
        }
        String path = uri.getLastPathSegment();
        return path == null ? "file" : path;
    }


    /**
     * 重画右侧预览。
     *
     * <p>预览画的是「编辑中的取值」，不是 ThemeResolver 的当前值 ——
     * 否则拖动滑杆时右侧不动，这个页面就没意义了。
     */
    private void refreshPreview() {
        Context context = requireContext();
        boxPreview.removeAllViews();
        if (workingManifest == null) {
            return;
        }

        // 预览只跟着当前色板走：编辑浅色时看浅色效果，切到深色看深色
        int primary = previewColor("primary", 0xFF3F77AD);
        int onPrimary = previewColor("on_primary", 0xFFFFFFFF);
        int surface = previewColor("surface", 0xFFFFFFFF);
        int onSurface = previewColor("on_surface", 0xDE000000);
        int onSurfaceDim = previewColor("on_surface_dim", 0x8A000000);
        int panel = previewColor("surface_panel", 0x66000000);
        int onPanel = previewColor("on_panel", 0xFFFFFFFF);
        int onPanelDim = previewColor("on_panel_dim", 0xB3FFFFFF);
        int divider = previewColor("divider", 0x1F000000);
        int dividerOnPanel = previewColor("divider_on_panel", 0x33FFFFFF);
        int background = previewColor("background", 0xFFFFFFFF);
        int successColor = previewColor("success", 0xFF4CAF50);
        int warningColor = previewColor("warning", 0xFFFF9800);
        int errorColor = previewColor("error", 0xFFF44336);

        float radius = previewNumber(ThemeManifestEditor.SECTION_DIMENS, "corner_radius", 12f);
        float radiusSmall = previewNumber(ThemeManifestEditor.SECTION_DIMENS, "corner_radius_small", 8f);
        float titleSize = previewNumber(ThemeManifestEditor.SECTION_TYPOGRAPHY, "title_size", 17f);
        float bodySize = previewNumber(ThemeManifestEditor.SECTION_TYPOGRAPHY, "body_size", 15f);
        // 按钮字号是独立的一个键，之前这里错用了 bodySize，
        // 导致改「按钮字号」在预览里完全没反应
        float buttonSize = previewNumber(ThemeManifestEditor.SECTION_TYPOGRAPHY, "button_size", 15f);

        int pad = (int) ThemedStyler.dp(context, 14);

        // 0. 页面背景 background —— 铺在整块预览区上。
        //
        //    注意 background 在实际界面里是「背景图还没出来时的垫底色」，
        //    底下通常有一张背景图。如果这里只铺纯色，浅色主题下整块预览会变成
        //    一片白，面板和卡片全糊在一起 —— 看起来像坏了。
        //    所以叠一层淡淡的棋盘格，示意「这下面还有背景图」，
        //    既看得到 background 本身，又保留面板/卡片的层次。
        boxPreview.setBackground(backgroundWithCheckerboard(context, background, radiusSmall));

        // 1. 面板：模拟功能页容器（含面板上的分割线）
        LinearLayout panelBox = new LinearLayout(context);
        panelBox.setOrientation(LinearLayout.VERTICAL);
        panelBox.setPadding(pad, pad, pad, pad);
        panelBox.setBackground(fillWithBorder(context, panel, radius));

        TextView panelTitle = new TextView(context);
        panelTitle.setText("功能页面板");
        panelTitle.setTextSize(titleSize);
        panelTitle.setTextColor(onPanel);
        panelBox.addView(panelTitle);

        TextView panelSub = new TextView(context);
        panelSub.setText("面板上的次要文字");
        panelSub.setTextSize(bodySize * 0.8f);
        panelSub.setTextColor(onPanelDim);
        panelBox.addView(panelSub);

        // 面板自己也要有一条分割线，否则 divider_on_panel 改了看不出效果
        View panelLine = new View(context);
        panelLine.setBackgroundColor(dividerOnPanel);
        LinearLayout.LayoutParams panelLineLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, (int) ThemedStyler.dp(context, 1)));
        panelLineLp.topMargin = (int) ThemedStyler.dp(context, 8);
        panelBox.addView(panelLine, panelLineLp);

        LinearLayout.LayoutParams panelLp = matchWrap();
        panelLp.topMargin = (int) ThemedStyler.dp(context, 10);
        boxPreview.addView(panelBox, panelLp);

        // 2. 卡片：模拟白底区域（字号与分割线都用主题值）
        LinearLayout cardBox = new LinearLayout(context);
        cardBox.setOrientation(LinearLayout.VERTICAL);
        cardBox.setPadding(pad, pad, pad, pad);
        cardBox.setBackground(fillWithBorder(context, surface, radius));
        LinearLayout.LayoutParams cardLp = matchWrap();
        cardLp.topMargin = (int) ThemedStyler.dp(context, 10);
        boxPreview.addView(cardBox, cardLp);

        TextView cardTitle = new TextView(context);
        cardTitle.setText("卡片标题（标题字号）");
        cardTitle.setTextSize(titleSize);
        cardTitle.setTextColor(onSurface);
        cardBox.addView(cardTitle);

        TextView cardBody = new TextView(context);
        cardBody.setText("这是卡片上的正文，用来看文字、字号与底色的对比是否够。");
        cardBody.setTextSize(bodySize);
        cardBody.setTextColor(onSurfaceDim);
        cardBox.addView(cardBody);

        View line = new View(context);
        line.setBackgroundColor(divider);
        LinearLayout.LayoutParams lineLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, (int) ThemedStyler.dp(context, 1)));
        lineLp.topMargin = (int) ThemedStyler.dp(context, 8);
        cardBox.addView(line, lineLp);

        // 3. 小圆角示例：用两个不同圆角的色块并排对比
        LinearLayout radiusRow = new LinearLayout(context);
        radiusRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams radiusRowLp = matchWrap();
        radiusRowLp.topMargin = (int) ThemedStyler.dp(context, 10);
        boxPreview.addView(radiusRow, radiusRowLp);
        radiusRow.addView(radiusChip(context, "大圆角 " + Math.round(radius), primary,
                onPrimary, radius, titleSize), weightLp());
        LinearLayout.LayoutParams smallLp = weightLp();
        smallLp.leftMargin = (int) ThemedStyler.dp(context, 8);
        radiusRow.addView(radiusChip(context, "小圆角 " + Math.round(radiusSmall), surface,
                onSurface, radiusSmall, titleSize), smallLp);

        // 4. 主色按钮
        TextView button = new TextView(context);
        button.setText("主色按钮");
        button.setGravity(android.view.Gravity.CENTER);
        button.setPadding(pad, pad / 2, pad, pad / 2);
        button.setTextSize(buttonSize);
        button.setTextColor(onPrimary);
        button.setBackground(fillWithBorder(context, primary, radius));
        LinearLayout.LayoutParams btnLp = matchWrap();
        btnLp.topMargin = (int) ThemedStyler.dp(context, 10);
        boxPreview.addView(button, btnLp);

        // 5. 状态色：成功 / 警告 / 错误
        //    这三个键此前零调用，加进预览是为了让它们在编辑器里有可见落点
        LinearLayout statusRow = new LinearLayout(context);
        statusRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams statusLp = matchWrap();
        statusLp.topMargin = (int) ThemedStyler.dp(context, 10);
        boxPreview.addView(statusRow, statusLp);
        statusRow.addView(statusChip(context, "成功", successColor, titleSize,
                com.widget.noname.theme.SoundEffects.KEY_SUCCESS), weightLp());
        LinearLayout.LayoutParams warnLp = weightLp();
        warnLp.leftMargin = (int) ThemedStyler.dp(context, 6);
        // 警告没有专属音效键，用 click 让它也有反馈 ——
        // 三个块并排，只有中间一个点了没声会很奇怪
        statusRow.addView(statusChip(context, "警告", warningColor, titleSize,
                com.widget.noname.theme.SoundEffects.KEY_CLICK), warnLp);
        LinearLayout.LayoutParams errLp = weightLp();
        errLp.leftMargin = (int) ThemedStyler.dp(context, 6);
        statusRow.addView(statusChip(context, "错误", errorColor, titleSize,
                com.widget.noname.theme.SoundEffects.KEY_ERROR), errLp);

        // 6. 启动视频预览：让用户不用真去重启应用就能看到选中的视频
        appendVideoPreview(context, pad);
    }

    /**
     * 状态色示例块。
     *
     * <p>做成<b>可点击</b>的：点一下播放对应音效。
     * 它出现在预览区，用户自然会去点；此前是纯静态色块，点了没反应，
     * 看起来像「预览坏了」。
     *
     * @param soundKey 点击时播放的音效键；null 表示不播放（例如只是看颜色）
     */
    @NonNull
    private TextView statusChip(@NonNull Context context, @NonNull String text,
                                int color, float textSizeSp, @Nullable String soundKey) {
        TextView tv = new TextView(context);
        tv.setText(text);
        tv.setGravity(android.view.Gravity.CENTER);
        tv.setTextSize(Math.max(10f, textSizeSp * 0.75f));
        tv.setTextColor(ContrastColors.readableText(color, 0xFFFFFFFF, 0xFFFFFFFF));
        int p = (int) ThemedStyler.dp(context, 8);
        tv.setPadding(p, p, p, p);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setColor(color);
        bg.setCornerRadius(ThemedStyler.dp(context, 8));
        tv.setBackground(bg);

        if (soundKey != null) {
            tv.setClickable(true);
            // 声明「点击音效我自己放」，否则 attachClickSounds 会再挂一个
            // OnTouchListener 播通用 click —— 一次点击听到两个音。
            com.widget.noname.theme.SoundEffects.markAudioSelfHandled(tv);
            tv.setOnClickListener(v -> {
                // 静音时试听必然没声音。不提示的话用户会以为音效文件坏了，
                // 反复重传也没用 —— 这里明确告诉他是手机静音了。
                if (com.widget.noname.theme.SoundEffects.isDeviceMuted(v.getContext())) {
                    tip(getString(R.string.theme_editor_sound_muted)).iconError().show();
                    return;
                }
                // 播的是<b>编辑中的</b>音效（主题包里的），不是应用内置兜底 ——
                // 这样改了音效文件能立刻试听。
                com.widget.noname.theme.SoundEffects.play(v.getContext(), soundKey);
            });
        }
        return tv;
    }

    /**
     * 右侧预览里的启动视频。
     *
     * <p>与主题详情页用同一套方案（ExoPlayer + PlayerView），
     * 不用 VideoView —— 后者对 webm/hevc 等格式的支持随系统而定，
     * 会出现「主题页能播、编辑器里黑屏」这种不一致。
     */
    private void appendVideoPreview(@NonNull Context context, int pad) {
        List<String> videos = ThemePackageStore.listFiles(context, themeName, "assets/video");
        TextView label = new TextView(context);
        label.setText(R.string.theme_editor_preview_video);
        label.setTextSize(12);
        ThemedStyler.textOnPanel(label, context, true);
        LinearLayout.LayoutParams labelLp = matchWrap();
        labelLp.topMargin = (int) ThemedStyler.dp(context, 14);
        boxPreview.addView(label, labelLp);

        if (videos.isEmpty()) {
            TextView empty = new TextView(context);
            empty.setText(R.string.theme_editor_asset_empty);
            empty.setTextSize(12);
            ThemedStyler.textOnPanel(empty, context, true);
            boxPreview.addView(empty);
            return;
        }

        String name = videos.get(0);
        File file = new File(new File(requireContext().getFilesDir(),
                ThemeIntegrity.THEME_PACKAGE_DIR), themeName + "/assets/video/" + name);
        if (!file.isFile()) {
            TextView empty = new TextView(context);
            empty.setText(name);
            empty.setTextSize(12);
            ThemedStyler.textOnPanel(empty, context, true);
            boxPreview.addView(empty);
            return;
        }

        androidx.media3.ui.PlayerView playerView = new androidx.media3.ui.PlayerView(context);
        // 预览里不需要控制条，静音循环播放即可
        playerView.setUseController(false);
        int height = (int) ThemedStyler.dp(context, 160);
        LinearLayout.LayoutParams vvLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, height);
        vvLp.topMargin = (int) ThemedStyler.dp(context, 6);
        boxPreview.addView(playerView, vvLp);
        bindPlayer(playerView, file);
    }

    /**
     * 当前预览用的播放器。
     *
     * <p>必须显式 release：预览区每次刷新都会重建，不释放会一次叠一个，
     * 声音和内存都跟着涨。
     */
    @Nullable
    private androidx.media3.exoplayer.ExoPlayer previewPlayer;

    private void bindPlayer(@NonNull androidx.media3.ui.PlayerView playerView,
                            @NonNull File file) {
        releasePreviewPlayer();
        try {
            androidx.media3.exoplayer.ExoPlayer player =
                    new androidx.media3.exoplayer.ExoPlayer.Builder(requireContext()).build();
            playerView.setPlayer(player);
            player.setMediaItem(androidx.media3.common.MediaItem.fromUri(
                    android.net.Uri.fromFile(file)));
            player.setRepeatMode(androidx.media3.common.Player.REPEAT_MODE_ONE);
            player.setVolume(0f);
            player.prepare();
            player.setPlayWhenReady(true);
            previewPlayer = player;
        } catch (Throwable t) {
            android.util.Log.w("ThemeEditor", "视频预览初始化失败", t);
        }
    }

    private void releasePreviewPlayer() {
        if (previewPlayer != null) {
            try {
                previewPlayer.release();
            } catch (Throwable ignored) {
            }
            previewPlayer = null;
        }
    }

    @Override
    public void onDestroyView() {
        releasePreviewPlayer();
        super.onDestroyView();
    }

    /** 一个带圆角的示例色块，用来直观对比 corner_radius 与 corner_radius_small */
    @NonNull
    private TextView radiusChip(@NonNull Context context, @NonNull String text,
                                int bg, int fg, float radiusDp, float textSizeSp) {
        TextView tv = new TextView(context);
        tv.setText(text);
        tv.setGravity(android.view.Gravity.CENTER);
        tv.setTextSize(Math.max(10f, textSizeSp * 0.75f));
        tv.setTextColor(fg);
        int p = (int) ThemedStyler.dp(context, 8);
        tv.setPadding(p, p, p, p);
        tv.setBackground(fillWithBorder(context, bg, radiusDp));
        return tv;
    }

    @NonNull
    private static GradientDrawable fillWithBorder(@NonNull Context context, int color, float radiusDp) {
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setColor(color);
        bg.setCornerRadius(ThemedStyler.dp(context, radiusDp));
        float stroke = ThemedStyler.dp(context, 1);
        if (stroke < 1f) {
            stroke = 1f;
        }
        // 细描边：让「同色/近色」的两块也能看出边界，不依赖背景对比
        bg.setStroke((int) stroke, 0x33FFFFFF);
        return bg;
    }

    @NonNull
    private static LinearLayout.LayoutParams weightLp() {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
    }

    /**
     * 背景色 + 淡淡的棋盘格。
     *
     * <p>棋盘格只是「这里本来有背景图」的示意，透明度很低，不喧宾夺主，
     * 但足以让纯色的 background 不再和纯白卡片糊成一片。
     *
     * <p>用自绘 Drawable 而不是 GradientDrawable：后者没有公开的 setShader，
     * 没法把 BitmapShader 叠在底色上。
     */
    @NonNull
    private static android.graphics.drawable.Drawable backgroundWithCheckerboard(
            @NonNull Context context, int background, float radiusDp) {
        int cell = Math.max(2, (int) ThemedStyler.dp(context, 18));
        // 棋盘格要非常淡：目的是「提示这里有背景图」，不是抢走 background 本身的颜色。
        // 一开始用 0x14 透明度还是太重，整块看起来像棋盘而不是主题背景。
        int accent = (ContrastColors.separate(background, 0.06f) & 0x00FFFFFF) | 0x07000000;
        final float radius = ThemedStyler.dp(context, radiusDp);

        final android.graphics.Bitmap tile = android.graphics.Bitmap.createBitmap(
                cell * 2, cell * 2, android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas tc = new android.graphics.Canvas(tile);
        android.graphics.Paint tp = new android.graphics.Paint();
        tp.setColor(accent);
        tc.drawRect(0, 0, cell, cell, tp);
        tc.drawRect(cell, cell, cell * 2, cell * 2, tp);

        final android.graphics.BitmapShader shader = new android.graphics.BitmapShader(
                tile, android.graphics.Shader.TileMode.REPEAT,
                android.graphics.Shader.TileMode.REPEAT);

        return new android.graphics.drawable.Drawable() {
            private final android.graphics.Paint paint = new android.graphics.Paint();
            private final android.graphics.RectF rect = new android.graphics.RectF();

            @Override
            public void draw(@NonNull android.graphics.Canvas canvas) {
                rect.set(getBounds());
                paint.setShader(null);
                paint.setColor(background);
                canvas.drawRoundRect(rect, radius, radius, paint);
                // 棋盘格再叠一层，圆角用 clip 裁掉
                int save = canvas.save();
                canvas.clipRect(rect);
                paint.setShader(shader);
                canvas.drawRect(rect, paint);
                canvas.restoreToCount(save);
            }

            @Override
            public void setAlpha(int alpha) {
                paint.setAlpha(alpha);
            }

            @Override
            public void setColorFilter(@Nullable android.graphics.ColorFilter cf) {
                paint.setColorFilter(cf);
            }

            @Override
            public int getOpacity() {
                return android.graphics.PixelFormat.TRANSLUCENT;
            }
        };
    }

    @NonNull
    private static LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private int previewColor(@NonNull String key, int fallback) {
        String raw = ThemeManifestEditor.rawValue(workingManifest, editingSection, key);
        if (raw == null) {
            // 深色色板没写这个键时，按「逐键覆盖」的规则回落到浅色
            raw = ThemeManifestEditor.rawValue(workingManifest,
                    ThemeManifestEditor.SECTION_COLORS, key);
        }
        if (raw == null) {
            return fallback;
        }
        if (raw.startsWith("@")) {
            Integer resolved = resolveReference(raw);
            return resolved != null ? resolved : fallback;
        }
        return safeParse(raw);
    }

    private float previewNumber(@NonNull String section, @NonNull String key, float fallback) {
        String raw = ThemeManifestEditor.rawValue(workingManifest, section, key);
        if (raw == null) {
            return fallback;
        }
        try {
            return Float.parseFloat(raw);
        } catch (Exception e) {
            return fallback;
        }
    }

    // ------------------------------------------------------ 保存 / 还原

    private void setEditingEnabled(boolean enabled) {
        btnSave.setEnabled(enabled);
        btnRevert.setEnabled(enabled);
        btnSave.setAlpha(enabled ? 1f : 0.4f);
        btnRevert.setAlpha(enabled ? 1f : 0.4f);
    }

    // ------------------------------------------------------ 新增主题

    /**
     * 「新增主题」：把当前主题复制一份成为新的、可编辑的主题。
     *
     * <p>这是内置主题唯一的自定义途径 —— 内置的不能改，但可以复制出来改。
     */
    private void showDuplicateDialog() {
        Context context = requireContext();
        Set<String> existing = ThemePackageStore.listThemeNames(context);
        String suggested = ThemeNaming.copyNameOf(themeName, existing);

        com.kongzue.dialogx.dialogs.InputDialog dialog = com.kongzue.dialogx.dialogs.InputDialog.show(
                getString(R.string.theme_editor_duplicate_from, themeName),
                getString(R.string.theme_editor_duplicate_hint), "");
        // 同上：第三个参数是占位提示，预填值要用 setInputText
        dialog.setInputText(suggested);
        // ⚠️ 这里必须传按钮文案。
        //
        // 只调 setOkButtonClickListener(无文案)时，DialogX 会把「输入框当前内容」
        // 当成确定按钮的文字 —— 于是按钮上显示的是建议名「默认主题 副本」，
        // 看起来像个默认值提示，其实那就是按钮本身。
        dialog.setOkButton(getString(android.R.string.ok), (d, v, inputText) -> {
            createDuplicate(inputText == null || inputText.trim().isEmpty()
                    ? suggested : inputText.trim());
            return false;
        });
        dialog.setCancelButton(android.R.string.cancel);
        dialog.show();
    }

    private void createDuplicate(@NonNull String desiredName) {
        String reason = ThemeNaming.invalidReason(desiredName);
        if (reason != null) {
            tip(reason).iconError().show();
            return;
        }
        try {
            String created = ThemePackageStore.duplicate(
                    requireContext(), themeName, desiredName);
            tip(getString(R.string.theme_editor_duplicate_done, created)).iconSuccess().show();

            // 新主题建好之后直接切过去编辑，省掉用户再回列表手动点一次。
            // 注意这里不改「当前使用中的主题」—— 用户可能只是想改一份备份，
            // 直接应用会让界面突然变样。
            themeName = created;
            File manifest = manifestFile();
            originalManifest = readFile(manifest);
            workingManifest = originalManifest;
            tvEditingTheme.setText(getString(R.string.theme_editor_editing, themeName));
            boxBuiltinNotice.setVisibility(View.GONE);
            btnSave.setVisibility(View.VISIBLE);
            rebuildColorRows();
            rebuildNumberRows();
            refreshPreview();

            // 建好之后问一句要不要马上应用。
            // 只是「问」，不是自动应用 —— 用户可能只想改一份备份，
            // 直接套上去会让界面突然变样。
            askApplyNewTheme(created);
        } catch (Exception e) {
            tip(getString(R.string.theme_editor_duplicate_failed,
                    String.valueOf(e.getMessage()))).iconError().show();
        }
    }

    /** 新建主题后询问是否立即应用 */
    private void askApplyNewTheme(@NonNull String created) {
        com.kongzue.dialogx.dialogs.MessageDialog.show(
                getString(R.string.theme_editor_apply_new_title),
                getString(R.string.theme_editor_apply_new_message, created),
                getString(R.string.theme_editor_apply_new_ok),
                getString(R.string.theme_editor_apply_new_later))
                .setOkButton((d, v) -> {
                    applyTheme(created);
                    return false;
                })
                // 取消按钮：留在编辑器里继续改，不切主题
                .setCancelButton((d, v) -> false);
    }

    /** 把指定主题设为当前使用中的主题 */
    private void applyTheme(@NonNull String name) {
        Context context = requireContext();
        Settings.setCustomTheme(name);
        // 主题解析层要立刻切到新主题，否则本次运行期内的取色/取字体还是旧主题
        com.widget.noname.theme.ThemeResolver.reload(context);
        // 音效缓存的是旧主题的文件路径，换主题后要重新按新主题加载
        com.widget.noname.theme.SoundEffects.reloadAndPreload(context);
        // 对话框样式若跟随主题，也要立刻换成新主题的 dialogx 段
        com.widget.noname.MyApplication.applyDialogTheme();

        tip(getString(R.string.theme_editor_applied, name)).iconSuccess().show();
        // 通知主题列表与其它页面刷新
        org.greenrobot.eventbus.EventBus.getDefault()
                .post(new com.widget.noname.eventbus.ThemeRefreshEvent());
    }

    private void save() {
        if (workingManifest == null) {
            tip(R.string.theme_editor_not_theme_pack).iconError().show();
            return;
        }
        // 服务端校验：内置主题在任何情况下都不写盘。
        // 不能只靠界面上隐藏保存按钮 —— 复制出来的主题名也可能撞上内置名。
        if (!BuiltInThemes.isEditable(themeName)) {
            tip(R.string.theme_editor_builtin_readonly).iconError().show();
            return;
        }
        if (TextUtils.equals(workingManifest, originalManifest)) {
            tip("没有改动").show();
            return;
        }
        File file = manifestFile();
        try {
            Files.write(file.toPath(), workingManifest.getBytes(StandardCharsets.UTF_8));
            // 打上「用户定制」标记，否则下次启动会被 APK 内的副本覆盖
            ThemeIntegrity.markCustomized(requireContext(), themeName);
            originalManifest = workingManifest;
            ThemeResolver.reload(requireContext());

            applyIconIfChanged();

            tip(R.string.theme_editor_saved).iconSuccess().show();
        } catch (Exception e) {
            tip(getString(R.string.theme_editor_save_failed, String.valueOf(e.getMessage())))
                    .iconError().show();
        }
    }

    /**
     * 保存时把 manifest 里的 {@code icon} 真正应用出去。
     *
     * <p>之前这里只写文件、不换图标：编辑器里选好的图标在 manifest 里，
     * 但要等用户去主题详情页点「应用」才会生效 —— 用户会以为保存没起作用。
     *
     * <p>只在「当前正在使用的主题」上应用：编辑别的主题时改图标不应该
     * 把桌面图标换掉，那不是用户此刻的意图。
     */
    private void applyIconIfChanged() {
        if (!themeName.equals(Settings.getCustomTheme())) {
            return;
        }
        String icon = ThemeManifestEditor.topLevelValue(workingManifest, "icon");
        if (icon == null || icon.isEmpty()) {
            return;
        }
        if (icon.equals(Settings.getAppIcon())) {
            return;
        }
        // setAppIcon 内部会走 CustomService 调 setComponentEnabledSetting，
        // 桌面图标要下一次回桌面才刷新，这里只负责把设置写下去。
        Settings.setAppIcon(icon);
    }

    private void revert() {
        // 丢掉当前编辑，回到上次保存（或最初读到的）内容
        workingManifest = originalManifest;
        rebuildColorRows();
        rebuildNumberRows();
        rebuildMetaRows();
        rebuildAssetRows();
        refreshPreview();
        tip(R.string.theme_editor_reverted).show();
    }

    @NonNull
    private String labelText(@NonNull String resName) {
        int id = getResources().getIdentifier(resName, "string", requireContext().getPackageName());
        return id == 0 ? "" : getString(id);
    }
}
