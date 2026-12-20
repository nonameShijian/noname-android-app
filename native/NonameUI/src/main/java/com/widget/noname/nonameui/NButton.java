package com.widget.noname.nonameui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;
import android.widget.RelativeLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.core.widget.TextViewCompat;
import androidx.appcompat.widget.AppCompatImageView;

public class NButton extends RelativeLayout {
    /**
     * 点击音效回调。
     *
     * <p>为什么要注入而不是直接调用：{@code NonameUI} 是底层控件模块，
     * 依赖方向是 FunctionLibrary → NonameUI，直接引用音效实现会造成循环依赖。
     * 应用启动时由 {@code MyApplication} 通过
     * {@link #setAudioFeedbackListener} 把音效实现接进来。
     *
     * <p>为 null 时静默（单元测试或极早期启动）。
     */
    public interface OnAudioFeedbackListener {
        void onAudioFeedback(@NonNull android.view.View view);
    }

    @Nullable
    private static OnAudioFeedbackListener audioFeedbackListener;

    /** 应用启动时设置一次；传 null 可关闭 */
    public static void setAudioFeedbackListener(@Nullable OnAudioFeedbackListener listener) {
        audioFeedbackListener = listener;
    }

    private static void onAudioFeedback(@NonNull android.view.View view) {
        OnAudioFeedbackListener listener = audioFeedbackListener;
        if (listener != null) {
            try {
                listener.onAudioFeedback(view);
            } catch (Exception e) {
                // 音效失败绝不影响点击本身
                android.util.Log.w("NButton", "音效回调异常", e);
            }
        }
    }

    /** 中文样式的默认字号（sp），与 n_button_text_style 的 textSize 一致 */
    private static final float DEFAULT_TEXT_SP = 38f;
    /** 非中文（单行）样式的最大字号（sp） */
    private static final float SINGLE_MAX_SP = 26f;
    /** 非中文（单行）样式的最小字号（sp） */
    private static final float SINGLE_MIN_SP = 8f;

    private static final String BG_COLOR_BLUR = "blue";
    private static final String BG_COLOR_GREEN = "green";
    private static final String BG_COLOR_GREY = "grey";
    private static final String BG_COLOR_ORANGE = "orange";
    private static final String BG_COLOR_PURPLE = "purple";
    private static final String BG_COLOR_RED = "red";
    private static final String BG_COLOR_YELLOW = "yellow";

    private final PathInterpolator alphaInterpolator = new PathInterpolator(0.33f, 0f, 0.67f, 1f);

    private TextView firstText = null;
    private TextView secondText = null;

    private ValueAnimator downAnimator = null;
    private ValueAnimator upAnimator = null;
    private AppCompatImageView captionBg = null;
    private String buttonText = null;

    public NButton(Context context) {
        this(context, null);
    }

