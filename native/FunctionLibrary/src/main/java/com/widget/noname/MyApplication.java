package com.widget.noname;

import static com.kongzue.dialogx.dialogs.PopTip.tip;

import android.annotation.SuppressLint;
import android.app.Application;
import android.content.Context;
import android.graphics.Typeface;
import android.os.Build;
import android.util.DisplayMetrics;
import android.webkit.WebView;

import androidx.appcompat.app.AppCompatDelegate;

import com.kongzue.dialogx.DialogX;
import com.kongzue.dialogx.dialogs.MessageDialog;
import com.kongzue.dialogx.dialogs.PopTip;
import com.kongzue.dialogx.interfaces.DialogXStyle;
import com.kongzue.dialogx.interfaces.OnDialogButtonClickListener;
import com.kongzue.dialogx.style.MaterialStyle;
import com.tencent.mmkv.MMKV;
import com.widget.noname.common.manager.FontManager;
import com.widget.noname.common.manager.ThreadManager;
import com.widget.noname.common.util.FileConstant;
import com.widget.noname.function.functionlibrary.R;
import com.widget.noname.okhttp.DownloadService;
import com.widget.noname.theme.ThemeManager;
import com.widget.noname.theme.ThemeResolver;

import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MyApplication extends Application {
    private static final String TAG = "MyApplication";
    private static Typeface typeface = null;
    private static ExecutorService threadPool = null;
    @SuppressLint("StaticFieldLeak")
    private static Context context = null;

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(base);
    }

    @Override
    public void onCreate() {
        super.onCreate();

        CrashHandler.register(this);

        if (MyApplication.class.getSuperclass() != Application.class) {
            throw new RuntimeException("this class is not MyApplication");
        }

        context = this;

        // SAK.init(this, config);

        // if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        //            NotificationManager nm = getSystemService(NotificationManager.class);
        //            List<NotificationChannel> channels = nm.getNotificationChannels();
        //
        //            for (NotificationChannel channel : channels) {
        //                try {
        //                    nm.deleteNotificationChannel(channel.getId());
        //                } catch (SecurityException e) {
        //                    Log.e("DownloadService", "无法删除渠道: " + channel.getId(), e);
        //                }
        //            }
        //        }

        DownloadService.createNotificationChannel(this);

        ThemeManager.init(this);
        // WebViewManager.prepare(this);
        MMKV.initialize(this);
        // 日夜模式要在主题解析之前定下来：ThemeResolver 会按 uiMode 选浅色/深色色板，
        // 这里先把 AppCompatDelegate 设好，后面的读取结果才是对的。
        applyNightMode();
        // 主题解析要在界面（含 DialogX）之前加载：界面从这里取色、取尺寸、取字体
        ThemeResolver.reload(this);
        initDialogX(this);

        // 功能按钮的点击音效。NonameUI 是底层模块，不能反向依赖本模块，
        // 所以由这里把实现注入进去（见 NButton.OnAudioFeedbackListener）。
        com.widget.noname.nonameui.NButton.setAudioFeedbackListener(
                com.widget.noname.theme.SoundEffects::playClick);

        // 提前把音效解码好。
        // SoundPool 的 load() 是异步的，不预热的话「安装后第一次点按钮」永远没声音
        // （解码还没完成，play() 返回 0），用户会以为音效坏了。
        // 放后台线程：解码要读文件，不该卡启动。
        final Context appContext = getApplicationContext();
        new Thread(() -> {
            try {
                com.widget.noname.theme.SoundEffects.preload(appContext);
            } catch (Throwable t) {
                android.util.Log.w("MyApplication", "音效预热失败", t);
            }
        }, "sound-preload").start();

        // 加载字体
        typeface = Typeface.createFromAsset(getAssets(), "font/xingkai.ttf");
        FontManager.getInstance().setTypeFace("xingkai", typeface);
        threadPool = Executors.newFixedThreadPool(3);
        ThreadManager.getInstance().init(threadPool);

        createExitListener();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            String processName = getProcessName();
            // devtools进程
            if (processName != null && processName.endsWith(":devtools")) {
                try {
                    WebView.setDataDirectorySuffix("devtools");
                } catch (Exception e) {
                    tip(R.string.config_info_webview_data_isolation_enabled).iconError().show();
                    e.printStackTrace();
                }
            }
            // 主进程不再在这里设置游戏数据目录后缀：
            // 桌面快捷方式可能在进程刚启动时（Application.onCreate 之后）才确定要进入哪个版本，
            // 这里用 MMKV 里的旧主体设置会把新版本的数据写进旧版本目录。
            // 改由 LaunchActivity / MainActivity 在创建 WebView 之前调用 WebViewDataDir.ensureApplied()。
        }
    }

    /**
     * 应用当前的界面字体。
     *
     * <p><b>主题字体优先</b>：主题声明了 {@code typography.font_file} 且能加载时用它，
     * 否则用内置的 xingkai。这样没配字体的主题外观完全不变，
     * 配了的主题才覆盖 —— 而不是二选一。
     *
     * <p>注意不能改成「只在某些页面套主题字体」：这里是全局默认字体，
     * 各处 {@code MyApplication.getTypeface()} 都走这里。
     */
    public static Typeface getTypeface() {
        try {
            Typeface themed = com.widget.noname.theme.ThemeResolver.typeface(getContext());
            if (themed != null) {
                return themed;
            }
        } catch (Throwable ignored) {
            // 主题还没加载或 context 为空时退回内置字体
        }
        return typeface;
    }

    public static ExecutorService getThreadPool() {
        return threadPool;
    }

    public static Context getContext() {
        return context;
    }

    public static OnDialogButtonClickListener createExitListener() {
        return (dialog, which) -> {
            android.os.Process.killProcess(android.os.Process.myPid());
            System.exit(0);
            return false;
        };
    }

    public static void initDialogX(Context context) {
        // 获取屏幕显示 metrics
        DisplayMetrics displayMetrics = context.getResources().getDisplayMetrics();
        // 获取屏幕的较大边
        int largerScreenDimension = Math.max(displayMetrics.widthPixels, displayMetrics.heightPixels);
        // 按照较大边的一半来设置dialog最大宽度
        DialogX.dialogMaxWidth = largerScreenDimension / 2;
        // 设置主题样式（统一入口：启动与设置页切换走同一条路径，避免两处逻辑各写一份）
        applyDialogTheme();
        // 设置亮色/暗色（在启动下一个对话框时生效）
        DialogX.globalTheme = DialogX.THEME.AUTO;
        // 设置 InputDialog 自动弹出键盘
        DialogX.autoShowInputKeyboard = true;
        // 设置默认对话框默认是否可以点击外围遮罩区域或返回键关闭，此开关不影响提示框（TipDialog）以及等待框（TipDialog）
        DialogX.cancelable = true;
        // 设置默认提示框及等待框（WaitDialog、TipDialog）默认是否可以关闭
        DialogX.cancelableTipDialog = false;
        // 是否自动在主线程执行
        DialogX.autoRunOnUIThread = true;
        // 使用振动反馈（影响 WaitDialog、TipDialog）
        DialogX.useHaptic = true;
        // 开启沉浸式适配
        DialogX.enableImmersiveMode = true;
        // 忽略左右两侧的非安全区（以处理对于部分 activity 在存在刘海屏的设备上横屏显示时，对话框左侧出现边距的问题）
        DialogX.ignoreUnsafeInsetsHorizontal = false;
        // 销毁对话框时自动回收内存
        DialogX.autoGC = true;

        // 允许多个 PopTip 同时弹出多个实例
        DialogX.onlyOnePopTip = false;
        // 设置全局 PopTip入场动画
        PopTip.overrideEnterAnimRes = com.widget.noname.function.functionlibrary.R.anim.zoom_in;
        // 设置全局 PopTip出场动画
        PopTip.overrideExitAnimRes = com.widget.noname.function.functionlibrary.R.anim.zoom_out;

        // 设置全局 MessageDialog 入场动画
        MessageDialog.overrideEnterAnimRes = com.widget.noname.function.functionlibrary.R.anim.zoom_in;
        // 设置全局 MessageDialog 出场动画
        MessageDialog.overrideExitAnimRes = com.widget.noname.function.functionlibrary.R.anim.zoom_out;

        DialogX.init(context);
    }

    /**
     * 按当前设置应用 DialogX 全局样式。
     *
     * <p>启动时（{@link #initDialogX}）、设置页切换「对话框样式」、以及切换主题时
     * 都走这里，避免多处各写一份逻辑。
     *
     * <p>具体逻辑见 {@link com.widget.noname.theme.DialogThemeResolver#apply(Context)}：
     * 先加载预置样式，再按需叠加主题包的 {@code dialogx} 段。
     *
     * <p>注意：预置样式是按类名反射加载的（{@link Settings#getDialogTheme()}），
     * R8 开启后需要 keep 规则，见 FUTURE.md 关于构建优化的说明。
     *
     * @return 是否成功加载了所选的预置样式；false 表示已回退到 MaterialStyle
     */
    public static boolean applyDialogTheme() {
        Context ctx = context;
        if (ctx == null) {
            // 启动极早期（或单元测试）还没有 Application 上下文时，只加载预置样式
            return com.widget.noname.theme.DialogThemeResolver.applyPresetStyle();
        }
        return com.widget.noname.theme.DialogThemeResolver.apply(ctx);
    }

    /**
     * 把「日夜模式」设置映射成 {@link AppCompatDelegate#setDefaultNightMode}。
     *
     * <p>这是整个日夜方案的开关点：
     * <ul>
     *   <li>它决定资源限定符，于是 {@code values-night/} 生效；</li>
     *   <li>{@code ThemeResolver.isNight()} 读的 uiMode 随之变化，
     *       主题包的 {@code colors_dark} 色板被启用；</li>
     *   <li>DialogX 设成 {@code THEME.AUTO} 后也按同一 uiMode 切换内建深浅取值。</li>
     * </ul>
     * 三处共用同一个来源，不会出现「页面变深了但弹窗还是浅的」这种割裂。
     */
    public static void applyNightMode() {
        String mode = Settings.getNightMode();
        int delegateMode;
        if (Settings.NIGHT_MODE_LIGHT.equals(mode)) {
            delegateMode = AppCompatDelegate.MODE_NIGHT_NO;
        } else if (Settings.NIGHT_MODE_DARK.equals(mode)) {
            delegateMode = AppCompatDelegate.MODE_NIGHT_YES;
        } else {
            delegateMode = AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
        }
        AppCompatDelegate.setDefaultNightMode(delegateMode);
    }

    /**
     * 日夜模式改变后的收尾：重新应用 DialogX 主题。
     *
     * <p>Activity 会因为 uiMode 变化自动重建（主题色板在 onViewCreated 里读，
     * 重建后自然是新的一套），但 DialogX 的全局字段是静态的，必须手动刷新，
     * 否则「系统切夜间了，弹窗还是浅色」。
     */
    public static void onNightModeChanged() {
        applyNightMode();
        applyDialogTheme();
        com.widget.noname.theme.SoundEffects.reload();
    }
}
