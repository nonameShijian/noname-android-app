package com.widget.noname.function.functionversion.util;

import static com.kongzue.dialogx.dialogs.PopTip.tip;

import android.app.AppOpsManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.Bitmap;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.core.content.pm.ShortcutInfoCompat;
import androidx.core.content.pm.ShortcutManagerCompat;
import androidx.core.graphics.drawable.IconCompat;

import com.kongzue.dialogx.dialogs.MessageDialog;
import com.widget.noname.Settings;
import com.widget.noname.common.util.FileConstant;
import com.widget.noname.function.functionlibrary.data.VersionData;
import com.widget.noname.theme.IconChoices;
import com.widget.noname.util.VersionShortcutUtil;

import java.io.File;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 为版本列表里的某个版本创建桌面固定快捷方式。
 *
 * <p>图标来源与版本页卡片一致：优先从 HTML 项目里提取（manifest / link rel=icon /
 * icon.png），提取不到再用当前主题配置的应用图标。
 *
 * <p>固定快捷方式通过 {@link ShortcutManagerCompat#requestPinShortcut} 向桌面发起请求，
 * 由用户在桌面确认后生效，应用无法静默创建。
 *
 * <p>快捷方式点击后启动 {@code SplashScreenActivity}（沿用正常启动的启动页与检查流程），
 * 通过 Intent extra 传入版本目录，由 {@code LaunchActivity} 直接进入该版本游戏。
 */
public final class VersionShortcut {

    private VersionShortcut() {
    }

    public static void requestPin(@NonNull Context context, @NonNull VersionData data) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O
                || !ShortcutManagerCompat.isRequestPinShortcutSupported(context)) {
            tip(context.getString(com.widget.noname.function.functionlibrary.R.string
                    .shortcut_pin_unsupported)).iconError().show();
            return;
        }
        // 小米/Redmi/POCO 的「桌面快捷方式」是系统自带 AppOps 权限（默认关闭），
        // 未开启时 requestPinShortcut 会被系统静默拒绝、不弹任何窗口。
        // 这里先检测并在未授权时引导用户去「其他权限」开启。
        if (!isMiuiShortcutPermissionGranted(context)) {
            showMiuiShortcutPermissionGuide(context);
            return;
        }
        String path = data.getPath();
        if (path == null || path.isEmpty()) {
            return;
        }
        String label = data.getName();
        if (label == null || label.trim().isEmpty()) {
            label = new File(path).getName();
        }

        ShortcutInfoCompat info = buildInfo(context, shortcutId(path), label, path);

        boolean requested;
        try {
            requested = ShortcutManagerCompat.requestPinShortcut(context, info, null);
        } catch (Throwable t) {
            requested = false;
        }
        if (requested) {
            if (isXiaomiRom()) {
                tip(context.getString(com.widget.noname.function.functionlibrary.R.string
                        .shortcut_pin_requested)).show();
            } else {
                // 其它国产系统也可能把「创建桌面快捷方式」做成默认关闭的权限，
                // 而且没有统一 API 可检测：请求发出后用提示告知用户如何排查
                tip(context.getString(com.widget.noname.function.functionlibrary.R.string
                        .shortcut_pin_requested_check_permission)).show();
            }
        } else {
            tip(context.getString(com.widget.noname.function.functionlibrary.R.string
                    .shortcut_pin_failed)).iconError().show();
        }
    }

    // ---- 小米 / HyperOS 桌面快捷方式权限（MIUIOP 10017） ----

    /** MIUI 私有 AppOps 操作码：创建桌面快捷方式 */
    private static final int MIUI_OP_CREATE_SHORTCUT = 10017;

    private static boolean isXiaomiRom() {
        String manufacturer = Build.MANUFACTURER == null
                ? "" : Build.MANUFACTURER.toLowerCase(Locale.ROOT);
        String brand = Build.BRAND == null ? "" : Build.BRAND.toLowerCase(Locale.ROOT);
        return manufacturer.contains("xiaomi") || brand.contains("xiaomi")
                || brand.contains("redmi") || brand.contains("poco");
    }

    /**
     * 检测 MIUI/HyperOS 的「桌面快捷方式」权限是否已允许。
     * 非小米设备、或无法检测时返回 true（走系统默认流程）。
     */
    private static boolean isMiuiShortcutPermissionGranted(@NonNull Context context) {
        if (!isXiaomiRom()) {
            return true;
        }
        try {
            AppOpsManager appOps = (AppOpsManager) context.getSystemService(
                    Context.APP_OPS_SERVICE);
            if (appOps == null) {
                return true;
            }
            Method method = AppOpsManager.class.getMethod("checkOpNoThrow",
                    int.class, int.class, String.class);
            Object result = method.invoke(appOps, MIUI_OP_CREATE_SHORTCUT,
                    android.os.Process.myUid(), context.getPackageName());
            if (result instanceof Integer) {
                return (Integer) result == AppOpsManager.MODE_ALLOWED;
            }
        } catch (Throwable ignored) {
            // 权限码 / 反射接口在个别系统版本可能不同：无法判断时走系统默认流程
        }
        return true;
    }

    private static void showMiuiShortcutPermissionGuide(@NonNull Context context) {
        MessageDialog.build()
                .setTitle(context.getString(com.widget.noname.function.functionlibrary.R.string
                        .shortcut_miui_permission_title))
                .setMessage(context.getString(com.widget.noname.function.functionlibrary.R.string
                        .shortcut_miui_permission_message))
                .setOkButton(context.getString(com.widget.noname.function.functionlibrary.R.string
                        .shortcut_miui_permission_go), (dialog, v) -> {
                    openMiuiPermissionEditor(context);
                    return false;
                })
                .setCancelButton(android.R.string.cancel)
                .show();
    }

    private static void openMiuiPermissionEditor(@NonNull Context context) {
        Intent intent = new Intent("miui.intent.action.APP_PERM_EDITOR");
        intent.setClassName("com.miui.securitycenter",
                "com.miui.permcenter.permissions.PermissionsEditorActivity");
        intent.putExtra("extra_pkgname", context.getPackageName());
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            context.startActivity(intent);
        } catch (Throwable t) {
            // 兜底：打开系统应用详情页
            try {
                Intent fallback = new Intent(
                        android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        android.net.Uri.parse("package:" + context.getPackageName()));
                fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(fallback);
            } catch (Throwable ignored) {
            }
        }
    }

    /**
     * 升级已固定在桌面上的旧快捷方式：
     * 旧版本创建的快捷方式指向 SplashScreenActivity（会先显示 LaunchActivity 界面），
     * 这里把它们的目标改成直接进入 MainActivity。失败的留给旧入口兼容处理。
     */
    public static void upgradePinnedShortcuts(@NonNull Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return;
        }
        try {
            ShortcutManager shortcutManager = context.getSystemService(ShortcutManager.class);
            if (shortcutManager == null) {
                return;
            }
            List<ShortcutInfo> pinned = shortcutManager.getPinnedShortcuts();
            if (pinned == null || pinned.isEmpty()) {
                return;
            }
            List<ShortcutInfoCompat> updates = new ArrayList<>();
            for (ShortcutInfo s : pinned) {
                String id = s.getId();
                if (id == null || !id.startsWith(VersionShortcutUtil.SHORTCUT_ID_PREFIX)
                        || !s.isEnabled()) {
                    continue;
                }
                Intent oldIntent = s.getIntent();
                if (oldIntent == null) {
                    continue;
                }
                String path = oldIntent.getStringExtra(FileConstant.SHORTCUT_EXTRA_GAME_PATH);
                if (path == null || path.isEmpty()) {
                    continue;
                }
                ComponentName comp = oldIntent.getComponent();
                boolean alreadyNew = comp != null
                        && "com.widget.noname.MainActivity".equals(comp.getClassName())
                        && (oldIntent.getFlags() & Intent.FLAG_ACTIVITY_CLEAR_TASK) == 0;
                if (alreadyNew) {
                    continue; // 已经是新目标且不会清任务
                }
                CharSequence shortLabel = s.getShortLabel();
                String label = shortLabel != null ? shortLabel.toString() : new File(path).getName();
                updates.add(buildInfo(context, id, label, path));
            }
            if (!updates.isEmpty()) {
                ShortcutManagerCompat.updateShortcuts(context, updates);
            }
        } catch (Throwable ignored) {
            // 桌面不支持 / 快捷方式已被用户移除：忽略即可，旧入口仍能工作
        }
    }

    @NonNull
    private static ShortcutInfoCompat buildInfo(@NonNull Context context, @NonNull String id,
                                                @NonNull String label, @NonNull String path) {
        // 显式 Intent：明确指定组件，避免被其它应用劫持。
        // 直接进入游戏 Activity，不经过 SplashScreenActivity / LaunchActivity，
        // 避免先闪一下主界面再跳转。
        Intent launchIntent = new Intent(Intent.ACTION_MAIN);
        launchIntent.setComponent(new ComponentName(context.getPackageName(),
                "com.widget.noname.MainActivity"));
        launchIntent.putExtra(FileConstant.SHORTCUT_EXTRA_GAME_PATH, path);
        // 不设置 FLAG_ACTIVITY_CLEAR_TASK：
        // 当前游戏还在后台时，点击快捷方式应通过 onNewIntent 把已有任务带回前台并恢复当前界面；
        // 只有确实需要切换版本时才由 MainActivity 自己结束旧进程。
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);

        return new ShortcutInfoCompat.Builder(context, id)
                .setShortLabel(label)
                .setLongLabel(label)
                .setIcon(buildIcon(context, path))
                .setIntent(launchIntent)
                .build();
    }

    /** 同一个版本目录固定同一个 id，重复添加时由桌面更新已有快捷方式 */
    @NonNull
    private static String shortcutId(@NonNull String path) {
        return VersionShortcutUtil.shortcutIdForPath(path);
    }

    @NonNull
    private static IconCompat buildIcon(@NonNull Context context, @NonNull String path) {
        Bitmap bitmap = HtmlProjectIcon.load(new File(path));
        if (bitmap != null) {
            return IconCompat.createWithBitmap(toSquare(bitmap, 256));
        }
        int res = 0;
        try {
            res = IconChoices.resolve(context, Settings.getAppIcon());
        } catch (Throwable ignored) {
        }
        if (res == 0) {
            res = context.getApplicationInfo().icon;
        }
        return IconCompat.createWithResource(context, res);
    }

    @NonNull
    private static Bitmap toSquare(@NonNull Bitmap source, int size) {
        int w = source.getWidth();
        int h = source.getHeight();
        if (w <= 0 || h <= 0) {
            return source;
        }
        int side = Math.min(w, h);
        Bitmap square = source;
        if (w != h) {
            square = Bitmap.createBitmap(source, (w - side) / 2, (h - side) / 2, side, side);
        }
        if (square.getWidth() != size) {
            square = Bitmap.createScaledBitmap(square, size, size, true);
        }
        return square;
    }
}
