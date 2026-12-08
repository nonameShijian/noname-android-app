package com.widget.noname.function.functionlibrary.data;

import androidx.annotation.NonNull;

/**
 * 一次页面导航请求：切到某个功能页的某个子页。
 *
 * <p>原先 {@code ImportEventViewModel.navigateTo(functionName, tabName)} 把两者
 * 拼成 {@code "function-tab"} 字符串丢进 LiveData，接收方再 {@code split("-")}
 * 解析。这种字符串协议的问题：
 * <ul>
 *   <li>functionName 或 tabName 里一旦含 '-' 就会解析错位</li>
 *   <li>发送方传什么都能编译通过，错误只能到运行期才发现</li>
 *   <li>每个接收方都要重复写 split + length 判断</li>
 * </ul>
 * 换成对象后，接收方直接读字段，不再需要解析。
 */
public class NavigationEvent {
    private final String functionName;
    private final String tabName;

    public NavigationEvent(@NonNull String functionName, @NonNull String tabName) {
        this.functionName = functionName;
        this.tabName = tabName;
    }

    @NonNull
    public String getFunctionName() {
        return functionName;
    }

    @NonNull
    public String getTabName() {
        return tabName;
    }

    /** 该导航是否指向指定功能页。接收方可先用它过滤，避免关心无关导航。 */
    public boolean isFor(@NonNull String expectedFunctionName) {
        return expectedFunctionName.equals(functionName);
    }
}
