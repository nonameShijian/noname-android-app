package com.widget.noname.function.functionlibrary.bridge;

public interface OnJsBridgeCallback {

    void onExtensionGet(String[] extensions);

    void onExtensionStateGet(String ext, boolean state);

    /**
     * 请求向 WebView 查询某个扩展的真实开关状态。
     *
     * <p>用于「列表重建后状态未知」的场景：扩展页每次重建列表都会把
     * 还没同步过状态的项显示成关闭，导入扩展后回到该页面就是这种情况。
     * 实现方应当转发到 {@code bridgeHelper.getExtensionState(ext)}，
     * 结果最终通过 {@link #onExtensionStateGet} 回来。
     */
    void onExtensionStateQuery(String ext);

    void onExtensionEnable(String ext);

    void onExtensionDisable(String ext);

    void onExtensionRemove(String ext);

    void onServeIpSet();

    void onPageStarted();

    void onRecentIpUpdate(String ips);

    void onCloseDB();
}
