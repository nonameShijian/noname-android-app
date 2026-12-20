package com.widget.noname.function.functionlibrary.adapter;

import static android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE;

import android.graphics.Color;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.method.LinkMovementMethod;
import android.text.style.ForegroundColorSpan;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.widget.noname.function.functionlibrary.data.MessageData;
import com.widget.noname.function.functionlibrary.R;
import com.widget.noname.function.functionlibrary.listener.MessageAdapterListener;
import com.widget.noname.theme.ContrastColors;
import com.widget.noname.theme.ThemeResolver;

import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MessageRecyclerAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    private final List<MessageData> list = new ArrayList<>();
    private final DateFormat dateFormat = SimpleDateFormat.getDateTimeInstance();
    private MessageAdapterListener listener = null;

    /**
     * 消息列表实际所在的背景色。列表直接画在主题背景图 / 半透明面板上，
     * 没有自己的底色，所以文字与高亮色必须按它推导（见 {@link ContrastColors}）。
     * 默认 #66000000 = 应用内置的深色面板，和引入主题前的观感一致。
     */
    private int baseBackground = Color.argb(0x66, 0, 0, 0);

    /**
     * 设置列表所处背景，用于推导文字色与高亮色。
     * 换了主题要重新调用，并支持 {@link #bindColors(boolean)} 触发重绘。
     */
    public void setBaseBackground(@ColorInt int background) {
        this.baseBackground = background;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup viewGroup, int viewType) {
        View view = LayoutInflater.from(viewGroup.getContext())
                .inflate(R.layout.message_text_view_layout, viewGroup, false);
        return new MessageHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder viewHolder, int position) {
        MessageHolder holder = (MessageHolder) viewHolder;
        MessageData data = list.get(position);
        String msg = data.getMessage();

        bindColors(holder);

        if (data.getType() == MessageData.TYPE_NORMAL) {
            holder.getTextView().setText(data.getMessage());
            holder.getTextView().setOnClickListener(null);
        } else {
            // 颜色：按背景对比度推导，避免浅色主题下「绿字/红字」糊在背景上
            int color = switch (data.getType()) {
                case MessageData.TYPE_IP -> ContrastColors.ensureContrast(
                        semanticColor(holder.getTextView().getContext(),
                                com.widget.noname.function.functionlibrary.R.color.theme_success,
                                "success"),
                        baseBackground);
                case MessageData.TYPE_PORT -> ContrastColors.ensureContrast(
                        semanticColor(holder.getTextView().getContext(),
                                com.widget.noname.function.functionlibrary.R.color.theme_error,
                                "error"),
                        baseBackground);
                default -> 0;
            };

            SpannableString spannable;
            final String clickContent; // 用于点击事件的内容

            // 检查是否包含 ${} 标记
            if (msg.contains("${")) {
                // 提取${}内的内容
                Pattern pattern = Pattern.compile("\\$\\{([^}]+)\\}");
                Matcher matcher = pattern.matcher(msg);

                if (matcher.find()) {
                    String content = matcher.group(1);
                    clickContent = content; // 点击时使用IP内容

                    // 生成纯文本（移除${}标记）
                    String pureText = msg.replaceAll("\\$\\{([^}]+)\\}", content);
                    spannable = new SpannableString(pureText);

                    // 计算部分在纯文本中的位置
                    String beforeMatch = msg.substring(0, matcher.start());
                    String beforeMatchWithoutMarkers = beforeMatch.replaceAll("\\$\\{([^}]+)\\}", "$1");
                    int start = beforeMatchWithoutMarkers.length();
                    int end = start + content.length();

                    // 部分设置颜色
                    spannable.setSpan(new ForegroundColorSpan(color),
                            start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                } else {
                    // 理论上不会执行到这里
                    spannable = new SpannableString(msg);
                    clickContent = msg;
                }
            } else {
                // 没有标记，整个消息都变色
                spannable = new SpannableString(msg);
                spannable.setSpan(new ForegroundColorSpan(color), 0, msg.length(),
                        Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                clickContent = msg; // 点击时使用整个消息
            }

            holder.getTextView().setText(spannable);

            // 设置点击事件
            holder.getTextView().setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (null != listener) {
                        if (data.getType() == MessageData.TYPE_IP) {
                            listener.onIpaddrMsgClick(v, clickContent);
                        }
                        else if (data.getType() == MessageData.TYPE_PORT) {
                            try {
                                listener.onPortMsgClick(v, Integer.parseInt(clickContent));
                            } catch (NumberFormatException e) {
                                listener.onPortMsgClick(v, 8080);
                            }
                        }
                    }
                }
            });

            holder.getTextView().setMovementMethod(LinkMovementMethod.getInstance());
        }

        holder.getDataTextView().setText(data.getDate());
    }

    /**
     * 按背景推导本行的文字色。
     *
     * <p>背景不是纯色（图片或半透明面板）时仍保留阴影兜底，因为背景图里
     * 同一行文字可能跨越亮暗不同的区域；背景是算得出对比度的纯色时不加阴影，
     * 避免文字发糊。
     */
    private void bindColors(@NonNull MessageHolder holder) {
        android.content.Context context = holder.getTextView().getContext();
        int textColor = ContrastColors.readableText(context, baseBackground);
        boolean shadow = ContrastColors.needsShadow(baseBackground, true);
        for (TextView tv : new TextView[]{holder.getTextView(), holder.getDataTextView()}) {
            tv.setTextColor(textColor);
            if (shadow) {
                tv.setShadowLayer(8f, 0f, 0f, 0x80000000);
            } else {
                tv.setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT);
            }
        }
    }

    /** 读主题的语义色（success / error 等）；主题没声明时用内置默认 */
    private static int semanticColor(android.content.Context context, int fallbackRes, String key) {
        return ThemeResolver.color(context, fallbackRes, key);
    }

    @Override
    public int getItemCount() {
        return list.size();
    }

    public void addMessage(String msg) {
        MessageData data = new MessageData(msg);
        addMessage(data);
    }

    public void addMessage(MessageData data) {
        data.setDate(dateFormat.format(new Date()));
        list.add(data);
        notifyItemInserted(list.size() - 1);
    }

    /** 原地更新某一行的文字（动态进度行用），内容不变时不通知刷新 */
    public void updateMessage(int position, @NonNull String msg) {
        if (position < 0 || position >= list.size()) {
            return;
        }
        MessageData data = list.get(position);
        if (msg.equals(data.getMessage())) {
            return;
        }
        data.setMessage(msg);
        data.setDate(dateFormat.format(new Date()));
        notifyItemChanged(position);
    }

    public static class MessageHolder extends RecyclerView.ViewHolder {

        private TextView textView = null;
        private TextView dataTextView = null;


        public MessageHolder(@NonNull View itemView) {
            super(itemView);

            textView = itemView.findViewById(R.id.message_text_view);
            dataTextView = itemView.findViewById(R.id.message_date_text_view);
        }

        public TextView getTextView() {
            return textView;
        }

        public TextView getDataTextView() {
            return dataTextView;
        }
    }

    public void setListener(MessageAdapterListener listener) {
        this.listener = listener;
    }
}
