package com.widget.noname.function;

import androidx.annotation.NonNull;

/**
 * 主界面功能模块的稳定标识。
 *
 * <p>这些字符串同时是 {@link FunctionBean#getPath()} 的值（对应
 * {@code com.widget.noname.function.<Path>} 类），用作 {@link FunctionManager}
 * 内部的查找 key。
 *
 * <p>之所以不能用界面显示文本当 key：名称已经改为字符串资源，
 * 会随系统语言变化（「开始」/「Start」），用它当 key 会导致
 * 切换语言后模块跳转失效。
 */
public final class FunctionKey {

    public static final String GAME_SHELL = "FunctionGameShell";
    public static final String IMPORT = "FunctionImport";
    public static final String VERSION = "FunctionVersion";
    public static final String SERVER = "FunctionServer";
    public static final String THEME = "FunctionTheme";
    public static final String SETTINGS = "FunctionSettings";

    private FunctionKey() {
    }

    /**
     * 把旧代码里用显示中文名当 key 的调用统一映射过来。
     * 仅为兼容过渡期保留，新代码请直接使用上面的常量。
     */
    @NonNull
    public static String fromLegacyName(@NonNull String nameOrKey) {
        switch (nameOrKey) {
            case "开始":
                return GAME_SHELL;
            case "导入":
                return IMPORT;
            case "版本":
                return VERSION;
            case "联机":
                return SERVER;
            case "主题":
                return THEME;
            case "设置":
                return SETTINGS;
            default:
                return nameOrKey;
        }
    }
}
