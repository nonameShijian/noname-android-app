package com.widget.noname.theme;

import androidx.annotation.NonNull;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * 主题键的「能力边界」清单。
 *
 * <p>为什么要有这个类：manifest 支持的键比应用实际用到的多。
 * 审计时发现一批键能被解析、却没有任何代码读取 ——
 * 如果编辑器照样把它们列出来，用户改了看不到变化，会以为是 bug；
 * README 如果照样写「这个键控制某某」，更是直接误导。
 *
 * <p>把「暂不生效」集中成一份名单，编辑器和文档都按它来，
 * 就不会出现几处各写一份、逐渐走样的情况。
 *
 * <p><b>维护方式</b>：某键补上了使用点，就把名字从这里删掉；
 * 删除后 {@code UnsupportedThemeKeysTest} 会提醒你同步 README。
 */
public final class ThemeKeys {

    /**
     * 能解析、但应用里目前没有读取点的键。
     *
     * <p>改了不会有任何可见效果。保持在这里是为了「明确知道它没生效」，
     * 而不是假装它有效。
     */
    public static final Set<String> TEMPORARILY_UNUSED = Collections.unmodifiableSet(
            new LinkedHashSet<>(Arrays.asList(
                    // 颜色：这几个确实没有合理的落地位置。
                    // player_bar / player_background 是刻意不跟随主题的
                    // （视频播放器保持中性深色，避免主题把播放器染得看不清）。
                    // accent 已有回落到主色的实现，为避免「配了也不明显」
                    // 先不在编辑器里暴露。
                    "player_bar", "player_background", "accent"
            )));

    private ThemeKeys() {
    }

    /** 该键目前是否有可见效果 */
    public static boolean isWired(@NonNull String key) {
        return !TEMPORARILY_UNUSED.contains(key);
    }
}
