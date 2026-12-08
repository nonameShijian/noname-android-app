package com.widget.noname.eventbus;

/**
 * 「某个扩展刚导入完成，请在游戏里把它设为启用」。
 *
 * <p>由 {@code LaunchActivity} 在导入「无名杀·扩展包」成功后发出，
 * 前提是该扩展被导入到了<strong>当前游戏主体</strong>里 ——
 * 导入到别的本体时不应该动当前游戏的数据。
 *
 * <p>由 {@code FunctionVersion} 接收：它持有与游戏页面通信的 {@code BridgeHelper}，
 * 通过 {@code enableExtension(名字, true)} 让游戏把扩展登记进
 * {@code lib.config.extensions} 并写 {@code extension_<名字>_enable = true}。
 */
public class EnableImportedExtensionEvent {

    private final String extensionName;

    public EnableImportedExtensionEvent(String extensionName) {
        this.extensionName = extensionName;
    }

    public String getExtensionName() {
        return extensionName;
    }
}
