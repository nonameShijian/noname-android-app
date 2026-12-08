package com.widget.noname.eventbus;

import androidx.annotation.NonNull;

/**
 * 请求设置联机服务器地址。
 *
 * <p>替代原先的 {@code MsgToActivity + MessageType.SET_SERVER_IP}：
 * 那种写法把所有通知塞进一个 {@code int type + Object obj} 的信封里，
 * 所有订阅者都被唤醒、再各自 switch 判断，类型安全也没有保证。
 *
 * <p>这里按「一个事件一件事」拆开，订阅方只需声明参数类型即可收到。
 */
public class ServerIpSetEvent {
    private final String ip;
    private final boolean startGameAfterwards;

    /**
     * @param ip                  服务器地址
     * @param startGameAfterwards 设置完地址后是否立刻开始游戏
     *                            （对应原 SET_SERVER_IP=false、SET_SERVER_IP_AND_START=true）
     */
    public ServerIpSetEvent(@NonNull String ip, boolean startGameAfterwards) {
        this.ip = ip;
        this.startGameAfterwards = startGameAfterwards;
    }

    @NonNull
    public String getIp() {
        return ip;
    }

    /** 设置地址后是否立即开始游戏。 */
    public boolean isStartGameAfterwards() {
        return startGameAfterwards;
    }
}
