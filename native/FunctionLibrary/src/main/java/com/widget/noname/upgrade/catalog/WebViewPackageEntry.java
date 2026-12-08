package com.widget.noname.upgrade.catalog;

import androidx.annotation.NonNull;

import java.util.ArrayList;
import java.util.List;

/**
 * 更新目录中的一条 WebView 包记录，对应 webview_packages.json 里的一个 package 项。
 *
 * <p>来源：<a href="https://github.com/JonaNorman/WebViewPackage">WebViewPackage</a>。
 * 同一版本号可能有多条记录（不同 arch、不同 min_api），需要按设备实际条件筛选。
 */
public final class WebViewPackageEntry {

    /** 归属的 vendor，如 google / huawei */
    @NonNull
    public final String vendor;

    /** vendor 下包含的包名，判断设备用的是哪一家时用 */
    @NonNull
    public final List<String> packageNames;

    @NonNull
    public final String version;

    /** 该包要求的最低系统 API */
    public final int minApi;

    /** arch 取值：arm32 / arm64 / arm32+64 / x86 */
    @NonNull
    public final String arch;

    @NonNull
    public final String url;

    public WebViewPackageEntry(@NonNull String vendor,
                               @NonNull List<String> packageNames,
                               @NonNull String version,
                               int minApi,
                               @NonNull String arch,
                               @NonNull String url) {
        this.vendor = vendor;
        this.packageNames = packageNames;
        this.version = version;
        this.minApi = minApi;
        this.arch = arch;
        this.url = url;
    }

    /** 是否与给定包名匹配（vendor 声明的任一包名相等即可） */
    public boolean matchesPackage(@NonNull String packageName) {
        return packageNames.contains(packageName);
    }

    /**
     * 判断该包的 arch 能否装在当前设备上。
     *
     * @param supportedAbis 来自 {@code Build.SUPPORTED_ABIS}
     */
    public boolean supportsArch(@NonNull String[] supportedAbis) {
        return getArchRank(supportedAbis) > 0;
    }

    /**
     * arch 与设备的匹配优先级，越大越合适；0 表示不兼容。
     *
     * <p>为什么需要优先级：Android 15 以上的 x86_64 模拟器（以及部分设备）
     * 会同时报告 {@code arm64-v8a}，因为系统内置了 NDK Translation 转译层
     * （{@code ro.dalvik.vm.native.bridge=libndk_translation.so}），
     * 能直接运行 arm 的库，安装不会失败。
     *
     * <p>但转译层需要指令翻译，性能不如原生。因此在首选 ABI 为 x86 的设备上，
     * 应优先选 x86 包；首选 ABI 为 arm64 的设备则优先选 arm 包。
     */
    public int getArchRank(@NonNull String[] supportedAbis) {
        boolean primaryArm64 = false;
        boolean primaryX86 = false;
        if (supportedAbis.length > 0) {
            String primary = supportedAbis[0];
            primaryArm64 = primary.startsWith("arm64");
            primaryX86 = primary.startsWith("x86");
        }

        boolean hasArm64 = false;
        boolean hasArm32 = false;
        boolean hasX86 = false;
        for (String abi : supportedAbis) {
            if (abi.startsWith("arm64")) {
                hasArm64 = true;
            }
            else if (abi.startsWith("armeabi")) {
                hasArm32 = true;
            }
            else if (abi.startsWith("x86")) {
                hasX86 = true;
            }
        }

        switch (arch) {
            case "arm32+64":
                if (primaryArm64) {
                    return 100;      // 首选 ABI 是 arm64，合并包最合适
                }
                return hasArm64 || hasArm32 ? 60 : 0;
            case "arm64":
                if (primaryArm64) {
                    return 90;
                }
                return hasArm64 ? 50 : 0;
            case "arm32":
                return hasArm32 ? 40 : 0;
            case "x86":
                if (primaryX86) {
                    return 90;       // 首选 ABI 是 x86，优先 x86 包
                }
                return hasX86 ? 30 : 0;
            default:
                return 0;
        }
    }

    /** arch 的展示名称 */
    @NonNull
    public String getArchDisplay() {
        switch (arch) {
            case "arm32+64":
                return "ARM (32/64)";
            case "arm64":
                return "ARM64";
            case "arm32":
                return "ARMv7";
            case "x86":
                return "x86";
            default:
                return arch;
        }
    }

    @NonNull
    @Override
    public String toString() {
        return vendor + " " + version + " (" + arch + ", min" + minApi + ")";
    }

    /** 便于构造的辅助方法 */
    @NonNull
    public static List<String> singlePackageName(@NonNull String name) {
        List<String> l = new ArrayList<>(1);
        l.add(name);
        return l;
    }
}
