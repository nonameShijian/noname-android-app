package com.widget.noname.function.functionserver.view;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;

import androidx.annotation.Nullable;
import androidx.appcompat.widget.AppCompatTextView;

import com.widget.noname.function.functionlibrary.R;
import com.widget.noname.function.functionserver.NonameWebSocketServer;

public class RedDotTextView extends AppCompatTextView {
    private static final int[] SERVER_STATE_SET_RUNNING = {R.attr.state_server_running};
    private static final int[] SERVER_STATE_SET_STOP = {R.attr.state_server_stop};
    private static final int[] SERVER_STATE_SET_ERROR = {R.attr.state_server_error};
    private static final int[] SERVER_STATE_SET_CLOSE = {R.attr.state_server_close};

    private int status = NonameWebSocketServer.SERVER_TYPE_STOP;

    /**
     * 状态色是否跟随主题。
     *
     * <p>原来这四种状态色写死在 {@code red_dot_hint_selector.xml} 里
     * （绿 #4CAF50 / 灰 #817D7D / 深红 #BA3535 / 亮红 #F40000），
     * 主题换不了。置 true 后由 {@link #applyThemeColors()} 覆盖成主题色。
     *
     * <p>默认 false：主界面那个红点（activity_launch.xml）保持原样，
     * 只有联机页主动开启。
     */
    private boolean themeColors = false;

    public RedDotTextView(Context context) {
        super(context);
    }

    public RedDotTextView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
    }

    public RedDotTextView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    /**
     * 让状态颜色跟随主题。
     *
     * <p>映射关系：
     * <ul>
     *   <li>运行中 → 成功色（主题 {@code success}）</li>
     *   <li>停止 / 出错 → 失败色（主题 {@code error}）</li>
     *   <li>已关闭 → 面板上的次要文字色（中性）</li>
     * </ul>
     * 只改颜色，形状与大小（8dp 圆点）保持原样。
     */
    public void setThemeColors(boolean enabled) {
        this.themeColors = enabled;
        if (enabled) {
            applyThemeColors();
        }
        refreshDrawableState();
    }

    /** 按当前状态重新生成圆点与文字颜色 */
    private void applyThemeColors() {
        int dotColor;
        switch (status) {
            case NonameWebSocketServer.SERVER_TYPE_START:
            case NonameWebSocketServer.SERVER_TYPE_RUNNING:
                dotColor = com.widget.noname.theme.ThemeResolver.Style.success(getContext());
                break;
            case NonameWebSocketServer.SERVER_TYPE_ERROR:
            case NonameWebSocketServer.SERVER_TYPE_STOP:
                dotColor = com.widget.noname.theme.ThemeResolver.Style.error(getContext());
                break;
            default:
                // 已关闭：中性色，不抢眼
                dotColor = com.widget.noname.theme.ThemeResolver.Style
                        .textOnPanelDim(getContext());
                break;
        }

        android.graphics.drawable.GradientDrawable dot =
                new android.graphics.drawable.GradientDrawable();
        dot.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        dot.setColor(dotColor);
        int size = (int) com.widget.noname.theme.ThemedStyler.dp(getContext(), 8);
        dot.setSize(size, size);
        // 只替换起始位置的图标，保留原有的 drawablePadding 与文字
        setCompoundDrawablesRelative(dot, getCompoundDrawablesRelative()[1],
                getCompoundDrawablesRelative()[2], getCompoundDrawablesRelative()[3]);

        // 文字色与圆点同色；但要按面板背景校正可读性 ——
        // 浅色主题下直接把主题色铺上去会糊在面板上。
        setTextColor(com.widget.noname.theme.ContrastColors.ensureContrast(
                dotColor,
                com.widget.noname.theme.ThemeResolver.Style.surfacePanel(getContext())));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        Drawable[] drawables = getCompoundDrawables();
        if (drawables != null) {
            Drawable drawableLeft = drawables[0];
            if (drawableLeft != null) {
                float textWidth = getPaint().measureText(getText().toString());
                int drawablePadding = getCompoundDrawablePadding();
                int drawableWidth = 0;
                drawableWidth = drawableLeft.getIntrinsicWidth();
                float bodyWidth = textWidth + drawableWidth + drawablePadding;
                canvas.translate((getWidth() - bodyWidth) / 2, 0);
            }
        }
        super.onDraw(canvas);
    }

    @Override
    protected int[] onCreateDrawableState(int extraSpace) {
        int[] drawableState = super.onCreateDrawableState(extraSpace + 1);

        switch (status) {
            case NonameWebSocketServer.SERVER_TYPE_START:
            case NonameWebSocketServer.SERVER_TYPE_RUNNING: {
                mergeDrawableStates(drawableState, SERVER_STATE_SET_RUNNING);
                break;
            }
            case NonameWebSocketServer.SERVER_TYPE_CLOSE: {
                mergeDrawableStates(drawableState, SERVER_STATE_SET_CLOSE);
                break;
            }
            case NonameWebSocketServer.SERVER_TYPE_ERROR: {
                mergeDrawableStates(drawableState, SERVER_STATE_SET_ERROR);
                break;
            }
            case NonameWebSocketServer.SERVER_TYPE_STOP: {
                mergeDrawableStates(drawableState, SERVER_STATE_SET_STOP);
                break;
            }
        }

        return drawableState;
    }

    public void setStatus(int status) {
        this.status = status;
        if (themeColors) {
            // 状态变了，圆点颜色也要跟着变（否则一直是旧状态的颜色）
            applyThemeColors();
        }
        refreshDrawableState();
    }
}
