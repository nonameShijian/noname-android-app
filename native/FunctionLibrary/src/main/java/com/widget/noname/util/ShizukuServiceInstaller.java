package com.widget.noname.util;

import android.os.ParcelFileDescriptor;
import android.os.RemoteException;

import com.widget.noname.IUserService;
import com.widget.noname.UserService;
import com.widget.noname.common.util.ShizukuService;
import com.widget.noname.common.util.ShizukuUtil;

import java.util.List;

/**
 * 把本模块的 Shizuku 用户服务接入 {@link ShizukuUtil}。
 *
 * <p>{@code ShizukuUtil} 与 {@code ShizukuService} 在 :Common，看不到本模块的
 * {@code UserService} 和 AIDL 生成的 {@code IUserService}，因此需要由这边
 * 把实现类与 Binder 适配器注入进去。
 *
 * <p>放在这里而不是 {@code LaunchActivity.onCreate} 里，是因为那块匿名类
 * 有 20 多行，属于基础设施的装配代码，与 Activity 的生命周期无关。
 *
 * <p>必须在 {@link ShizukuUtil#initShizuku} 之前调用一次。
 */
public final class ShizukuServiceInstaller {

    private ShizukuServiceInstaller() {
    }

    /** 注入 UserService 实现类与 Binder 适配器。重复调用无副作用。 */
    public static void install() {
        ShizukuUtil.setUserServiceClass(UserService.class);

        ShizukuUtil.setShizukuServiceFactory(binder -> {
            IUserService service = IUserService.Stub.asInterface(binder);

            // AIDL 接口与 :Common 的 ShizukuService 方法签名一致，包一层做适配。
            // 不能直接用方法引用：两者是不同类型，方法引用要求返回类型可赋值。
            return new ShizukuService() {
                @Override
                public String execLine(String command) throws RemoteException {
                    return service.execLine(command);
                }

                @Override
                public String execArr(String[] command) throws RemoteException {
                    return service.execArr(command);
                }

                @Override
                public List<String> getRemoteDevtoolsList() throws RemoteException {
                    return service.getRemoteDevtoolsList();
                }

                @Override
                public void bindLocalSocketBridge(String socketName, ParcelFileDescriptor clientSocket) throws RemoteException {
                    service.bindLocalSocketBridge(socketName, clientSocket);
                }
            };
        });
    }
}
