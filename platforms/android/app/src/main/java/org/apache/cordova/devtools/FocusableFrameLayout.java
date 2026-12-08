package org.apache.cordova.devtools;

import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * 悬浮窗根容器，用于接管触摸事件以切换输入焦点。
 *
 * <p>为什么需要它：{@code View.setOnTouchListener} 只在「事件没被子控件消费」时
 * 才会被调用。调试器窗口里主要是一整块 WebView，它会消费掉所有触摸事件，
 * 所以挂在父容器上的 OnTouchListener 永远不会触发。
 *
 * <p>重写 {@link #dispatchTouchEvent(MotionEvent)} 则可以在事件分发给子控件
 * <b>之前</b>先拿到它，从而稳定实现「点哪个窗口，哪个窗口获得焦点」。
 */
public class FocusableFrameLayout extends FrameLayout {

    /** 触摸回调 */
    public interface OnTouchDispatchListener {
        /**
         * @param event 即将分发给子控件的事件
         * @return true 表示消费掉、不再向下分发
         */
        boolean onDispatchTouch(@NonNull MotionEvent event);
    }

    @Nullable
    private OnTouchDispatchListener dispatchListener;

    public FocusableFrameLayout(@NonNull Context context) {
        super(context);
    }

    public FocusableFrameLayout(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
    }

    public FocusableFrameLayout(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    public void setOnTouchDispatchListener(@Nullable OnTouchDispatchListener listener) {
        this.dispatchListener = listener;
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        OnTouchDispatchListener listener = dispatchListener;
        if (listener != null) {
            // 先处理焦点切换，再让子控件照常接收事件。
            // 返回值忽略：焦点切换不应打断正常的触摸分发。
            listener.onDispatchTouch(event);
        }
        return super.dispatchTouchEvent(event);
    }
}
