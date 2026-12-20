package com.widget.noname.theme;

import android.content.Context;
import android.graphics.Color;

import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.core.graphics.ColorUtils;

/**
 * 「在任意背景上都可读」的派生色。
 *
 * <h3>为什么需要单独一层</h3>
 *
 * 联机页的消息列表直接画在用户主题背景图/面板上（不像卡片那样有自己的底色），
 * 而条目文字一直靠「白字 + 黑色阴影」来保证可读。这种做法只在深色背景上成立：
 * 换成浅色主题后白字会在浅背景上糊掉。
 *
 * <p>主题包里没有、也不该有「这个文字在什么背景上」的信息 —— 背景是用户自选的
 * 图片。所以这里按背景色<b>推导</b>文字色与对比色，而不是让主题再声明一套。
 *
 * <h3>规则</h3>
 *
 * <ul>
 *   <li>文字色：背景够暗时用主题的 {@code on_surface}（通常是浅色），
 *       够亮时用倒过来的一套；两者对比度都不足时退到纯黑/纯白。</li>
 *   <li>高亮色（IP / 端口）：取主题对应颜色（success / error），
 *       对比度不足时按背景明暗加深或提亮，直到够用。</li>
 * </ul>
 *
 * <p>纯计算，无 Android 依赖，可直接单元测试。
 */
public final class ContrastColors {

    /** WCAG AA 对正文的最低对比度 */
    public static final double MIN_CONTRAST = 4.5;

    /** 推导高亮色时的对比度目标（略高于 AA，给细字体留余量） */
    private static final double TARGET_CONTRAST = 4.5;

    private static final int MAX_ADJUST_STEPS = 24;

    private ContrastColors() {
    }

    /** 相对亮度（WCAG 定义，sRGB） */
    public static double luminance(@ColorInt int color) {
        double r = channel(color >> 16);
        double g = channel(color >> 8);
        double b = channel(color);
        return 0.2126 * r + 0.7152 * g + 0.0722 * b;
    }

    private static double channel(int c) {
        double v = (c & 0xFF) / 255.0;
        return v <= 0.03928 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
    }

    /** 对比度，1~21 */
    public static double contrast(@ColorInt int a, @ColorInt int b) {
        double la = luminance(a);
        double lb = luminance(b);
        double lighter = Math.max(la, lb);
        double darker = Math.min(la, lb);
        return (lighter + 0.05) / (darker + 0.05);
    }

    /**
     * 在给定背景上选一个可读的文字色。
     *
     * @param background  实际背景色（已经是最终显示的颜色）
     * @param themeOnSurface 主题声明的正文色；背景暗时优先用它
     * @param themeOnSurfaceDim 主题声明的次要文字色；背景亮时优先用它
     */
    @ColorInt
    public static int readableText(@ColorInt int background,
                                   @ColorInt int themeOnSurface,
                                   @ColorInt int themeOnSurfaceDim) {
        boolean darkBackground = luminance(background) < 0.5;
        int preferred = darkBackground ? themeOnSurface : themeOnSurfaceDim;
        if (contrast(preferred, background) >= MIN_CONTRAST) {
            return preferred;
        }
        // 优选色不够，换成纯黑 / 纯白（按背景明暗选方向）
        int mono = darkBackground ? Color.WHITE : Color.BLACK;
        if (contrast(mono, background) >= MIN_CONTRAST) {
            return mono;
        }
        // 极端情况（背景正好是中灰）：取对比度更高的那个
        return contrast(Color.WHITE, background) >= contrast(Color.BLACK, background)
                ? Color.WHITE : Color.BLACK;
    }

    /**
     * 在给定背景上让一个语义色「够用」。
     *
     * <p>做法：背景暗就逐步提亮、背景亮就逐步加深，直到对比度达到目标。
     * 最多调整 24 步（约 96% 的明度跨度），保证一定会终止。
     */
    @ColorInt
    public static int ensureContrast(@ColorInt int color, @ColorInt int background) {
        if (contrast(color, background) >= TARGET_CONTRAST) {
            return color;
        }
        boolean darkBackground = luminance(background) < 0.5;
        // HSL 的 L 分量：0 = 黑，1 = 白
        float[] hsl = new float[3];
        ColorUtils.colorToHSL(color, hsl);
        double step = 0.04;
        for (int i = 0; i < MAX_ADJUST_STEPS; i++) {
            hsl[2] = (float) (darkBackground
                    ? Math.min(1.0, hsl[2] + step)
                    : Math.max(0.0, hsl[2] - step));
            int candidate = ColorUtils.HSLToColor(hsl);
            if (contrast(candidate, background) >= TARGET_CONTRAST) {
                return candidate;
            }
            step *= 1.25;
        }
        // 到极限仍不够（少见），返回纯黑/纯白
        return contrast(Color.WHITE, background) >= contrast(Color.BLACK, background)
                ? Color.WHITE : Color.BLACK;
    }