    public NButton(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public NButton(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    public void setButtonText(String text) {
        buttonText = text;

        if (TextUtils.isEmpty(text)) {
            return;
        }

        if (text.length() > 1 && !isSingleLineFriendly(text)) {
            applyTwoLineStyle(text);
        } else {
            applySingleLineStyle(text);
        }
    }

    /**
     * 用字符串资源设置按钮文字，自动跟随系统语言。
     */
    public void setButtonTextRes(@StringRes int resId) {
        setButtonText(getContext().getString(resId));
    }

    /**
     * 是否适合单行显示：不含汉字即视为适合。
     *
     * <p>中文按字拆成左上/右下两段是既有设计；英文若按字符中点拆，
     * 会得到 "St / art" 这类结果，因此英文走单行居中。
     */
    private static boolean isSingleLineFriendly(@NonNull String text) {
        int count = 0;
        for (int i = 0; i < text.length(); i++) {
            if (Character.UnicodeScript.of(text.charAt(i)) == Character.UnicodeScript.HAN) {
                count++;
            }
        }
        return count == 0;
    }

    /**
     * 非中文样式：单行、铺满内容区、居中显示，字号由 autoSizeText 自动缩放。
     *
     * <p>autoSizeText 由系统在布局阶段按真实渲染宽度计算，
     * 不依赖手动 measureText，因此不会出现字号与实际渲染不符的问题。
     */
    private void applySingleLineStyle(@NonNull String text) {
        if (secondText != null) {
            secondText.setText("");
            secondText.setVisibility(View.GONE);
        }

        RelativeLayout.LayoutParams lp = asRelativeParams(firstText);
        if (lp != null) {
            lp.width = ViewGroup.LayoutParams.MATCH_PARENT;
            lp.height = ViewGroup.LayoutParams.MATCH_PARENT;
            lp.addRule(RelativeLayout.ALIGN_PARENT_START);
            lp.addRule(RelativeLayout.ALIGN_PARENT_TOP);
            firstText.setLayoutParams(lp);
        }

        firstText.setGravity(Gravity.CENTER);
        firstText.setMaxLines(1);
        firstText.setEllipsize(null);
        firstText.setText(text);
        TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(
                firstText,
                (int) SINGLE_MIN_SP,
                (int) SINGLE_MAX_SP,
                1,
                TypedValue.COMPLEX_UNIT_SP);
    }

    /**
     * 中文样式：左上 / 右下两段，字号固定。
     */
    private void applyTwoLineStyle(@NonNull String text) {
        TextViewCompat.setAutoSizeTextTypeWithDefaults(
                firstText, TextViewCompat.AUTO_SIZE_TEXT_TYPE_NONE);
        firstText.setGravity(Gravity.NO_GRAVITY);
        firstText.setSingleLine(false);
        firstText.setMaxLines(2);
        firstText.setTextSize(TypedValue.COMPLEX_UNIT_SP, DEFAULT_TEXT_SP);

        RelativeLayout.LayoutParams lp = asRelativeParams(firstText);
        if (lp != null) {
            lp.width = ViewGroup.LayoutParams.WRAP_CONTENT;
            lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
            lp.addRule(RelativeLayout.ALIGN_PARENT_START);
            lp.addRule(RelativeLayout.ALIGN_PARENT_TOP);
            firstText.setLayoutParams(lp);
        }

        int mid = text.length() / 2;
        firstText.setText(text.substring(0, mid));

        if (secondText != null) {
            secondText.setVisibility(View.VISIBLE);
            secondText.setTextSize(TypedValue.COMPLEX_UNIT_SP, DEFAULT_TEXT_SP);
            secondText.setText(text.substring(mid));
        }
    }

    @Nullable
    private static RelativeLayout.LayoutParams asRelativeParams(@NonNull View v) {
        ViewGroup.LayoutParams lp = v.getLayoutParams();
        if (lp instanceof RelativeLayout.LayoutParams) {
            return (RelativeLayout.LayoutParams) lp;
        }
        return null;
    }

    public String getButtonText() {
        return buttonText;
    }

    /**
     * 设置文字大小（单位：sp）
     */
    public void setTextSize(float spSize) {
        if (firstText != null) {
            firstText.setTextSize(spSize);
        }
        if (secondText != null) {
            secondText.setTextSize(spSize);
        }
    }

    /**
     * 分别设置左上和右下的文字大小
     */
    public void setTextSize(float ltSize, float rbSize) {
        if (firstText != null) {
            firstText.setTextSize(ltSize);
        }
        if (secondText != null) {
            secondText.setTextSize(rbSize);
        }
    }

    private void init() {
        setClipChildren(false);
        setClipToPadding(false);
        View view = LayoutInflater.from(getContext()).inflate(R.layout.nbutton_layout, this);
        Typeface typeface = Typeface.createFromAsset(getContext().getAssets(), "font/xinwei.ttf");

        firstText = view.findViewById(R.id.text_lt);
        secondText = view.findViewById(R.id.text_rb);

        if (null != typeface) {
            firstText.setTypeface(typeface);
            secondText.setTypeface(typeface);
        }

        setButtonText(buttonText);
        captionBg = view.findViewById(R.id.caption_bg);
        setCaptionColor(BG_COLOR_ORANGE);
    }

    public void setCaptionColor(String captionColor) {
        if ((null == captionBg) || TextUtils.isEmpty(captionColor)) {
            return;
        }

        switch (captionColor) {
            case BG_COLOR_BLUR: {
                captionBg.setBackgroundResource(R.drawable.button_blue);
                break;
            }
            case BG_COLOR_GREEN: {
                captionBg.setBackgroundResource(R.drawable.button_green);
                break;
            }
            case BG_COLOR_GREY: {
                captionBg.setBackgroundResource(R.drawable.button_grey);
                break;
            }
            case BG_COLOR_ORANGE: {
                captionBg.setBackgroundResource(R.drawable.button_orange);
                break;
            }
            case BG_COLOR_PURPLE: {
                captionBg.setBackgroundResource(R.drawable.button_purple);
                break;
            }
            case BG_COLOR_RED: {
                captionBg.setBackgroundResource(R.drawable.button_red);
                break;
            }
            case BG_COLOR_YELLOW: {
                captionBg.setBackgroundResource(R.drawable.button_yellow);
                break;
            }
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (null != captionBg && isEnabled()) {
            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN: {
                    executeDownAnimation();
                    return true;
                }
                case MotionEvent.ACTION_CANCEL:
                    executeUpAnimation();
                    break;
                case MotionEvent.ACTION_UP: {
                    executeUpAnimation();
                    // 点击音效：和开启动画同一条路径，保证「有反馈」的两件事一起发生
                    onAudioFeedback(this);

                    performClick();
                    return true;
                }
            }

            return super.onTouchEvent(event);
        }

        return super.onTouchEvent(event);
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    private void executeDownAnimation() {
        if (null != upAnimator && upAnimator.isStarted()) {
            upAnimator.cancel();
        }

        if (null == downAnimator) {
            downAnimator = ValueAnimator.ofFloat(1f, 0.5f);
            downAnimator.addUpdateListener(animation -> captionBg.setAlpha((float) animation.getAnimatedValue()));
            downAnimator.setInterpolator(alphaInterpolator);
            downAnimator.setDuration(150);
        }

        downAnimator.start();
    }

    private void executeUpAnimation() {
        if (null != downAnimator && downAnimator.isStarted()) {
            downAnimator.cancel();
        }

        if (null == upAnimator) {
            upAnimator = ValueAnimator.ofFloat(0.5f, 1f);
            upAnimator.addUpdateListener(animation -> captionBg.setAlpha((float) animation.getAnimatedValue()));
            upAnimator.setInterpolator(alphaInterpolator);
            upAnimator.setDuration(150);
        }

        upAnimator.start();
    }
}
