package com.widget.noname.theme;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * 主题可选的「应用图标」。
 *
 * <p>manifest 的 {@code icon} 字段写的是<b>资源名</b>而不是文件路径 ——
 * 因为切换应用图标走的是 {@code setComponentEnabledSetting}，
 * 图标必须是编译期就存在的资源，主题包没法自带一个新图标进去。
 *
 * <p>所以这里的候选是固定的几个内置图标；{@link #resolve} 按名字反查资源 ID，
 * 找不到返回 0 由调用方回退到默认图标。
 */
public final class IconChoices {

    /**
     * 候选图标名，与 README「应用图标(icon)的可用值为」一节保持一致。
     *
     * <p>只有这四个是随包提供、且 manifest 里写了就能真正生效的；
     * 多列出来的名字解析不到资源，会在 {@link #resolve} 返回 0 后被跳过，
     * 但那样编辑器里会少一个图标且没有提示，不如从一开始就只列真的存在的。
     */
    private static final String[] NAMES = {
            "ic_launcher",
            "ic_noname_plus_launcher",
            "ic_launcher_xiaowu",
            "ic_launcher_jiaozhu",
    };

    private IconChoices() {
    }

    @NonNull
    public static String[] names() {
        return NAMES.clone();
    }

    /**
     * 图标在编辑器里的显示名。
     *
     * <p>只给图标不给文字的话，用户不知道这一排图是干什么的
     * （更不知道点一下会换掉桌面图标）。
     */
    @androidx.annotation.NonNull
    public static String label(@androidx.annotation.Nullable String iconName) {
        if (iconName == null) {
            return "";
        }
        switch (iconName) {
            case "ic_launcher":
                return "默认";
            case "ic_noname_plus_launcher":
                return "增强版";
            case "ic_launcher_xiaowu":
                return "小无";
            case "ic_launcher_jiaozhu":
                return "教主";
            default:
                return iconName;
        }
    }

    /** 按资源名找图标资源 ID；找不到返回 0 */
    public static int resolve(@NonNull Context context, @Nullable String iconName) {
        if (iconName == null || iconName.isEmpty()) {
            return 0;
        }
        String name = iconName;
        int slash = name.lastIndexOf('/');
        if (slash >= 0) {
            name = name.substring(slash + 1);
        }
        int dot = name.lastIndexOf('.');
        if (dot > 0) {
            name = name.substring(0, dot);
        }
        name = name.replace("@mipmap/", "").replace("@drawable/", "");
        int id = context.getResources().getIdentifier(name, "mipmap", context.getPackageName());
        if (id != 0) {
            return id;
        }
        return context.getResources().getIdentifier(name, "drawable", context.getPackageName());
    }
}
