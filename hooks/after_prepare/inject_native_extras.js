#!/usr/bin/env node
/**
 * after_prepare hook：把仓库根 native/ 下的定制注入到 cordova 生成的平台上。
 *
 * 背景：
 *   platforms/ 是构建产物，`cordova platform add/remove` 会整目录重建，
 *   `cordova prepare` 也会重写其中一部分文件。所有针对生成文件的定制，
 *   都必须在每次 prepare 之后重新注入。
 *
 * 注入清单：
 *   1. native/settings-extras.gradle        -> platforms/android/settings-extras.gradle
 *      （注册 native/ 下的自定义 Gradle 模块）
 *   2. native/repositories.gradle           -> platforms/android/repositories.gradle
 *                                          -> platforms/android/app/repositories.gradle
 *      （jitpack：com.github.* 依赖只在那里）
 *   3. native/gradle.properties             -> platforms/android/gradle.properties
 *      （UTF-8 编码 + 按 ABI 拆包）
 *   4. native/app-build-extras.gradle       -> platforms/android/app/build-extras.gradle
 *      （:app 的模块依赖、compileSdk 37、dataBinding 等）
 *   5. release-signing.properties           -> platforms/android/release-signing.properties
 *      debug-signing.properties             -> platforms/android/debug-signing.properties
 *   6. native/app-custom/*                  -> platforms/android/app/src/main/*
 *      （自有 Java、assets、res；cordova 会生成一份模板 MainActivity，需覆盖）
 *
 * 注意：本脚本必须幂等，可重复执行。
 */
'use strict';

const fs = require('fs');
const path = require('path');

// 递归复制目录：dst 中同名文件会被覆盖（用于覆盖 cordova 生成的模板文件）
function copyDirRecursive(srcDir, dstDir, log) {
    if (!fs.existsSync(srcDir)) {
        return 0;
    }
    let count = 0;
    for (const entry of fs.readdirSync(srcDir, { withFileTypes: true })) {
        const src = path.join(srcDir, entry.name);
        const dst = path.join(dstDir, entry.name);
        if (entry.isDirectory()) {
            count += copyDirRecursive(src, dst, log);
        } else {
            fs.mkdirSync(path.dirname(dst), { recursive: true });
            fs.copyFileSync(src, dst);
            count++;
        }
    }
    return count;
}

