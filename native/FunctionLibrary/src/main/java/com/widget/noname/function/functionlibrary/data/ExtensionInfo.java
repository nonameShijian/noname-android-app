package com.widget.noname.function.functionlibrary.data;

public class ExtensionInfo {
    private String name;
    private String intro;
    private String author;
    private String diskURL;
    private String forumURL;
    private String version;
    private boolean enabled;
    /**
     * 开关状态是否已经从 WebView 同步过。
     * 为 false 时表示「还不知道真实状态」，界面上不应该把开关当成「已关闭」去回写数据库。
     */
    private boolean stateKnown;

    public ExtensionInfo() {
    }

    public ExtensionInfo(String name, String intro, String author, String diskURL, String forumURL, String version, boolean enabled) {
        this.name = name;
        this.intro = intro;
        this.author = author;
        this.diskURL = diskURL;
        this.forumURL = forumURL;
        this.version = version;
        this.enabled = enabled;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getIntro() {
        return intro == null ? "" : intro;
    }

    public void setIntro(String intro) {
        this.intro = intro;
    }

    public String getAuthor() {
        return author == null ? "" : author;
    }

    public void setAuthor(String author) {
        this.author = author;
    }

    public String getDiskURL() {
        return diskURL == null ? "" : diskURL;
    }

    public void setDiskURL(String diskURL) {
        this.diskURL = diskURL;
    }

    public String getForumURL() {
        return forumURL == null ? "" : forumURL;
    }

    public void setForumURL(String forumURL) {
        this.forumURL = forumURL;
    }

    public String getVersion() {
        return version == null ? "" : version;
    }

    public void setVersion(String version) {
        this.version = version;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public boolean isStateKnown() {
        return stateKnown;
    }

    public void setStateKnown(boolean stateKnown) {
        this.stateKnown = stateKnown;
    }
}
