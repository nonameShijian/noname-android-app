package com.widget.noname.common.util;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.tencent.mmkv.MMKV;

import java.io.File;

/**
 * 无名杀本体包的兼容启动判断。
 *
 * <p><b>问题：</b>
 * 旧版无名杀在 {@code noname/init/cordova.js} 里这样取游戏根目录：
 * <pre>
 * const nonameInitialized = localStorage.getItem("noname_inited");
 * ...
 * game.checkFile = function(fileName, ...) {
 *     let path = lib.path.join(nonameInitialized, fileName);   // null → 抛异常
 * </pre>
 * 这个值只有在走 {@code assets/compatibility/index.html} 时才会被写入
 * （见该页面里的 {@code localStorage.setItem('noname_inited', url)}）。
 * 直接加载游戏页面时它不存在，于是启动时报
 * {@code TypeError: Path must be a string. Received null}，游戏起不来。
 *
 * <p><b>做法：</b>
 * 导入「无名杀·本体包」时记下目录；启动前读该游戏的 localStorage，
 * 若 {@code noname_inited} 为空，就把启动页换成兼容模式的
 * {@code assets/compatibility/index.html}（由它写入该值再加载游戏）；
 * 若已有值，则按原来的方式直接加载游戏页面。
 */
public final class NonameCompatLauncher {

    private static final String TAG = "NonameCompatLauncher";

    /**
     * 「该目录是不是无名杀本体」的标识前缀。
     *
     * <p>用绝对路径做键，因为用户可能同时装多个游戏主体。
     * 值是明确的 true / false：
     * <ul>
     *   <li>{@code true}  —— 被识别为无名杀本体</li>
     *   <li>{@code false} —— 被识别为不是（普通 HTML 项目等）</li>
     *   <li>键不存在     —— 老版本升级上来的目录，当年还没做这个检测</li>
     * </ul>
     * 注意「键不存在」和「值是 false」是两回事：
     * 前者需要补一次检测，后者是已经检测过的结论。
     */
    private static final String KEY_IS_NONAME = "is_noname_root:";

    /** localStorage 里那个键的名字。 */
    private static final String KEY_NONAME_INITED = "noname_inited";

    private NonameCompatLauncher() {
    }

    // ---------------------------------------------------------------------
    // 本体标识
    // ---------------------------------------------------------------------

    /**
     * 写入「是不是无名杀本体」的标识。
     *
     * @param gameDir 游戏根目录绝对路径
     * @param isNoname 识别结果
     */
    public static void setIsNonameRoot(@Nullable String gameDir, boolean isNoname) {
        if (gameDir == null || gameDir.isEmpty()) {
            return;
        }
        MMKV.defaultMMKV().putBoolean(KEY_IS_NONAME + gameDir, isNoname);
    }

    /**
     * 读取该目录的标识。
     *
     * @return true/false 表示已有明确结论；{@code null} 表示没有标识
     *         （老版本升级上来的目录，还没检测过）
     */
    @Nullable
    public static Boolean getIsNonameRoot(@Nullable String gameDir) {
        if (gameDir == null || gameDir.isEmpty()) {
            return null;
        }
        MMKV kv = MMKV.defaultMMKV();
        String key = KEY_IS_NONAME + gameDir;
        if (!kv.containsKey(key)) {
            return null;
        }
        return kv.getBoolean(key, false);
    }

    /** 是否有明确标识（不论 true 还是 false）。 */
    public static boolean hasIsNonameRoot(@Nullable String gameDir) {
        return getIsNonameRoot(gameDir) != null;
    }

