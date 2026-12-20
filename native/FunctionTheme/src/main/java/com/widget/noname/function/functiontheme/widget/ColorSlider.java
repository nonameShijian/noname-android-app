package com.widget.noname.function.functiontheme.widget;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * 主题编辑器的取色条。
 *
 * <p>刻意自己画而不引入取色库：
 * <ul>
 *   <li>主题编辑器只需要「选个颜色」，不需要吸管、调色盘、历史记录那一整套；</li>
 *   <li>多一个依赖就是多一份体积和一份维护；</li>
 *   <li>滑杆式取色比色轮更适合「微调一个已有的配色」这个场景。</li>
 * </ul>
 *
 * <p>色相横轴 + 明度纵轴：横着拖换色相，竖着拖换深浅。
 * 饱和度固定为 1，因为主题配色里很少需要低饱和度的值，
 * 而少一个维度就少一次「调了半天不知道动的是哪个」。
 */
public class ColorSlider extends View {

    /** 回调：颜色被用户改变（拖动中会连续触发） */
    public interface OnColorChangedListener {
        void onColorChanged(int color);
    }

    private static final int STEPS = 36;

    /**
     * 明度上下限：贴到 0/1 会变纯黑/纯白，滑杆落在最边缘，
     * 用户几乎不可能精确拖回来，等于把颜色弄丢。
     * 外部明度滑杆也按这个区间映射。
     */
    public static final float MIN_LIGHTNESS = 0.04f;
    public static final float MAX_LIGHTNESS = 0.96f;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint border = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint thumb = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    /** 当前颜色的色相 [0,360) 与明度 [0,1] */
    private float hue = 0f;
    private float lightness = 0.5f;
    private int alpha = 0xFF;
    /** 饱和度：没有滑杆可调，但必须保留原值（见 getColor） */
    private float saturation = 1f;

    @Nullable
    private OnColorChangedListener listener;

    public ColorSlider(Context context) {
        this(context, null);
    }

