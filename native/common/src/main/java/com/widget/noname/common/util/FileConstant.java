package com.widget.noname.common.util;

public interface FileConstant {

    /**
     * 应用内共用的一批设置项所用的 SharedPreferences 文件名。
     *
     * <p>它被 4 个模块（app-custom / common / FunctionLibrary / FunctionSettings）
     * 分别用到，之前在各处都写成字面量 {@code "nonameyuri"}，
     * 共 17 处。集中到这个常量后，改名或做数据迁移时不会再漏。
     *
     * <p>注意：这是 <b>文件名</b>，改它等于切断与已有用户数据的关联，
     * 除非确有迁移方案，否则不要动这个值。
     */
    String PREFS_NAME = "nonameyuri";

    String GAME_PATH_KEY = "game_path_init_path";

    String UPDATE_URL_KEY = "game_update_url";

    String VERSION_LIST_KEY = "version_list_key";

    /** 桌面快捷方式启动时传给启动页的版本目录（Intent extra） */
    String SHORTCUT_EXTRA_GAME_PATH = "shortcut_game_path";

    String IP_LIST_KEY = "ip_list_key";

    String INIT_GAME = "init_game_key";

    String IMPORT_PATH = "import_path_";

    String IMPORT_URI = "import_uri_";

    String IMPORT_PATHS = "import_paths";
}