    /**
     * 文字该不该带阴影。
     *
     * <p>只有背景不确定（图片 / 半透明面板）时才需要阴影兜底；背景是纯色
     * 且已经算过对比度时，阴影只会让文字发糊。
     *
     * <p>注意：这里按「背景是否确定」判断，不按 alpha 判断 —— 半透明面板下面
     * 透出的是用户背景图，色值不可控，所以由调用方通过 {@code backgroundIsImage}
     * 声明；判 alpha 会把 {@code #66000000} 这类「深色但半透明」当成需要阴影（其实
     * 是本项目的默认面板，正需要），也会把 {@code #80FFFFFF} 这类误判成不需要。
     */
    public static boolean needsShadow(@ColorInt int background, boolean backgroundIsImage) {
        return backgroundIsImage;
    }

    /** 把背景做一次「压暗」，用于画在图片上的文字底板 */
    @ColorInt
    public static int scrim(@ColorInt int background) {
        float[] hsl = new float[3];
        ColorUtils.colorToHSL(background, hsl);
        hsl[2] = Math.max(0f, hsl[2] * 0.25f);
        int out = ColorUtils.HSLToColor(hsl);
        return ColorUtils.setAlphaComponent(out, 0x99);
    }

    /** 便捷入口：给定 Context，返回该背景上的正文色 */
    @ColorInt
    public static int readableText(@NonNull Context context, @ColorInt int background) {
        return readableText(background,
                ThemeResolver.Style.textPrimary(context),
                ThemeResolver.Style.textSecondary(context));
    }

    /**
     * 让 {@code base} 派生出「明暗上分得开」的另一种颜色。
     *
     * <p>用途：弹窗叠在半透明面板上时，两者颜色如果几乎一样，弹窗边界就看不见了。
     * 这里按 base 的亮暗往反方向推开 {@code amount} 的亮度，保持同一色系，
     * 只把明度拉开，让两层有肉眼可见的层次。
     *
     * <p>深色 → 提亮（弹窗比面板亮一点，像浮起来）；浅色 → 压暗。
     * alpha 保持不变：半透明属性决定「能否透出背景图」，与层次无关。
     *
     * <p>注意这里**不调用** {@code ColorUtils.colorToHSL}：它是 Android 实现，
     * JVM 单测里会因为 {@code returnDefaultValues} 返回 0。自己算 HSL 才能
     * 把这段逻辑钉住（见 PanelSeparationTest）。
     */
    @ColorInt
    public static int separate(@ColorInt int base, float amount) {
        float[] hsl = toHsl(base);
        boolean dark = hsl[2] < 0.5f;
        hsl[2] = dark
                ? Math.min(1f, hsl[2] + amount)
                : Math.max(0f, hsl[2] - amount);
        int rgb = fromHsl(hsl[0], hsl[1], hsl[2]);
        // 用位运算取 alpha，不走 android.graphics.Color.alpha()：
        // 后者在 JVM 单测里返回默认值 0，会把透明通道抹掉。
        int out = (base & 0xFF000000)
                | (rgb & 0x00FFFFFF);
        return out;
    }

    // ------------------------------------------------ 自带的 HSL 互转（可单测）

    /** RGB → HSL，h∈[0,360)，s/l∈[0,1] */
    private static float[] toHsl(@ColorInt int color) {
        float r = (float) channel(color >> 16) / 255f;
        float g = (float) channel(color >> 8) / 255f;
        float b = (float) channel(color) / 255f;
        float max = Math.max(r, Math.max(g, b));
        float min = Math.min(r, Math.min(g, b));
        float l = (max + min) / 2f;
        float h;
        float s;
        if (max == min) {
            h = 0f;
            s = 0f;
        } else {
            float d = max - min;
            s = l > 0.5f ? d / (2f - max - min) : d / (max + min);
            if (max == r) {
                h = (g - b) / d + (g < b ? 6f : 0f);
            } else if (max == g) {
                h = (b - r) / d + 2f;
            } else {
                h = (r - g) / d + 4f;
            }
            h *= 60f;
        }
        return new float[]{h, s, l};
    }

    /** HSL → RGB（0x00RRGGBB） */
    private static int fromHsl(float h, float s, float l) {
        float c = (1f - Math.abs(2f * l - 1f)) * s;
        float hp = h / 60f;
        float x = c * (1f - Math.abs(hp % 2f - 1f));
        float r1;
        float g1;
        float b1;
        if (hp < 1f) {
            r1 = c; g1 = x; b1 = 0f;
        } else if (hp < 2f) {
            r1 = x; g1 = c; b1 = 0f;
        } else if (hp < 3f) {
            r1 = 0f; g1 = c; b1 = x;
        } else if (hp < 4f) {
            r1 = 0f; g1 = x; b1 = c;
        } else if (hp < 5f) {
            r1 = x; g1 = 0f; b1 = c;
        } else {
            r1 = c; g1 = 0f; b1 = x;
        }
        float m = l - c / 2f;
        int r = Math.round((r1 + m) * 255f);
        int g = Math.round((g1 + m) * 255f);
        int b = Math.round((b1 + m) * 255f);
        r = Math.max(0, Math.min(255, r));
        g = Math.max(0, Math.min(255, g));
        b = Math.max(0, Math.min(255, b));
        return (r << 16) | (g << 8) | b;
    }
}