    public ColorSlider(Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public ColorSlider(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        border.setStyle(Paint.Style.STROKE);
        border.setStrokeWidth(dp(1));
        border.setColor(0x33FFFFFF);
        thumb.setStyle(Paint.Style.STROKE);
        thumb.setStrokeWidth(dp(2.5f));
        thumb.setColor(Color.WHITE);
        setFocusable(true);
        // ⚠️ 必须显式可点击。
        // 自绘 View 默认 clickable=false，父容器（这里是 ScrollView）在
        // ACTION_DOWN 时就不会把事件派发给它，表现为「点了/拖了完全没反应」，
        // 而且不会有任何报错 —— 排查时很容易往手势拦截上找，其实压根没收到事件。
        setClickable(true);
    }

    public void setOnColorChangedListener(@Nullable OnColorChangedListener l) {
        this.listener = l;
    }

    /** 设置当前颜色（不会回调，避免外部设值时被当成用户操作） */
    public void setColor(int color) {
        alpha = (color >>> 24) & 0xFF;
        float[] hsl = toHsl(color);
        hue = hsl[0];
        saturation = hsl[1];
        lightness = hsl[2];
        invalidate();
    }

    /**
     * 当前颜色。
     *
     * <p>⚠️ 这里必须带上饱和度：以前写死 {@code s = 1f}，
     * 于是灰色（s=0）被拖一下就变成高饱和的彩色 —— 最典型的是
     * {@code surface_panel = #66000000} 这种「半透明黑」的面板色，
     * 一碰色条就变成一块鲜艳的实心色块，看起来像「透明度丢了」。
     *
     * <p>另外饱和度没有滑杆可调，所以保持读入时的值不变。
     */
    public int getColor() {
        return fromHsl(hue, saturation, lightness) | (alpha << 24);
    }

    /**
     * 只更新透明度，不回调。
     *
     * <p>透明度由外部那条 SeekBar 负责写盘，这里再 dispatch 一次会导致重复写入。
     */
    public void setAlphaSilently(int a) {
        alpha = Math.max(0, Math.min(255, a));
        invalidate();
    }

    /** 当前颜色的不透明度，供「透明度」滑杆回写 */
    public void setAlpha(int a) {
        alpha = Math.max(0, Math.min(255, a));
        invalidate();
        dispatchChanged();
    }

    public int getAlphaValue() {
        return alpha;
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        rect.set(0, 0, w, h);

        // 色相渐变。饱和度按当前值来画，这样灰阶色（s=0）的条子也是灰的，
        // 和最终取到的颜色一致，不会「条子上彩色、取出来却是灰的」。
        int[] hues = new int[STEPS];
        for (int i = 0; i < STEPS; i++) {
            hues[i] = fromHsl(i * 360f / STEPS, Math.max(0.15f, saturation), lightness)
                    | 0xFF000000;
        }
        paint.setShader(new android.graphics.LinearGradient(
                0, 0, w, 0, hues, null, android.graphics.Shader.TileMode.CLAMP));
        canvas.drawRoundRect(rect, dp(6), dp(6), paint);
        paint.setShader(null);

        canvas.drawRoundRect(rect, dp(6), dp(6), border);

        // 色相指示器
        float x = w * (hue / 360f);
        canvas.drawLine(x, 0, x, h, thumb);
    }

    /** 明度 0..1，供外部「明度」滑杆读写 */
    public float getLightness() {
        return lightness;
    }

    /**
     * 只更新明度，不回调。
     *
     * <p>明度由外部那条 SeekBar 负责写盘，这里再 dispatch 会造成重复写入，
     * 和 {@link #setAlphaSilently} 同理。
     */
    public void setLightnessSilently(float l) {
        lightness = Math.max(0f, Math.min(1f, l));
        invalidate();
    }


    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!isEnabled()) {
            return false;
        }
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                // 关键：这个控件常在 ScrollView / ViewPager2 里，
                // 父容器会抢滑动（ScrollView 抢竖直、ViewPager2 抢水平），
                // 按下就要声明「这一串事件归我」，否则拖动会被当成翻页或滚动。
                android.view.ViewParent parent = getParent();
                if (parent != null) {
                    parent.requestDisallowInterceptTouchEvent(true);
                }
                applyTouch(event);
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                android.view.ViewParent parent = getParent();
                if (parent != null) {
                    parent.requestDisallowInterceptTouchEvent(true);
                }
                applyTouch(event);
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                android.view.ViewParent parent = getParent();
                if (parent != null) {
                    parent.requestDisallowInterceptTouchEvent(false);
                }
                return true;
            }
            default:
                return super.onTouchEvent(event);
        }
    }

    /**
     * 处理一次触摸：整个控件现在就是一条色相条，只有横坐标有意义。
     *
     * <p>历史：以前这里上下叠了「色相 + 明度」两条，靠 y 坐标区分，
     * 结果拖动时一旦越过分界线就会在两者之间跳变（颜色突然变白/变黑）。
     * 明度现在挪到了独立的滑杆上，这条判定逻辑也就不需要了。
     */
    private void applyTouch(@NonNull MotionEvent event) {
        hue = clamp(360f * event.getX() / Math.max(1, getWidth()), 0f, 359.9f);
        invalidate();
        dispatchChanged();
    }

    private static float clamp(float v, float min, float max) {
        return Math.max(min, Math.min(max, v));
    }

    private void dispatchChanged() {
        if (listener != null) {
            listener.onColorChanged(getColor());
        }
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    // -------------------------------------------- HSL（与 ContrastColors 同口径）

    private static float[] toHsl(int color) {
        float r = ((color >> 16) & 0xFF) / 255f;
        float g = ((color >> 8) & 0xFF) / 255f;
        float b = (color & 0xFF) / 255f;
        float max = Math.max(r, Math.max(g, b));
        float min = Math.min(r, Math.min(g, b));
        float l = (max + min) / 2f;
        float h;
        if (max == min) {
            h = 0f;
        } else {
            float d = max - min;
            if (max == r) {
                h = (g - b) / d + (g < b ? 6f : 0f);
            } else if (max == g) {
                h = (b - r) / d + 2f;
            } else {
                h = (r - g) / d + 4f;
            }
            h *= 60f;
        }
        return new float[]{h, l == 0f || l == 1f ? 0f : (max - min) / (1f - Math.abs(2f * l - 1f)), l};
    }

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
        int r = Math.max(0, Math.min(255, Math.round((r1 + m) * 255f)));
        int g = Math.max(0, Math.min(255, Math.round((g1 + m) * 255f)));
        int b = Math.max(0, Math.min(255, Math.round((b1 + m) * 255f)));
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }
}
