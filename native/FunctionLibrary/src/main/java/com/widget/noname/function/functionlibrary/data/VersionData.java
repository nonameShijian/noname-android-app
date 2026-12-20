package com.widget.noname.function.functionlibrary.data;

public class VersionData {

    private String name = null;
    private String size = null;
    private String date = null;
    private String path = null;
    private boolean selected = false;
    /** 资源版本。只有无名杀本体的当前主体才有（从 window.noname_update.version 读） */
    private String version = null;

    public String getPath() {
        return path;
    }

    public void setPath(String path) {
        this.path = path;
    }

    public String getDate() {
        return date;
    }

    public void setDate(String date) {
        this.date = date;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getVersion() {
        return version;
    }

    public void setVersion(String version) {
        this.version = version;
    }

    public boolean isSelected() {
        return selected;
    }

    public void setSelected(boolean selected) {
        this.selected = selected;
    }

    public String getSize() {
        return size;
    }

    public void setSize(String size) {
        this.size = size;
    }
}
