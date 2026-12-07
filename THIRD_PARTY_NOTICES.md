# 第三方组件与许可

本项目在开发与打包过程中使用了以下第三方组件。各组件版权归其原作者所有，
按各自许可证分发。

## Android 运行时依赖

这些库随 APK 一起分发。

| 组件 | 版本 | 许可证 |
|---|---|---|
| [AndroidX AppCompat](https://developer.android.com/jetpack/androidx) | 1.7.0 | Apache-2.0 |
| [AndroidX Core SplashScreen](https://developer.android.com/jetpack/androidx) | — | Apache-2.0 |
| [AndroidX WebKit](https://developer.android.com/jetpack/androidx) | 1.12.1 | Apache-2.0 |
| [AndroidX RecyclerView](https://developer.android.com/jetpack/androidx) | 1.4.0 | Apache-2.0 |
| [AndroidX ViewPager2](https://developer.android.com/jetpack/androidx) | 1.0.0 | Apache-2.0 |
| [AndroidX DocumentFile](https://developer.android.com/jetpack/androidx) | 1.1.0 | Apache-2.0 |
| [Material Components](https://github.com/material-components/material-components-android) | 1.13.0 | Apache-2.0 |
| [Kotlin Standard Library](https://kotlinlang.org/) | — | Apache-2.0 |
| [Cordova Android](https://github.com/apache/cordova-android) | 14.0.1 | Apache-2.0 |
| [CordovaLib](https://github.com/apache/cordova-android) | — | Apache-2.0 |
| [webview-filesystem-loader](https://github.com/nonameShijian/cordova-plugin-webview-filesystem-loader) | 1.0.0 | Apache-2.0 |
| [OkHttp](https://github.com/square/okhttp) | 5.3.2 | Apache-2.0 |
| [Glide](https://github.com/bumptech/glide) | 4.12.0 | MIT / Apache-2.0 |
| [Fastjson](https://github.com/alibaba/fastjson) | 1.2.83 | Apache-2.0 |
| [EventBus](https://github.com/greenrobot/EventBus) | 3.3.1 | Apache-2.0 |
| [MMKV](https://github.com/Tencent/MMKV) | 2.2.4 | BSD-3-Clause |
| [RxJava](https://github.com/ReactiveX/RxJava) | 3.1.12 | Apache-2.0 |
| [RxAndroid](https://github.com/ReactiveX/RxAndroid) | 3.0.2 | Apache-2.0 |
| [DialogX](https://github.com/kongzue/DialogX) | — | Apache-2.0 |
| [PermissionX](https://github.com/guolindev/PermissionX) | 1.8.1 | Apache-2.0 |
| [Java-WebSocket](https://github.com/TooTallNate/Java-WebSocket) | 1.5.2 | MIT |
| [EasyFloat](https://github.com/princekin-f/EasyFloat) | 3.0.1 | Apache-2.0 |
| [Markwon](https://github.com/noties/Markwon) | 4.6.2 | Apache-2.0 |
| [Shizuku API / Provider](https://github.com/RikkaApps/Shizuku-API) | — | Apache-2.0 |
| [7-Zip-JBinding-4Android](https://github.com/omicronapps/7-Zip-JBinding-4Android) | 16.02-2.03 | LGPL-2.1 |
| [zip4j](https://github.com/srikanth-lingala/zip4j) | 2.12.0 | Apache-2.0 |

> **关于 7-Zip-JBinding**：本项目仅通过 Maven 依赖调用其公开接口，未引入也未修改
> 其源码，仓库中不含 7-Zip 的任何源代码。因此本项目自身的代码不因该组件而
> 受 LGPL 约束。

## Native 组件

| 组件 | 版本 | 许可证 |
|---|---|---|
| [OpenSSL](https://www.openssl.org/) | 3.5.3 | Apache-2.0 |

OpenSSL 许可证全文见 <https://www.openssl.org/source/license.html>。

## 参考实现

以下项目仅作实现参考，未直接引入代码：

- [FoldDevtools](https://github.com/achyuki/FoldDevtools) — DevTools 调试相关实现思路

## WebViewUpgrade

`WebViewUpgrade` 模块基于 [WebViewUpgrade](https://github.com/MRwangqi/WebViewUpgrade)
修改而来，随本项目源码一起分发。

## npm 依赖（构建工具链）

以下依赖仅用于构建流程，不随 APK 分发。

[@netflix/nerror@1.1.3](https://github.com/Netflix/nerror) - MIT
[@nodelib/fs.scandir@2.1.5](https://github.com/nodelib/nodelib/tree/master/packages/fs/fs.scandir) - MIT
[@nodelib/fs.stat@2.0.5](https://github.com/nodelib/nodelib/tree/master/packages/fs/fs.stat) - MIT
[@nodelib/fs.walk@1.2.8](https://github.com/nodelib/nodelib/tree/master/packages/fs/fs.walk) - MIT
[@xmldom/xmldom@0.8.10](https://github.com/xmldom/xmldom) - MIT
[abbrev@3.0.1](https://github.com/npm/abbrev-js) - ISC
[android-versions@2.1.0](https://github.com/dvoiss/android-versions) - MIT
[ansi@0.3.1](https://github.com/TooTallNate/ansi.js) - MIT
[assert-plus@1.0.0](https://github.com/mcavage/node-assert-plus) - MIT
[base64-js@1.5.1](https://github.com/beatgammit/base64-js) - MIT
[big-integer@1.6.52](https://github.com/peterolson/BigInteger.js) - Unlicense
[bplist-parser@0.3.2](https://github.com/nearinfinity/node-bplist-parser) - MIT
[braces@3.0.3](https://github.com/micromatch/braces) - MIT
[cordova-android@14.0.1](https://github.com/apache/cordova-android) - Apache-2.0
[cordova-common@5.0.1](https://github.com/apache/cordova-common) - Apache-2.0
[cordova-plugin-android-permissions@1.1.5](https://github.com/NeoLSN/cordova-plugin-android-permission) - Apache*
[cordova-plugin-badge@0.8.9](https://github.com/katzer/cordova-plugin-badge) - Apache*
[cordova-plugin-battery-status@2.0.3](https://github.com/apache/cordova-plugin-battery-status) - Apache-2.0
[cordova-plugin-device@3.0.0](https://github.com/apache/cordova-plugin-device) - Apache-2.0
[cordova-plugin-dialogs@2.0.2](https://github.com/apache/cordova-plugin-dialogs) - Apache-2.0
[cordova-plugin-file-transfer@2.0.0](https://github.com/apache/cordova-plugin-file-transfer) - Apache-2.0
[cordova-plugin-file@8.1.3](https://github.com/apache/cordova-plugin-file) - Apache-2.0
[cordova-plugin-inappbrowser@6.0.0](https://github.com/apache/cordova-plugin-inappbrowser) - Apache-2.0
[cordova-plugin-insomnia@4.3.0](https://github.com/EddyVerbruggen/Insomnia-PhoneGap-Plugin) - MIT
[cordova-plugin-local-notification@1.2.1-dev](https://github.com/katzer/cordova-plugin-local-notifications) - Apache*
[cordova-plugin-statusbar@4.0.0](https://github.com/apache/cordova-plugin-statusbar) - Apache-2.0
[cordova-plugin-webview-filesystem-loader@1.0.0](https://github.com/nonameShijian/cordova-plugin-webview-filesystem-loader) - Apache-2.0
[cross-spawn@7.0.6](https://github.com/moxystudio/node-cross-spawn) - MIT
[dedent@0.7.0](https://github.com/dmnd/dedent) - MIT
[dedent@1.6.0](https://github.com/dmnd/dedent) - MIT
[elementtree@0.1.7](https://github.com/racker/node-elementtree) - Apache-2.0
[endent@2.1.0](https://github.com/ZhouHansen/endent) - MIT
[execa@5.1.1](https://github.com/sindresorhus/execa) - MIT
[extsprintf@1.4.1](https://github.com/davepacheco/node-extsprintf) - MIT
[fast-glob@3.3.3](https://github.com/mrmlnc/fast-glob) - MIT
[fast-json-parse@1.0.3](https://github.com/mcollina/fast-json-parse) - MIT
[fastq@1.19.1](https://github.com/mcollina/fastq) - ISC
[fill-range@7.1.1](https://github.com/jonschlinkert/fill-range) - MIT
[get-stream@6.0.1](https://github.com/sindresorhus/get-stream) - MIT
[glob-parent@5.1.2](https://github.com/gulpjs/glob-parent) - ISC
[human-signals@2.1.0](https://github.com/ehmicky/human-signals) - Apache-2.0
[is-extglob@2.1.1](https://github.com/jonschlinkert/is-extglob) - MIT
[is-glob@4.0.3](https://github.com/micromatch/is-glob) - MIT
[is-number@7.0.0](https://github.com/jonschlinkert/is-number) - MIT
[is-path-inside@3.0.3](https://github.com/sindresorhus/is-path-inside) - MIT
[is-stream@2.0.1](https://github.com/sindresorhus/is-stream) - MIT
[isexe@2.0.0](https://github.com/isaacs/isexe) - ISC
[isexe@3.1.1](https://github.com/isaacs/isexe) - ISC
[lodash.zip@4.2.0](https://github.com/lodash/lodash) - MIT
[lodash@4.17.21](https://github.com/lodash/lodash) - MIT
[merge-stream@2.0.0](https://github.com/grncdr/merge-stream) - MIT
[merge2@1.4.1](https://github.com/teambition/merge2) - MIT
[micromatch@4.0.8](https://github.com/micromatch/micromatch) - MIT
[mimic-fn@2.1.0](https://github.com/sindresorhus/mimic-fn) - MIT
[nopt@8.1.0](https://github.com/npm/nopt) - ISC
[npm-run-path@4.0.1](https://github.com/sindresorhus/npm-run-path) - MIT
[objectorarray@1.0.5](https://github.com/ZhouHansen/objectnotnull) - ISC
[onetime@5.1.2](https://github.com/sindresorhus/onetime) - MIT
[p-finally@1.0.0](https://github.com/sindresorhus/p-finally) - MIT
[p-try@2.2.0](https://github.com/sindresorhus/p-try) - MIT
[path-key@3.1.1](https://github.com/sindresorhus/path-key) - MIT
[picomatch@2.3.1](https://github.com/micromatch/picomatch) - MIT
[pify@4.0.1](https://github.com/sindresorhus/pify) - MIT
[plist@3.1.0](https://github.com/TooTallNate/node-plist) - MIT
[properties-parser@0.6.0](https://github.com/xavi-/node-properties-parser) - MIT
[q@1.5.1](https://github.com/kriskowal/q) - MIT
[queue-microtask@1.2.3](https://github.com/feross/queue-microtask) - MIT
[read-chunk@3.2.0](https://github.com/sindresorhus/read-chunk) - MIT
[reusify@1.1.0](https://github.com/mcollina/reusify) - MIT
[run-parallel@1.2.0](https://github.com/feross/run-parallel) - MIT
[sax@1.1.4](https://github.com/isaacs/sax-js) - ISC
[semver@7.7.2](https://github.com/npm/node-semver) - ISC
[shebang-command@2.0.0](https://github.com/kevva/shebang-command) - MIT
[shebang-regex@3.0.0](https://github.com/sindresorhus/shebang-regex) - MIT
[signal-exit@3.0.7](https://github.com/tapjs/signal-exit) - ISC
[string-argv@0.3.2](https://github.com/mccormicka/string-argv) - MIT
[strip-bom@4.0.0](https://github.com/sindresorhus/strip-bom) - MIT
[strip-final-newline@2.0.0](https://github.com/sindresorhus/strip-final-newline) - MIT
[to-regex-range@5.0.1](https://github.com/micromatch/to-regex-range) - MIT
[untildify@4.0.0](https://github.com/sindresorhus/untildify) - MIT
[which@2.0.2](https://github.com/isaacs/node-which) - ISC
[which@5.0.0](https://github.com/npm/node-which) - ISC
[with-open-file@0.1.7](https://github.com/raphinesse/with-open-file) - MIT
[xmlbuilder@15.1.1](https://github.com/oozcitak/xmlbuilder-js) - MIT

<small>* 标记的许可证字段取自该包的元数据，原文为 `Apache*`。</small>
