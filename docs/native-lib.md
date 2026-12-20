# native-lib

`native/native-lib/` 是一个本地 Gradle 模块，负责：

- 提供 `libnativelib.so`，通过 JNI 暴露 `NativeLib` 类给 Java 层；
- 在 `initializeWebViewFileSystemLoader()` 中完成应用完整性校验，
  校验通过后把游戏主体的相对路径写入 `WebViewFileSystemLoader`；
- 静态链接 OpenSSL，处理游戏包相关的加解密。

**当前的私有仓库正常包含该模块源码。** 本文档说明它的构建依赖关系，
以及若将来以公开仓库形式发布时需要知道的事情。

---

## 构建依赖关系

`FunctionLibrary` **不**通过 `project(":native-lib")` 依赖它，而是引用预编译 aar：

```groovy
// native/FunctionLibrary/build.gradle
debugApi   files('./src/main/libs/native-lib-debug.aar')
releaseApi files('./src/main/libs/native-lib-release.aar')
```

这样拆分是必要的：`native-lib` 的 release 变体会编入正式包专用的强化校验，
debug aar 里没有。若统一用 `fileTree` 无差别引入，release 构建会拿到 debug aar，
校验等于没启用，而且不会有任何报错。

| 文件 | 是否入库 | 说明 |
|---|---|---|
| `native/FunctionLibrary/src/main/libs/native-lib-release.aar` | 是 | release 构建依赖 |
| `native/FunctionLibrary/src/main/libs/native-lib-debug.aar` | 否 | 由 `:native-lib:assembleDebug` 生成 |
| `native/native-lib/**` | 是 | 源码、openssl 预编译库 |

`native/native-lib/build/` 和 `.cxx/` 属构建产物，不入库。

---

## 若将来公开

目前不需要做任何事。如果以后要把仓库公开，需要注意：

1. `native/native-lib/` 含校验实现细节，是否公开需要单独决定；
2. 即使该目录不公开，release 构建仍然可用 —— `settings-extras.gradle` 里的
   `registerModule` 会先判断目录是否存在，不存在时只打印一行
   `跳过不存在的模块`，不会让 Gradle 配置阶段失败；
3. debug 构建会失效（`debugApi` 指向不存在的 aar）。届时需要调整
   `FunctionLibrary/build.gradle`，让 debug 也回退到 release aar，
   或者接受公开仓库只能构建 release。

---

## NativeLib 对外接口

Java 侧声明在 `com.widget.noname.nativelib.NativeLib`：

| 方法 | 作用 |
|---|---|
| `native String stringFromJNI(Context)` | 初始化，内部完成校验 |
| `native void initializeWebViewFileSystemLoader(Context, String)` | 校验并设置游戏路径 |
| `native boolean copyApkToPath(Context, String)` | 复制 APK |

其中 `initializeWebViewFileSystemLoader()` 会通过反射调用
`WebViewFileSystemLoader` 的 `setPrefix(String)`、`setLoadAssets(boolean)`。
**这两个方法的名称和签名不能改**，否则运行期抛 `NoSuchMethodError`
（该插件源码已入库，改动前请留意）。
