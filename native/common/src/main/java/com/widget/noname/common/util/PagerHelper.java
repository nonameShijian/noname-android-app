package com.widget.noname.common.util;

/**
 * Fragment / Tab 的稳定标识常量。
 *
 * <p>这些字符串同时用作 Fragment 的事务 tag 和 {@code FunctionManager} 的查找 key。
 * 放在 :Common 里是因为主界面（FunctionLibrary）、导入页（FunctionImport）、
 * 版本页（FunctionVersion）、主题页（FunctionTheme）都要用同一套标识，
 * 各模块各自定义一份常量容易出现拼写不一致。
 *
 * <p>不要用界面显示文本当 key：显示名称已经改为字符串资源，会随系统语言变化。
 */
public final class PagerHelper {

    private PagerHelper() {
    }

    // ---- 主页面 ----
    public static final String FRAGMENT_VERSION_CONTROL = "version_control";
    public static final String FRAGMENT_LOCAL_SERVER = "local_server";
    public static final String FRAGMENT_ABOUT = "about";

    // ---- 版本页的子页 ----
    public static final String SUB_FRAGMENT_VERSION = "sub_fragment_version";
    public static final String SUB_FRAGMENT_ASSET = "sub_fragment_asset";
    public static final String SUB_FRAGMENT_UPDATE_SOURCE = "sub_fragment_update_source";
    public static final String SUB_FRAGMENT_EXT_MANAGE = "sub_fragment_ext_manage";

    // ---- 主题页的子页 ----
    public static final String SUB_FRAGMENT_THEME_SWITCH = "sub_fragment_theme_switch";
    public static final String SUB_FRAGMENT_THEME_EDITOR = "sub_fragment_theme_editor";

    // ---- 导入页的固定 tab ----
    public static final String SUB_FRAGMENT_IMPORT_FILE = "sub_fragment_import_file";
    public static final String SUB_FRAGMENT_IMPORT_DIR = "sub_fragment_import_dir";
    public static final String SUB_FRAGMENT_IMPORT_MIGRATION = "sub_fragment_import_migration";
}
