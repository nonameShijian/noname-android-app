package com.widget.noname.function;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

/**
 * 主界面功能按钮的配置。
 *
 * <p>名称使用字符串资源 id，以便随系统语言切换（见 values / values-en）。
 * 配置本身在编译期固定，直接以静态常量表的形式定义在
 * {@code LaunchActivity#FUNCTIONS} 中。
 */
public class FunctionBean {

    @StringRes
    private final int nameRes;

    @NonNull
    private final String path;

    @NonNull
    private final String color;

    public FunctionBean(@StringRes int nameRes, @NonNull String color, @NonNull String path) {
        this.nameRes = nameRes;
        this.color = color;
        this.path = path;
    }

    @StringRes
    public int getNameRes() {
        return nameRes;
    }

    @NonNull
    public String getPath() {
        return path;
    }

    @NonNull
    public String getColor() {
        return color;
    }

    /**
     * 已不再从 JSON 读取，保留该访问器仅为兼容既有调用点。
     * 需要名称文本时请使用 {@link #getNameRes()}。
     */
    @Deprecated
    @Nullable
    public String getName() {
        return null;
    }
}
