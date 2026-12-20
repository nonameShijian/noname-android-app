package com.widget.noname.theme;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.SoundPool;
import android.os.Build;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.widget.noname.Settings;
import com.widget.noname.function.functionlibrary.R;

import java.io.File;

/**
 * 界面音效：点击、提示成功、提示错误。
 *
 * <h3>为什么用 SoundPool 而不是 MediaPlayer</h3>
 *
 * 界面音效是「短、频、需要低延迟、可以重叠」。MediaPlayer 每次要 prepare，
 * 连续点击会排队卡顿；SoundPool 预解码进内存、支持同时播放，是标准选择。
 *
 * <h3>音效从哪来</h3>
 *
 * 主题包 {@code manifest.json} 的 {@code sounds} 段声明音频文件（相对主题包根目录）：
 *
 * <pre>
 * "sounds": {
 *   "click":   "sounds/click.ogg",
 *   "success": "sounds/success.ogg",
 *   "error":   "sounds/error.ogg"
 * }
 * </pre>
 *
 * 应用内置了 {@code res/raw/sound_click / sound_success / sound_error} 作为兜底，
 * 主题不声明或文件缺失时用它，所以「没写音效的主题」也有声音。
 *
 * <h3>使用</h3>
 *
 * <pre>
 * SoundEffects.playClick(view);   // 点按钮时
 * SoundEffects.playSuccess(context);
 * SoundEffects.playError(context);
 * </pre>
 *
 * 前两个参数是 {@code View} 的版本方便直接挂在点击事件里；同时会检查
 * 系统的「触摸音效」开关（设置 → 声音 → 触摸音效），用户关了就不再出声。
 *
 * <p>线程：SoundPool 的加载是异步的，第一次播放可能因为还没解码完而静默；
 * 这是可接受的（用户不会在启动的第一毫秒点按钮），加载完成后 {@link #reload()}
 * 也不会重复加载同一个文件。
 */
public final class SoundEffects {

    private static final String TAG = "SoundEffects";

    // ------------------------------------------------------------------
    // 音效键
    //
    // 主题 manifest 的 sounds 段用这三个键声明音频文件（相对主题包根目录）：
    //
    //   "sounds": {
    //     "click":   "assets/sounds/click.wav",     // 点按钮
    //     "success": "assets/sounds/success.wav",   // 操作成功
    //     "error":   "assets/sounds/error.wav"      // 操作失败
    //   }
    //
    // 键名是**约定的固定集合**，不能自造：
    //   · click   每个可点按钮的通用反馈音，最频繁
    //   · success 保存/导入成功等「做成了」的提示
    //   · error   保存/导入/删除失败等「没做成」的提示
    //
    // 三个都不是必填。没声明时依次回退：
    //   主题包里的文件 → 应用内置的 res/raw/sound_* → 静默。
    // ------------------------------------------------------------------

    /** 点按钮的通用反馈音 */
    public static final String KEY_CLICK = "click";
    /** 操作成功提示音 */
    public static final String KEY_SUCCESS = "success";
    /** 操作失败提示音 */
    public static final String KEY_ERROR = "error";

    /** 全部音效键，按界面展示顺序 */
    @NonNull
    public static String[] allKeys() {
        return new String[]{KEY_CLICK, KEY_SUCCESS, KEY_ERROR};
    }

    /** 键的显示名（编辑器 / 日志用） */
    @NonNull
    public static String label(@NonNull String key) {
        switch (key) {
            case KEY_CLICK:
                return "点击音效";
            case KEY_SUCCESS:
                return "成功音效";
            case KEY_ERROR:
                return "失败音效";
            default:
                return key;
        }
    }

    /** 键的说明（编辑器用） */
    @NonNull
    public static String description(@NonNull String key) {
        switch (key) {
            case KEY_CLICK:
                return "点按钮时的通用反馈音";
            case KEY_SUCCESS:
                return "保存、导入成功等提示";
            case KEY_ERROR:
                return "保存、导入、删除失败等提示";
            default:
                return "";
        }
    }

    /** 键对应的内置兜底资源；不存在时返回 0 */
    public static int fallbackRes(@NonNull String key) {
        switch (key) {
            case KEY_CLICK:
                return R.raw.sound_click;
            case KEY_SUCCESS:
                return R.raw.sound_success;
            case KEY_ERROR:
                return R.raw.sound_error;
            default:
                return 0;
        }
    }