    /**
     * 判断该目录是不是无名杀本体，并把结论写进标识。
     *
     * <p><b>以目录实际内容为准，每次调用都重新判断。</b>
     * 原因是用户可能直接往 files 目录里手动放一个本体包（不经过应用的导入流程），
     * 也可能把一个目录的内容换掉 —— 只认导入时写下的标识会判断错。
     *
     * <p>标识仍然写入，作用是把检测结果记下来，
     * 便于区分「检测过、结论是非无名杀」和「从没检测过」。
     *
     * @param gameDir 游戏根目录
     */
    public static boolean resolveIsNonameRoot(@Nullable String gameDir) {
        boolean detected = detectNonameRoot(gameDir);
        // 结论和已有标识不一致时才写，避免每次启动都碰 MMKV
        Boolean known = getIsNonameRoot(gameDir);
        if (known == null || known != detected) {
            setIsNonameRoot(gameDir, detected);
        }
        return detected;
    }

    /**
     * 检测目录结构，判断是否为无名杀本体。
     *
     * <p>依据是 {@code game/game.js} —— 导入规则「无名杀·本体包」
     * 识别的就是 {@code *}{@code /game/game.js}，两边口径一致。
     * 手动放进目录的本体包也同样能被认出来。
     */
    public static boolean detectNonameRoot(@Nullable String gameDir) {
        if (gameDir == null || gameDir.isEmpty()) {
            return false;
        }
        return new File(new File(gameDir), "game/game.js").isFile();
    }

    /** 清除标识（游戏目录被删除或覆盖时调用）。 */
    public static void clearIsNonameRoot(@Nullable String gameDir) {
        if (gameDir == null || gameDir.isEmpty()) {
            return;
        }
        MMKV.defaultMMKV().remove(KEY_IS_NONAME + gameDir);
    }

    /**
     * 调用方在导入「无名杀·本体包」成功后用它打上标识。
     *
     * @deprecated 用 {@link #setIsNonameRoot(String, boolean)}，语义更明确。
     */
    @Deprecated
    public static void markImported(@Nullable String gameDir) {
        setIsNonameRoot(gameDir, true);
    }

    /** 该目录是否被标记为无名杀本体。 */
    public static boolean isMarked(@Nullable String gameDir) {
        Boolean v = getIsNonameRoot(gameDir);
        return Boolean.TRUE.equals(v);
    }

    /** 清除标记（游戏目录被删除时调用）。 */
    public static void clearMark(@Nullable String gameDir) {
        clearIsNonameRoot(gameDir);
    }

    /**
     * 判断该游戏是否需要走兼容模式的启动页。
     *
     * <p>返回 true 表示要用 {@code assets/compatibility/index.html} 启动，
     * 让兼容页面先写入 {@code noname_inited} 再加载游戏。
     *
     * <p>两个条件：
     * <ol>
     *   <li>该目录是无名杀本体 —— 每次启动都按目录实际内容重新判断，
     *       所以手动放进 files 目录的本体包也能正常处理；</li>
     *   <li>它的 localStorage 里还没有 {@code noname_inited}。</li>
     * </ol>
     * 只要已经写过一次，之后就一直走直连了。
     *
     * @param gameDir 游戏根目录
     */
    public static boolean needsCompatPage(@Nullable String gameDir) {
        if (!resolveIsNonameRoot(gameDir)) {
            return false;
        }
        return !hasNonameInited(gameDir);
    }

