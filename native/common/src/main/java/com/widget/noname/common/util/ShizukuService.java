package com.widget.noname.common.util;

import android.os.ParcelFileDescriptor;
import android.os.RemoteException;

import java.util.List;

/**
 * Shizuku 用户服务的能力抽象。
 *
 * <p>{@link ShizukuUtil} 需要调用 Shizuku 进程里那几个 exec* 方法，
 * 但真正的实现类是 {@code IUserService.Stub}（AIDL 在 FunctionLibrary 模块生成的），
 * :Common 不能反向依赖它。
 *
 * <p>因此这里只声明 {@link ShizukuUtil} 用得到的那几个方法，
 * 由调用方提供一个适配器把 {@code IUserService} 包成这个接口。
 * 这样 :Common 既不知道也不关心 AIDL 的存在。
 */
public interface ShizukuService {

    /**
     * 执行一条命令，返回标准输出的文本。
     */
    String execLine(String command) throws RemoteException;

    /**
     * 执行分拆后的命令数组，返回标准输出的文本。
     */
    String execArr(String[] command) throws RemoteException;

    /**
     * 列出 Shizuku 侧可见的 WebView DevTools socket 名称。
     */
    List<String> getRemoteDevtoolsList() throws RemoteException;

    /**
     * 把 Shizuku 侧的 socket 与本地 fd 桥接起来，用于 DevTools 调试。
     */
    void bindLocalSocketBridge(String socketName, ParcelFileDescriptor clientSocket) throws RemoteException;
}