    private static final int MAX_STREAMS = 4;

    private static SoundPool pool;
    /** key -> soundId；没有可用的音频时为 -1 */
    private static final java.util.Map<String, Integer> soundIds = new java.util.HashMap<>();
    /** key -> 已加载的文件路径，换主题后用于判断是否需要重新加载 */
    private static final java.util.Map<String, String> loadedSources = new java.util.HashMap<>();

    private SoundEffects() {
    }

    /**
     * 点按钮时播放点击音效。
     *
     * <p>用 {@code View} 作参数是因为点击回调里通常只有 View；
     * 会先检查用户的系统设置，关了就静音。
     */
    public static void playClick(@Nullable android.view.View view) {
        if (view == null) {
            return;
        }
        // ⚠️ 这里<b>不</b>检查 view.isSoundEffectsEnabled()。
        //
        // 那个标记对应系统的「触摸音效」开关（设置 → 声音 → 触摸音效），
        // 它管的是 Android 自带的 ClickSound —— 而且出厂/多数真机上是关的。
        // 用它来拦主题音效，结果是「主题明明配了 click，真机上一声不响」，
        // 用户根本想不到是系统开关的问题。
        //
        // 主题音效走我们自己的 SoundPool，只该受应用内的音效开关约束。
        Context context = view.getContext();
        if (Settings.getSoundEffectsEnabled()) {
            play(context, KEY_CLICK);
        }
    }

    /**
     * 标记：该控件自己已经处理了点击音效，{@link #attachClickSounds} 不要再挂。
     *
     * <p>否则会播两次 —— 控件自己的 OnClickListener 播一次，
     * 这里挂的 OnTouchListener 再播一次，听起来像回声。
     */
    private static final Object AUDIO_SELF_HANDLED = new Object();

    /**
     * 声明「这个控件的点击音效我自己放」。
     *
     * <p>给那些需要播放<b>特定</b>音效的控件用（比如「成功」块要播 success
     * 而不是通用 click）。声明之后 {@link #attachClickSounds} 会跳过它。
     */
    public static void markAudioSelfHandled(@NonNull android.view.View view) {
        view.setTag(AUDIO_SELF_HANDLED);
    }

    /**
     * 给一棵视图树里的所有按钮挂上点击音效。
     *
     * <p>覆盖范围：{@link android.widget.Button}、{@link android.widget.ImageButton}、
     * {@link android.widget.TextView} 里 clickable 的那些（编辑器里大量按钮是 TextView）。
     *
     * <p>为什么不做「全局装饰」：Android 的 {@code android:soundEffectsEnabled}
     * 走的是系统声音池，主题换不了它。要放主题包里的音效，
     * 只能在具体控件上挂监听。
     *
     * <p>不去动已经设置了 OnClickListener 的控件 —— 这里用
     * {@code setOnTouchListener} 而不是替换 click 监听，避免把业务逻辑覆盖掉。
     */
    public static void attachClickSounds(@Nullable android.view.View root) {
        if (root == null) {
            return;
        }
        int attached = attachRecursive(root);
        if (attached > 0) {
            Log.d(TAG, "挂了 " + attached + " 个控件的点击音效");
        }
    }

