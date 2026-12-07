package com.widget.noname.function;

import static android.content.Context.MODE_PRIVATE;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.util.Log;

import androidx.annotation.NonNull;

import static com.kongzue.dialogx.dialogs.PopTip.tip;

import com.kongzue.dialogx.DialogX;
import com.kongzue.dialogx.dialogs.MessageDialog;
import com.kongzue.dialogx.util.DialogListBuilder;
import com.tencent.mmkv.MMKV;
import com.widget.noname.Settings;
import com.widget.noname.common.function.BaseFunction;
import com.widget.noname.common.util.FileConstant;
import com.widget.noname.common.util.TutorialConstant;
import com.widget.noname.tutorial.Tutorial;
import com.widget.noname.tutorial.TutorialDirector;
import com.widget.noname.eventbus.GameStartEvent;

import org.greenrobot.eventbus.EventBus;

import java.io.File;

public class FunctionGameShell extends BaseFunction {
    private static final String TAG = "FunctionGameShell";
    public FunctionGameShell(@NonNull Context context) {
        super(context);
    }

    @Override
    public boolean hasView() {
        return false;
    }

    private Tutorial buildTutorial() {
        return Tutorial
                .builder(TutorialConstant.TUTORIAL_IN_FUNCTION_GAME_SHELL,
                        com.widget.noname.function.functionlibrary.R.string.tutorial_page_start)
                .message(com.widget.noname.function.functionlibrary.R.string.tutorial_gameshell_01)
                .message(com.widget.noname.function.functionlibrary.R.string.tutorial_gameshell_03)
                .build();
    }

    private DialogListBuilder createTutorial() {
        return TutorialDirector.build(getContext(), buildTutorial(), this::checkAndStartGame);
    }

    private boolean check() {
        if (!Settings.hasAgreedToPrivacyPolicy()) {
            tip(com.widget.noname.function.functionlibrary.R.string.permission_require_privacy_agreement).iconError().show();
            return false;
        }

        String path = MMKV.defaultMMKV().getString(FileConstant.GAME_PATH_KEY, null);

        if (path == null) {
            tip(com.widget.noname.function.functionlibrary.R.string.gamemain_error_not_set).iconError().show();
            return false;
        }

        File gamePath = new File(path);

        if (!gamePath.exists() || !gamePath.isDirectory()) {
            MMKV.defaultMMKV().remove(FileConstant.GAME_PATH_KEY);
            tip(com.widget.noname.function.functionlibrary.R.string.gamemain_error_not_set_or_invalid).iconError().show();
            return false;
        }

        // 判断是否是空文件夹
        if (gamePath.listFiles() == null || gamePath.listFiles().length == 0) {
            MMKV.defaultMMKV().remove(FileConstant.GAME_PATH_KEY);
            tip(com.widget.noname.function.functionlibrary.R.string.gamemain_error_directory_empty).iconError().show();
            return false;
        }

        // 判断里面没有任何html文件，以及game/game.js
        File gameJsFile = new File(gamePath, "game/game.js");
        if (!hasHtmlFiles(gamePath)) {
            if (!gameJsFile.exists()) {
                MMKV.defaultMMKV().remove(FileConstant.GAME_PATH_KEY);
                tip(com.widget.noname.function.functionlibrary.R.string.gamemain_error_missing_required_files).iconError().show();
                return false;
            }
        }

        // 有game/game.js的情况，如果没有importmap.js则创建
        File importmapFile = new File(gamePath, "game/importmap.js");
        if (gameJsFile.exists() && (!importmapFile.exists() || importmapFile.isDirectory())) {
            importmapFile.delete();
            importmapFile.getParentFile().mkdirs();
            try {
                importmapFile.createNewFile();
            } catch (Exception e) {
                e.printStackTrace();
                tip(com.widget.noname.function.functionlibrary.R.string.gamemain_error_create_importmap_failed).iconWarning().show();
            }
        }

        return true;
    }

    private void checkAndStartGame() {
        if (!check()) {
            return;
        }

        // 发送游戏开始事件
        EventBus.getDefault().post(new GameStartEvent("游戏开始"));

        try {
            Intent intent = new Intent();
            intent.setComponent(new ComponentName(getContext().getPackageName(), "com.widget.noname.MainActivity"));
            getContext().startActivity(intent);
            ((Activity) getContext()).overridePendingTransition(com.widget.noname.function.functionlibrary.R.anim.zoom_in, com.widget.noname.function.functionlibrary.R.anim.zoom_out);
        } catch (Exception e) {
            tip(e.getMessage()).iconError().show();
        }
    }

    @Override
    public void onClick() {
        if (!TutorialDirector.isCompleted(getContext(), TutorialConstant.TUTORIAL_IN_FUNCTION_GAME_SHELL)) {
            DialogListBuilder builder = createTutorial();
            builder.show();
        } else {
            checkAndStartGame();
        }
    }

    /**
     * 检查目录中是否包含HTML文件
     * @param directory 游戏根目录
     * @return 是否包含HTML文件
     */
    private boolean hasHtmlFiles(File directory) {
        File[] files = directory.listFiles();
        if (files != null) {
            for (File file : files) {
                if (file.isFile() && file.getName().toLowerCase().endsWith(".html")) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * 获取当前应用版本
     */
    private String getCurrentAppVersion() {
        try {
            String packageName = getContext().getPackageName();
            return getContext().getPackageManager().getPackageInfo(packageName, 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            Log.e(TAG, "获取应用版本失败", e);
            return "0.0.0"; // 返回默认版本号
        }
    }

    /**
     * 判断指定版本号是否为内测版
     * @return true: 内测版, false: 正式版
     */
    private boolean isBetaVersion() {
        String versionName = getCurrentAppVersion();
        if (versionName == null || versionName.isEmpty()) {
            return false;
        }

        try {
            // 分割版本号，例如 "1.2.3" -> ["1", "2", "3"]
            String[] parts = versionName.split("\\.");

            // 检查是否有第三位
            if (parts.length >= 3) {
                // 获取第三位数字
                int thirdPart = Integer.parseInt(parts[2]);
                return thirdPart > 0;
            }
        } catch (NumberFormatException e) {
            Log.e(TAG, "解析版本号失败: " + versionName, e);
        }

        return false;
    }
}