    /**
     * 确保游戏目录里有 {@code game/importmap.js}，没有就创建一个空文件。
     *
     * <p>无名杀启动时会加载这个文件；旧版本或某些打包不完整的本体包里可能缺它，
     * 缺了会在加载阶段报错。这里在导入和启动前都补一次。
     *
     * @param gameDir 游戏根目录
     * @return true 表示文件已存在或是新建成功；false 表示创建失败
     */
    public static boolean ensureImportmap(@Nullable String gameDir) {
        if (gameDir == null || gameDir.isEmpty()) {
            return false;
        }
        File root = new File(gameDir);
        // 只对真正的无名杀本体做事：没有 game/game.js 就不是本体包
        File gameJs = new File(root, "game/game.js");
        if (!gameJs.exists()) {
            return false;
        }

        File importmap = new File(root, "game/importmap.js");
        if (importmap.isFile() && importmap.length() >= 0) {
            // 已存在的正常文件，保持原样
            return true;
        }

        // 存在但是个目录，或者根本不存在 —— 都重建
        if (importmap.isDirectory()) {
            deleteRecursively(importmap);
        }
        File parent = importmap.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            android.util.Log.w(TAG, "创建 game 目录失败: " + parent);
            return false;
        }
        try {
            if (!importmap.exists()) {
                if (!importmap.createNewFile()) {
                    return false;
                }
            }
            return true;
        } catch (Exception e) {
            android.util.Log.w(TAG, "创建 importmap.js 失败", e);
            return false;
        }
    }

    private static void deleteRecursively(@NonNull File file) {
        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) {
                deleteRecursively(child);
            }
        }
        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }

    // ---------------------------------------------------------------------
    // 读取 WebView 的 localStorage
    // ---------------------------------------------------------------------

    /**
     * 检查该游戏的 WebView 数据里 {@code noname_inited} 是否有值。
     *
     * <p>WebView 的 localStorage 是 leveldb 格式，没有公开的读取接口，
     * 这里用 {@link org.apache.cordova} 之外的方式 —— 直接扫描 leveldb 的
     * 日志文件，在其中查找 {@code noname_inited} 键后面是否跟着非空的值。
     *
     * <p>leveldb 的写入是以「键长度 + 键 + 值」的顺序连续存放的，
     * 因此只要在文件里找到 {@code noname_inited} 这段字节，
     * 再往后看紧跟的字节是不是空值即可。这里采取保守策略：
     * 只要 {@code noname_inited} 后面还有可打印内容，就认为有值。
     */
    public static boolean hasNonameInited(@Nullable String gameDir) {
        if (gameDir == null || gameDir.isEmpty()) {
            return false;
        }

        File leveldbDir = findLocalStorageLeveldb(gameDir);
        if (leveldbDir == null || !leveldbDir.isDirectory()) {
            return false;
        }

        File[] files = leveldbDir.listFiles();
        if (files == null) {
            return false;
        }

        for (File f : files) {
            if (!f.isFile()) {
                continue;
            }
            String name = f.getName();
            // leveldb 的写入都在 .log 里；MANIFEST/CURRENT 只是元信息
            if (!name.endsWith(".log")) {
                continue;
            }
            if (fileContainsNonameInitedValue(f)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 在 leveldb 的 log 文件里找 {@code noname_inited} 键，并判断它后面是否跟着值。
     *
     * <p>记录的布局大致是：
     * <pre>
     *   [值长度 varint]['noname_inited'][值长度 varint][值内容]
     * </pre>
     * 键后面紧邻的那个字节是「值的长度」。为 0 表示值为空 / 被删除。
     * 大于 0 表示有值。
     */
    private static boolean fileContainsNonameInitedValue(@NonNull File file) {
        byte[] key = KEY_NONAME_INITED.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        byte[] data;
        try {
            data = readAll(file);
        } catch (Exception e) {
            android.util.Log.w(TAG, "读取 leveldb 失败: " + file, e);
            return false;
        }
        if (data == null || data.length < key.length + 1) {
            return false;
        }

        for (int i = 0; i <= data.length - key.length - 1; i++) {
            if (!matchAt(data, i, key)) {
                continue;
            }
            // 键后面紧跟的字节是值长度
            int valueLen = data[i + key.length] & 0xFF;
            if (valueLen > 0) {
                return true;
            }
        }
        return false;
    }

    private static boolean matchAt(@NonNull byte[] data, int offset, @NonNull byte[] pattern) {
        if (offset + pattern.length > data.length) {
            return false;
        }
        for (int i = 0; i < pattern.length; i++) {
            if (data[offset + i] != pattern[i]) {
                return false;
            }
        }
        return true;
    }

    @Nullable
    private static byte[] readAll(@NonNull File file) {
        try (java.io.FileInputStream in = new java.io.FileInputStream(file)) {
            byte[] buf = new byte[(int) Math.min(file.length(), 8 * 1024 * 1024)];
            int read = 0;
            while (read < buf.length) {
                int n = in.read(buf, read, buf.length - read);
                if (n < 0) {
                    break;
                }
                read += n;
            }
            if (read == buf.length) {
                return buf;
            }
            byte[] out = new byte[read];
            System.arraycopy(buf, 0, out, 0, read);
            return out;
        } catch (Exception e) {
            return null;
        }
    }

    // ---------------------------------------------------------------------
    // 定位 WebView 数据目录
    // ---------------------------------------------------------------------

    /**
     * 找到该游戏对应的 WebView localStorage 的 leveldb 目录。
     *
     * <p>本应用给每个游戏用了独立的 WebView 数据目录，命名形如
     * {@code app_webview_<游戏目录名>}；早期的数据可能落在默认的
     * {@code app_webview} 里。两个位置都找一遍。
     *
     * @param gameDir 游戏根目录
     */
    @Nullable
    private static File findLocalStorageLeveldb(@NonNull String gameDir) {
        File dataDir = gameDirToDataDir(gameDir);
        if (dataDir == null) {
            return null;
        }

        String dirName = new File(gameDir).getName();

        // 优先找带游戏名后缀的目录，再退回默认目录
        String[] candidates = {
                "app_webview_" + dirName,
                "app_webview",
        };

        for (String candidate : candidates) {
            File leveldb = new File(new File(new File(dataDir, candidate), "Default"),
                    "Local Storage/leveldb");
            if (leveldb.isDirectory()) {
                return leveldb;
            }
        }
        return null;
    }

    /**
     * 从游戏目录反推应用私有数据目录（{@code /data/data/<pkg>}）。
     *
     * <p>游戏通常在外部存储的 {@code /sdcard/Android/data/<pkg>/files/<name>}，
     * 而 WebView 数据在 {@code /data/data/<pkg>}。两者包名相同。
     */
    @Nullable
    private static File dataDirFromPackage(@Nullable String packageName) {
        if (packageName == null || packageName.isEmpty()) {
            return null;
        }
        return new File("/data/data/" + packageName);
    }

    /**
     * 由游戏目录推出应用数据目录。
     */
    @Nullable
    private static File gameDirToDataDir(@NonNull String gameDir) {
        String normalized = gameDir.replace('\\', '/');

        // 形如 /storage/emulated/0/Android/data/<pkg>/files/<name>
        int idx = normalized.indexOf("/Android/data/");
        if (idx >= 0) {
            String rest = normalized.substring(idx + "/Android/data/".length());
            int slash = rest.indexOf('/');
            if (slash > 0) {
                String pkg = rest.substring(0, slash);
                File dataDir = dataDirFromPackage(pkg);
                if (dataDir != null && dataDir.isDirectory()) {
                    return dataDir;
                }
            }
        }

        // 兜底：从包名推。游戏目录一般在 /sdcard/Android/data/<pkg>/... 下，
        // 这里的 <pkg> 就是应用自己的包名。
        try {
            String pkg = contextPackageName();
            File dataDir = dataDirFromPackage(pkg);
            if (dataDir != null && dataDir.isDirectory()) {
                return dataDir;
            }
        } catch (Throwable ignored) {
            // 拿不到就算了
        }
        return null;
    }

    /**
     * 取应用包名。
     *
     * <p>用反射拿 {@code ActivityThread.currentPackageName()}，避免 :Common 模块
     * 反向依赖 app 模块（那样会形成循环依赖）。
     */
    @Nullable
    private static String contextPackageName() {
        try {
            Class<?> cls = Class.forName("android.app.ActivityThread");
            java.lang.reflect.Method m = cls.getMethod("currentPackageName");
            Object result = m.invoke(null);
            if (result instanceof String) {
                return (String) result;
            }
        } catch (Throwable ignored) {
            // 忽略
        }
        return null;
    }
}