module.exports = function (context) {
    const projectRoot = context.opts.projectRoot;
    const platforms = context.opts.platforms || [];

    // platforms 可能是 ["android"] 或 ["android@15.1.0"]，按前缀判断更稳妥
    const hasAndroid = platforms.length === 0 ||
        platforms.some((p) => String(p).split('@')[0] === 'android');

    if (!hasAndroid) {
        return Promise.resolve();
    }

    const platformDir = path.join(projectRoot, 'platforms', 'android');
    if (!fs.existsSync(platformDir)) {
        console.log('[inject-native-extras] platforms/android 不存在，跳过');
        return Promise.resolve();
    }

    const nativeDir = path.join(projectRoot, 'native');
    const appMain = path.join(platformDir, 'app', 'src', 'main');

    // --- 单文件注入 ---
    const fileTasks = [
        {
            name: 'settings-extras.gradle',
            src: path.join(nativeDir, 'settings-extras.gradle'),
            dst: path.join(platformDir, 'settings-extras.gradle'),
        },
        {
            name: 'repositories.gradle (platform root)',
            src: path.join(nativeDir, 'repositories.gradle'),
            dst: path.join(platformDir, 'repositories.gradle'),
        },
        {
            // app/build.gradle 中 apply from: 'repositories.gradle' 是相对 app/ 的，
            // 且发生在 allprojects 之外，所以 app/ 下也必须有一份。
            name: 'repositories.gradle (app)',
            src: path.join(nativeDir, 'repositories.gradle'),
            dst: path.join(platformDir, 'app', 'repositories.gradle'),
        },
        {
            name: 'gradle.properties',
            src: path.join(nativeDir, 'gradle.properties'),
            dst: path.join(platformDir, 'gradle.properties'),
        },
        {
            name: 'app-build-extras.gradle',
            src: path.join(nativeDir, 'app-build-extras.gradle'),
            dst: path.join(platformDir, 'app', 'build-extras.gradle'),
        },
        {
            // cordova 在 app/build.gradle 里查找 file('../release-signing.properties')
            name: 'release-signing.properties',
            src: path.join(projectRoot, 'release-signing.properties'),
            dst: path.join(platformDir, 'release-signing.properties'),
        },
        {
            // 同上，debug 侧查找 file('../debug-signing.properties')，
            // 命中后 cordova 会把它应用到 signingConfigs.debug。
            // 显式固定 keystore，避免换机器 / 换 ANDROID_SDK_HOME 后
            // debug 包签名漂移（该签名在 nativelib.cpp 的白名单里）。
            name: 'debug-signing.properties',
            src: path.join(projectRoot, 'debug-signing.properties'),
            dst: path.join(platformDir, 'debug-signing.properties'),
        },
    ];

    for (const task of fileTasks) {
        if (!fs.existsSync(task.src)) {
            console.log('[inject-native-extras] 源文件不存在，跳过: ' + task.name);
            continue;
        }
        if (fs.existsSync(task.dst)) {
            const a = fs.readFileSync(task.src);
            const b = fs.readFileSync(task.dst);
            if (a.equals(b)) {
                console.log('[inject-native-extras] 已是最新: ' + task.name);
                continue;
            }
        }
        fs.mkdirSync(path.dirname(task.dst), { recursive: true });
        fs.copyFileSync(task.src, task.dst);
        console.log('[inject-native-extras] 已注入: ' + task.name);
    }

    // --- 目录注入（自有 Java / assets / res）---
    const customDir = path.join(nativeDir, 'app-custom');
    if (!fs.existsSync(customDir)) {
        console.log('[inject-native-extras] native/app-custom 不存在，跳过目录注入');
        return Promise.resolve();
    }

    const dirTasks = [
        { name: 'java', src: path.join(customDir, 'java'), dst: path.join(appMain, 'java') },
        { name: 'assets', src: path.join(customDir, 'assets'), dst: path.join(appMain, 'assets') },
        { name: 'res', src: path.join(customDir, 'res'), dst: path.join(appMain, 'res') },
    ];

    for (const task of dirTasks) {
        if (!fs.existsSync(task.src)) {
            console.log('[inject-native-extras] 目录不存在，跳过: app-custom/' + task.name);
            continue;
        }
        const n = copyDirRecursive(task.src, task.dst, true);
        console.log('[inject-native-extras] 已注入: app-custom/' + task.name + ' (' + n + ' 个文件)');
    }

    // --- 清除 cordova 模板自带的 mipmap 图标 ---
    //
    // cordova platform add 会把模板里的 ic_launcher.png / ic_launcher_*.png
    // 复制到 app/src/main/res/mipmap-*。因为 app 模块的资源优先级高于
    // 依赖库（FunctionLibrary），这些 .png 会覆盖库里的 ic_launcher.webp，
    // 导致应用显示成 cordova 的默认图标。
    //
    // 本项目所有启动图标都由 FunctionLibrary / FunctionSettings 以 .webp
    // 提供，并通过 4 个 SplashScreenActivity 各带一个 android:icon
    // 实现动态换图标，因此 app 模块里的这些模板图标必须删除。
    const resDir = path.join(appMain, 'res');
    let removed = 0;
    if (fs.existsSync(resDir)) {
        for (const entry of fs.readdirSync(resDir, { withFileTypes: true })) {
            if (!entry.isDirectory() || !entry.name.startsWith('mipmap')) {
                continue;
            }
            const dir = path.join(resDir, entry.name);
            for (const f of fs.readdirSync(dir)) {
                if (f.startsWith('ic_launcher')) {
                    fs.unlinkSync(path.join(dir, f));
                    removed++;
                }
            }
            // 目录已空则一并删掉，保持 res 干净
            if (fs.readdirSync(dir).length === 0) {
                fs.rmdirSync(dir);
            }
        }
    }
    console.log('[inject-native-extras] 已清除 cordova 默认图标: ' + removed + ' 个文件');

    // --- 修正 MainActivity 的 intent-filter ---
    //
    // cordova 模板给 MainActivity 生成的是 MAIN + LAUNCHER + VIEW，
    // 会让桌面多出一个"无名杀"图标（本项目真正的启动入口是
    // SplashScreenActivity，共 4 个用于动态换图标）。
    //
    // 原版手工 manifest 里 MainActivity 只有 VIEW（非启动入口）。
    // 因为 config.xml 的 edit-config 只能合并属性、无法删除子节点，
    // 这里直接改写生成的 manifest。
    const manifestPath = path.join(appMain, 'AndroidManifest.xml');
    if (fs.existsSync(manifestPath)) {
        let xml = fs.readFileSync(manifestPath, 'utf8');
        const before = xml;

        // 定位 MainActivity 元素：把含 LAUNCHER 的 intent-filter 换成原版的 VIEW filter
        const mainActivityRe = /(<activity\b[^>]*android:name="MainActivity"[^>]*>)([\s\S]*?)(<\/activity>)/;
        const m = xml.match(mainActivityRe);
        if (m) {
            // 原版 MainActivity 只有一个 VIEW filter（带 launcher_name 标签），
            // 不是启动入口，但保留了"可由外部 VIEW intent 唤起"的能力。
            const viewFilter =
                '        <intent-filter android:label="@string/launcher_name">\n' +
                '            <action android:name="android.intent.action.VIEW" />\n' +
                '            <category android:name="android.intent.category.DEFAULT" />\n' +
                '        </intent-filter>\n';

            const rebuilt = xml.replace(mainActivityRe, (all, open, body, close) => {
                if (!/android\.intent\.category\.LAUNCHER/.test(body)) {
                    return all; // 已经是干净的，不重复处理
                }
                return open + '\n' + viewFilter + '    ' + close;
            });
            xml = rebuilt;
        }

        // 顺带删除空行堆积
        xml = xml.replace(/\n[ \t]*\n[ \t]*\n/g, '\n');

        if (xml !== before) {
            fs.writeFileSync(manifestPath, xml);
            console.log('[inject-native-extras] 已移除 MainActivity 的 LAUNCHER 入口');
        } else {
            console.log('[inject-native-extras] MainActivity intent-filter 无需调整');
        }
    }

    // --- 确保 config.xml 保留自定义 Cordova 插件声明 ---
    //
    // platform add / prepare 会按根 config.xml 重新生成 app/src/main/res/xml/config.xml。
    // 本项目的 Devtools（Shizuku Root 调试控制台）和 RenderProcessGone 两个插件不是
    // npm 插件，只在 config.xml 里手工声明；重建后会丢失，表现为调试模式打开却完全不
    // 出现 DevTools（也没有报错，因为插件根本没被 Cordova 加载）。
    // 注意：native/FunctionLibrary/src/main/res/xml/config.xml 里的同名声明会被
    // app 模块的同名资源覆盖，不能依赖它，必须在生成的 app config.xml 里补回。
    const appConfigPath = path.join(appMain, 'res', 'xml', 'config.xml');
    if (fs.existsSync(appConfigPath)) {
        let xml = fs.readFileSync(appConfigPath, 'utf8');
        const features = [
            { name: 'Devtools', pkg: 'org.apache.cordova.devtools.Devtools' },
            { name: 'RenderProcessGone', pkg: 'com.widget.noname.engine.RenderProcessGonePlugin' },
        ];
        let changed = false;
        for (const f of features) {
            if (xml.includes(`<feature name="${f.name}"`)) {
                continue;
            }
            const block =
                `    <feature name="${f.name}">\n` +
                `        <param name="android-package" value="${f.pkg}" />\n` +
                `        <param name="onload" value="true" />\n` +
                `    </feature>\n`;
            if (xml.includes('</widget>')) {
                xml = xml.replace('</widget>', block + '</widget>');
                changed = true;
            }
        }
        if (changed) {
            fs.writeFileSync(appConfigPath, xml);
            console.log('[inject-native-extras] 已补回 config.xml 自定义 feature: Devtools / RenderProcessGone');
        }
    }

    return Promise.resolve();
};