    /** @return 本次新挂上的控件数 */
    private static int attachRecursive(@NonNull android.view.View root) {
        int count = 0;
        if (isClickableControl(root)) {
            if (attachOne(root)) {
                count++;
            }
        }
        if (root instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                count += attachRecursive(group.getChildAt(i));
            }
        }
        return count;
    }

    private static boolean isClickableControl(@NonNull android.view.View v) {
        return v.isClickable() && (v instanceof android.widget.TextView
                || v instanceof android.widget.ImageButton);
    }

    private static boolean attachOne(@NonNull android.view.View v) {
        // 同一个 View 只挂一次：这个函数可能在同一棵树上被调用多次
        // （页面重建、切回前台都会重走），重复挂会一次点击播多次音。
        //
        // 用无参的 getTag/setTag 作标记 —— 它走 View 自己的一个独立槽位，
        // 不会和业务代码用 setTag(key, value) 放的任何对象冲突。
        Object tag = v.getTag();
        if (tag == CLICK_SOUND_ATTACHED || tag == AUDIO_SELF_HANDLED) {
            return false;
        }
        v.setTag(CLICK_SOUND_ATTACHED);
        v.setOnTouchListener((view, event) -> {
            if (event.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) {
                playClick(view);
            }
            // 返回 false：不消费事件，点击逻辑照常
            return false;
        });
        return true;
    }

    /** 标记用对象；按身份比较，不依赖 equals */
    private static final Object CLICK_SOUND_ATTACHED = new Object();

    /**
     * 操作失败时播放错误音效。
     *
     * <p>此前 {@link #playError} 没有任何调用点 —— 主题里配的 error 音效
     * 永远不会响。这里把它接到「导入失败 / 保存失败 / 删除失败」这类
     * 明确失败的分支上。
     */
    public static void playError(@NonNull Context context) {
        if (Settings.getSoundEffectsEnabled()) {
            play(context, KEY_ERROR);
        }
    }

    /** 提示成功 */
    public static void playSuccess(@NonNull Context context) {
        if (Settings.getSoundEffectsEnabled()) {
            play(context, KEY_SUCCESS);
        }
    }

    /**
     * 当前是否处于静音（铃声模式为 SILENT / VIBRATE，或勿扰模式）。
     *
     * <p>音效走 USAGE_ASSISTANCE_SONIFICATION，映射到铃声流，会被静音开关
     * 和勿扰模式掐掉。用户点「试听」没声音时,如果不说清楚原因，
     * 会以为音效文件坏了。
     */
    public static boolean isDeviceMuted(@NonNull Context context) {
        try {
            android.media.AudioManager am = (android.media.AudioManager)
                    context.getSystemService(Context.AUDIO_SERVICE);
            if (am == null) {
                return false;
            }
            // 勿扰模式：优先用 getCurrentInterruptionFilter（API 23+）
            android.app.NotificationManager nm = (android.app.NotificationManager)
                    context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) {
                try {
                    int filter = nm.getCurrentInterruptionFilter();
                    if (filter != android.app.NotificationManager.INTERRUPTION_FILTER_ALL) {
                        return true;
                    }
                } catch (Throwable ignored) {
                    // 没权限时读不到，忽略
                }
            }
            // 铃声模式：静音或仅振动都算「听不到」
            int mode = am.getRingerMode();
            int ringVol = am.getStreamVolume(android.media.AudioManager.STREAM_RING);
            if (mode == android.media.AudioManager.RINGER_MODE_SILENT
                    || mode == android.media.AudioManager.RINGER_MODE_VIBRATE) {
                return true;
            }
            // 铃声流音量为 0 同样听不到
            return ringVol == 0;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 播放某个键对应的音效 */
    public static void play(@NonNull Context context, @NonNull String key) {
        SoundPool p = ensurePool(context);
        if (p == null) {
            Log.w(TAG, "SoundPool 不可用，跳过: " + key);
            return;
        }
        // load() 内部已缓存 soundId，这里直接调用即可，不要在外面再查一次 ——
        // 否则「加载失败被缓存成 -1」之后永远走不到重试分支
        int soundId = load(context, key);
        if (soundId > 0) {
            try {
                int stream = p.play(soundId, 1f, 1f, 1, 0, 1f);
                // stream == 0 表示音效还没解码完（SoundPool 异步加载）。
                // 这种情况不补播：第一次点击本来就没有，之后就有。
                // 记一条日志，便于区分「没接线」和「第一次还没加载好」。
                Log.d(TAG, "play " + key + " soundId=" + soundId + " stream=" + stream);
            } catch (Exception e) {
                Log.w(TAG, "播放失败: " + key, e);
            }
        } else {
            Log.w(TAG, "音效未就绪: " + key + " (soundId=" + soundId + ")");
        }
    }

    /**
     * 换主题后调用：清掉已加载的缓存，下一次播放时按新主题重新加载。
     *
     * <p>不复用旧的 soundId —— 旧文件可能已经被删除（换主题 / 删主题包）。
     */
    public static void reload() {
        if (pool != null) {
            try {
                pool.release();
            } catch (Exception ignored) {
                // 释放失败不影响后续重新创建
            }
        }
        pool = null;
        soundIds.clear();
        loadedSources.clear();
    }

    /**
     * 换主题 / 改音效设置后调用：清缓存并按新主题重新预热。
     *
     * <p>和 {@link #reload()} 的区别是它会立刻把新主题的音效解码好。
     * 只 reload 不预热的话，换主题之后第一次点按钮同样会没声音 ——
     * 这正是「安装后第一次点击没声音」的同一个毛病，换主题时也会复现。
     *
     * @param context 任意 Context
     */
    public static void reloadAndPreload(@NonNull Context context) {
        reload();
        preload(context);
    }

    /**
     * 预热：提前把三个音效解码进 SoundPool。
     *
     * <p>为什么需要这个：SoundPool 的 {@code load()} 是<b>异步</b>的，
     * 解码完成前 {@code play()} 会返回 0（不发声）。之前的实现是「第一次点击
     * 才触发加载」，于是安装后第一次点按钮永远没声音 —— 用户会以为音效坏了。
     *
     * <p>在应用启动时（{@code MyApplication}）和换主题后各调一次，
     * 等用户真正点下去时文件早就解码好了。
     *
     * <p>加载完成后不额外做事：{@code play()} 内部已缓存 soundId，
     * 这里预热只是让它提前发生。
     */
    public static void preload(@NonNull Context context) {
        if (!Settings.getSoundEffectsEnabled()) {
            return; // 用户关了音效，没必要占内存
        }
        if (ensurePool(context) == null) {
            return;
        }
        for (String key : allKeys()) {
            load(context, key);
        }
    }

    @Nullable
    private static SoundPool ensurePool(@NonNull Context context) {
        if (pool != null) {
            return pool;
        }
        try {
            // 用 USAGE_ASSISTANCE_SONIFICATION：
            // 它在系统上映射到铃声/系统音效流，**跟随静音开关与勿扰模式**。
            //
            // 这是刻意选的：
            //   · 界面反馈音不该在用户开了静音后还响 —— 那是打扰；
            //   · 和系统自带的触摸音效行为一致，不会「系统静音了、只有这个应用在响」。
            //
            // 曾经改成 USAGE_GAME（跟媒体音量、不受静音影响）来解决
            // 「开了静音就听不到」的问题 —— 但那其实不是 bug，
            // 是静音开关在正常工作。用户确认要保留静音限制后改回。
            AudioAttributes attrs = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build();
            pool = new SoundPool.Builder()
                    .setMaxStreams(MAX_STREAMS)
                    .setAudioAttributes(attrs)
                    .build();
        } catch (Exception e) {
            Log.w(TAG, "创建 SoundPool 失败", e);
            pool = null;
        }
        return pool;
    }

    /**
     * 加载音频。优先主题包里的文件，回退到内置资源。
     *
     * @return soundId；失败返回 -1
     */
    @SuppressWarnings("ResultOfMethodCallIgnored")
    private static int load(@NonNull Context context, @NonNull String key) {
        SoundPool p = pool;
        if (p == null) {
            return -1;
        }
        int fallbackRes = rawFor(key);
        File themeFile = ThemeResolver.soundFile(context, key);
        String sourceKey = themeFile != null ? themeFile.getAbsolutePath()
                : (fallbackRes != 0 ? "raw:" + fallbackRes : null);
        if (sourceKey == null) {
            Log.d(TAG, "没有可用的音效: " + key);
            return -1;
        }
        // 与上次加载的来源相同就不再重复加载
        if (sourceKey.equals(loadedSources.get(key)) && soundIds.containsKey(key)
                && soundIds.get(key) > 0) {
            return soundIds.get(key);
        }
        loadedSources.put(key, sourceKey);
        try {
            int id = themeFile != null
                    ? p.load(themeFile.getAbsolutePath(), 1)
                    : p.load(context, fallbackRes, 1);
            soundIds.put(key, id);
            return id;
        } catch (Exception e) {
            Log.w(TAG, "加载音效失败: " + key, e);
            soundIds.put(key, -1);
            return -1;
        }
    }

    /** 内置兜底音频资源；不存在时返回 0 */
    /** @deprecated 直接用 {@link #fallbackRes(String)}，别维护两份映射 */
    @Deprecated
    private static int rawFor(@NonNull String key) {
        return fallbackRes(key);
    }
}
