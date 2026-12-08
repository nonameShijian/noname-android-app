#!/usr/bin/env node
/**
 * after_platform_add hook.
 *
 * Purpose: repair cordova's plugin metadata cache.
 *
 * Problem
 * -------
 * `cordova platform add android` decides whether a plugin is "already installed"
 * by reading plugins/android.json. That file records the state of the *previous*
 * installation. If platforms/ was deleted and recreated, the file still claims
 * every plugin is installed, so the new platform ends up with no plugin sources
 * at all and the build fails with ClassNotFoundException / missing resources.
 *
 * What this hook does
 * -------------------
 * After platform add, check whether each plugin registered in plugins/android.json
 * actually left artefacts on the platform (Java sources or www scripts).
 * Only the missing ones are (re)installed individually; plugins that are already
 * present are left untouched, which avoids "xxx.java already exists!" errors.
 *
 * Note: cordova may pass platform names with a version, e.g. ["android@15.1.0"],
 * so matching must use a prefix comparison rather than an exact match.
 */
'use strict';

const fs = require('fs');
const path = require('path');
const { execFileSync } = require('child_process');

// Is this plugin actually present on the generated platform?
function isPluginOnPlatform(projectRoot, platformDir, pluginId) {
    const appMain = path.join(platformDir, 'app', 'src', 'main');

    // 1) plugin JS assets (not every plugin has them, so this alone is not enough)
    const pluginWww = path.join(appMain, 'assets', 'www', 'plugins', pluginId);
    if (fs.existsSync(pluginWww)) {
        return true;
    }

    // 2) read the plugin's plugin.xml and look for its Java target-dir
    const pluginXmlPath = path.join(projectRoot, 'plugins', pluginId, 'plugin.xml');
    if (!fs.existsSync(pluginXmlPath)) {
        return false;
    }
    const xml = fs.readFileSync(pluginXmlPath, 'utf8');

    const dirs = new Set();
    const re = /<source-file[^>]*target-dir="([^"]+)"/g;
    let m;
    while ((m = re.exec(xml)) !== null) {
        dirs.add(m[1]);
    }
    for (const d of dirs) {
        const rel = d.replace(/^src\//, '');
        if (fs.existsSync(path.join(appMain, 'java', rel))) {
            return true;
        }
    }

    // 3) resource-only plugin: cannot judge by Java dirs, assume installed
    return dirs.size === 0 && !xml.includes('<source-file');
}

function delay(ms) {
    return new Promise((resolve) => setTimeout(resolve, ms));
}

// Install the given plugin list one by one. One failure does not stop the rest.
function installPlugins(context, pluginIds) {
    const projectRoot = context.opts.projectRoot;
    const isWin = process.platform === 'win32';
    const cordovaCmd = isWin ? 'npx.cmd' : 'npx';

    // Some plugins are local (not published on npm), e.g.
    // cordova-plugin-webview-filesystem-loader. For those we must pass a real
    // directory, otherwise cordova queries the npm registry and fails with E404.
    let pkg = {};
    try {
        pkg = JSON.parse(fs.readFileSync(path.join(projectRoot, 'package.json'), 'utf8'));
    } catch (e) {
        // ignore, fall back to installing by name
    }
    const devDeps = pkg.devDependencies || {};

    let ok = 0;
    for (const id of pluginIds) {
        let source = id;

        const spec = devDeps[id];
        if (spec && /^file:/.test(spec)) {
            const abs = path.resolve(projectRoot, spec.replace(/^file:/, ''));
            if (!fs.existsSync(abs)) {
                console.log('[after_platform_add] local plugin path missing, skip: ' + id);
                continue;
            }
            source = abs;
        } else if (!spec) {
            // not declared in devDependencies: fall back to plugins/<id>
            const localDir = path.join(projectRoot, 'plugins', id);
            if (!fs.existsSync(path.join(localDir, 'package.json'))) {
                console.log('[after_platform_add] cannot resolve plugin source, skip: ' + id);
                continue;
            }
            source = localDir;
        }

        try {
            execFileSync(cordovaCmd, ['cordova', 'plugin', 'add', source, '--nosave'], {
                cwd: projectRoot,
                stdio: 'inherit',
                shell: isWin,
            });
            ok++;
        } catch (err) {
            console.log('[after_platform_add] plugin install failed: ' + id);
        }
    }
    console.log('[after_platform_add] reinstall done: ' + ok + '/' + pluginIds.length);

    return Promise.resolve();
}

module.exports = function (context) {
    const projectRoot = context.opts.projectRoot;
    const platforms = (context && context.opts && context.opts.platforms) || [];

    // cordova may pass ["android"] or ["android@15.1.0"]: compare by prefix
    const hasAndroid = platforms.length === 0 ||
        platforms.some((p) => String(p).split('@')[0] === 'android');

    if (!hasAndroid) {
        return Promise.resolve();
    }

    const platformDir = path.join(projectRoot, 'platforms', 'android');
    const androidJson = path.join(projectRoot, 'plugins', 'android.json');

    if (!fs.existsSync(platformDir)) {
        console.log('[after_platform_add] platforms/android missing, skip');
        return Promise.resolve();
    }
    if (!fs.existsSync(androidJson)) {
        console.log('[after_platform_add] plugins/android.json missing: platform add installed all plugins');
        return Promise.resolve();
    }

    let registry;
    try {
        registry = JSON.parse(fs.readFileSync(androidJson, 'utf8'));
    } catch (e) {
        // Corrupted file: just remove it, platform add will recreate it.
        // Do not force a reinstall here, that would race with platform add itself.
        console.log('[after_platform_add] android.json unreadable, removed');
        fs.unlinkSync(androidJson);
        return Promise.resolve();
    }

    const installed = Object.keys(registry.installed_plugins || {});
    if (installed.length === 0) {
        return Promise.resolve();
    }

    const missing = installed.filter((id) => !isPluginOnPlatform(projectRoot, platformDir, id));

    if (missing.length === 0) {
        console.log('[after_platform_add] plugin metadata matches platform (' +
            installed.length + ' plugins present)');
        return Promise.resolve();
    }

    // Guard against a false positive: right after platform add some plugins may
    // still be writing to disk. Re-check after a short delay before acting.
    return delay(1500).then(() => {
        const missingRetry = installed.filter((id) => !isPluginOnPlatform(projectRoot, platformDir, id));
        if (missingRetry.length === 0) {
            console.log('[after_platform_add] re-check passed, no reinstall needed');
            return Promise.resolve();
        }

        console.log('[after_platform_add] ' + missingRetry.length + ' plugin(s) registered but not on platform:');
        missingRetry.forEach((id) => console.log('    - ' + id));
        console.log('[after_platform_add] installing the missing ones only...');

        // Deliberately do NOT delete android.json: it also records plugins that
        // platform add already installed. Removing it makes cordova reinstall
        // everything and trip over "xxx.java already exists!".
        return installPlugins(context, missingRetry);
    });
};
