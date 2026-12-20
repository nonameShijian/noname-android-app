package com.widget.noname.function.functionversion.adapter;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.alibaba.fastjson.JSON;
import com.kongzue.dialogx.dialogs.MessageDialog;
import com.kongzue.dialogx.dialogs.PopMenu;
import com.tencent.mmkv.MMKV;

import com.widget.noname.function.functionlibrary.data.VersionData;
import com.widget.noname.function.functionversion.R;
import com.widget.noname.function.functionlibrary.listener.VersionControlItemListener;
import com.widget.noname.common.util.FileConstant;
import com.widget.noname.theme.ThemeResolver;

import java.util.ArrayList;
import java.util.List;

public class VersionListRecyclerAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    private VersionControlItemListener listener = null;
    private final List<VersionData> list = new ArrayList<>();
    private String currentPath = "null";
    private Context context = null;

    public VersionListRecyclerAdapter(Context context) {
        this.context = context;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.version_list_layout, parent, false);
        return new VersionHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder viewHolder, int position) {
        VersionHolder holder = (VersionHolder) viewHolder;

        VersionData data = list.get(position);

        holder.nameTextView.setText(data.getName());
        holder.sizeTextView.setText(data.getSize());
        holder.pathTextView.setText(data.getPath());
        holder.dateTextView.setText(data.getDate());
        // 资源版本：只有无名杀本体的当前主体才有值，其它卡片隐藏这一行
        if (holder.versionView != null) {
            String v = data.getVersion();
            if (v != null && !v.isEmpty()) {
                holder.versionView.setVisibility(android.view.View.VISIBLE);
                holder.versionView.setText(holder.itemView.getContext().getString(
                        com.widget.noname.function.functionlibrary.R.string.common_resource_version) + v);
            } else {
                holder.versionView.setVisibility(android.view.View.GONE);
            }
        }

        // 左侧图标：优先从 HTML 项目里提取（manifest / link rel=icon / icon.png），
        // 提取不到再用当前主题配置的应用图标。
        android.graphics.Bitmap icon = com.widget.noname.function.functionversion.util
                .HtmlProjectIcon.load(new java.io.File(data.getPath()));
        if (icon != null) {
            holder.iconView.setImageBitmap(icon);
        } else {
            try {
                int themeIconRes = com.widget.noname.theme.IconChoices
                        .resolve(holder.itemView.getContext(),
                                com.widget.noname.Settings.getAppIcon());
                if (themeIconRes != 0) {
                    holder.iconView.setImageResource(themeIconRes);
                }
            } catch (Throwable ignored) {
                // 取不到主题图标时保持布局里的默认
            }
        }

        boolean selected = (null != currentPath) && currentPath.equals(data.getPath());
        holder.itemView.setSelected(selected);
        bindSelectedBorder(holder, selected);

        holder.itemView.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onItemClick(v, data);
            }
        });
    }

    @SuppressLint("NotifyDataSetChanged")
    public void onItemClick(View view, VersionData data) {
        PopMenu popMenu = PopMenu.show(view, new String[] {
                context.getString(com.widget.noname.function.functionlibrary.R.string.gamemain_action_set_as_gamemain),
                context.getString(com.widget.noname.function.functionlibrary.R.string.common_action_open),
                context.getString(com.widget.noname.function.functionlibrary.R.string.common_action_add_shortcut),
                context.getString(com.widget.noname.function.functionlibrary.R.string.common_action_delete)
        });

        if ((null == currentPath) || !currentPath.equals(data.getPath())) {
            popMenu
                    .setOnMenuItemClickListener((dialog, text, position) -> {
                        if (position == 0) {
                            setGamePath(data);
                        } else if (position == 1) {
                            openPath(data);
                        } else if (position == 2) {
                            createShortcut(data);
                        } else if (position == 3) {
                            delGamePath(data);
                        }
                        return false;
                    })
                    .setIconResIds(
                            com.widget.noname.function.functionlibrary.R.drawable.icon_setting,
                            com.widget.noname.function.functionlibrary.R.drawable.icon_open,
                            com.widget.noname.function.functionlibrary.R.drawable.icon_shortcut,
                            com.widget.noname.function.functionlibrary.R.drawable.icon_delete
                    );
        }
        else {
            popMenu.
                    setMenuList(new String[] {
                            context.getString(com.widget.noname.function.functionlibrary.R.string.common_action_open),
                            context.getString(com.widget.noname.function.functionlibrary.R.string.common_action_add_shortcut),
                            context.getString(com.widget.noname.function.functionlibrary.R.string.common_action_delete)
                    })
                    .setOnMenuItemClickListener((dialog, text, position) -> {
                        if (position == 0) {
                            openPath(data);
                        }
                        else if (position == 1) {
                            createShortcut(data);
                        }
                        else if (position == 2) {
                            delGamePath(data);
                        }
                        return false;
                    })
                    .setIconResIds(
                            com.widget.noname.function.functionlibrary.R.drawable.icon_open,
                            com.widget.noname.function.functionlibrary.R.drawable.icon_shortcut,
                            com.widget.noname.function.functionlibrary.R.drawable.icon_delete
                    );
        }

        popMenu.setOverlayBaseView(false)
                .setAlignGravity(Gravity.RIGHT | Gravity.BOTTOM)
                .setWidth(view.getWidth() / 3)
                .setOffScreen(false)
                .setAutoTintIconInLightOrDarkMode(true)
                .show();

    }

    private void setGamePath(VersionData data) {
        MessageDialog.build()
                .setTitle(com.widget.noname.function.functionlibrary.R.string.common_tip)
                .setMessage(context.getString(com.widget.noname.function.functionlibrary.R.string.gamemain_dialog_confirm_set_short, data.getName()))
                .setOkButton(android.R.string.ok, (baseDialog, view) -> {
                    unSelectAll();

                    if (null != listener) {
                        listener.onSetPathItemClick(data);
                    }
                    return false;
                })
                .setCancelButton(android.R.string.cancel)
                .show();
    }

    private void openPath(VersionData data) {
        if (null != listener) {
            listener.onItemOpen(data);
        }
    }

    private void createShortcut(VersionData data) {
        com.widget.noname.function.functionversion.util.VersionShortcut.requestPin(context, data);
    }

    private void delGamePath(VersionData data) {
        MessageDialog.build()
                .setTitle(com.widget.noname.function.functionlibrary.R.string.common_tip)
                .setMessage(context.getString(com.widget.noname.function.functionlibrary.R.string.gamemain_dialog_confirm_delete_data, data.getName()))
                .setOkButton(android.R.string.ok, (baseDialog, view) -> {
                    if (null != listener) {
                        listener.onItemDelete(data);
                    }
                    return false;
                })
                .setCancelButton(android.R.string.cancel)
                .show();
    }

    /**
     * 当前使用本体的高亮：主题主色描边。
     *
     * <p>不用背景色是因为卡片背景会随主题变化（自定义主题下选中色不可见）；
     * 描边叠加在卡片最上层，不依赖卡片底色，换任何主题都能看清。
     */
    private void bindSelectedBorder(@NonNull VersionHolder holder, boolean selected) {
        if (holder.borderView == null) {
            return;
        }
        if (!selected) {
            holder.borderView.setVisibility(View.GONE);
            return;
        }
        Context ctx = holder.itemView.getContext();
        float density = ctx.getResources().getDisplayMetrics().density;
        GradientDrawable border = new GradientDrawable();
        border.setShape(GradientDrawable.RECTANGLE);
        border.setColor(Color.TRANSPARENT);
        // 与 CardView 的 app:cardCornerRadius=4dp 保持一致
        border.setCornerRadius(4f * density);
        border.setStroke(Math.max(1, Math.round(2f * density)),
                ThemeResolver.Style.primary(ctx));
        holder.borderView.setBackground(border);
        holder.borderView.setVisibility(View.VISIBLE);
    }

    private void unSelectAll() {
        for (VersionData data : list) {
            data.setSelected(false);
        }
    }

    @SuppressLint("NotifyDataSetChanged")
    public void replaceList(List<VersionData> l) {
        list.clear();
        list.addAll(l);
        currentPath = MMKV.defaultMMKV().getString(FileConstant.GAME_PATH_KEY, "null");
        saveList();

        notifyDataSetChanged();
    }

    /** 把当前列表写回 MMKV 缓存（版本行 / 当前主体变化后调用） */
    public void saveList() {
        String json = JSON.toJSONString(list);
        MMKV.defaultMMKV().encode(FileConstant.VERSION_LIST_KEY, json);
    }

    /** 当前列表（供界面刷新版本行等字段用） */
    @NonNull
    public List<VersionData> getItems() {
        return list;
    }

    @Override
    public int getItemCount() {
        return list.size();
    }

    public void setItemClickListener(VersionControlItemListener listener) {
        this.listener = listener;
    }

    @SuppressLint("NotifyDataSetChanged")
    public void clearAll() {
        list.clear();
        notifyDataSetChanged();
    }

    public void setCurrentPath(String path) {
        currentPath = path;
    }

    public static class VersionHolder extends RecyclerView.ViewHolder {

        private TextView nameTextView = null;
        private android.widget.ImageView iconView = null;
        private TextView versionView = null;
        private TextView sizeTextView = null;
        private TextView pathTextView = null;
        private TextView dateTextView = null;
        private View borderView = null;


        public VersionHolder(@NonNull View itemView) {
            super(itemView);

            iconView = itemView.findViewById(R.id.version_list_icon);
            nameTextView = itemView.findViewById(R.id.version_list_name);
            versionView = itemView.findViewById(R.id.version_list_version);
            sizeTextView = itemView.findViewById(R.id.version_list_size);
            pathTextView = itemView.findViewById(R.id.version_list_path);
            dateTextView = itemView.findViewById(R.id.version_list_date);
            borderView = itemView.findViewById(R.id.version_list_border);
        }
    }
}
