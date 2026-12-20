package com.widget.noname.theme;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;

/**
 * 内置主题的资源完整性。
 *
 * <p>起因：四个内置主题原本都没有 {@code sounds} 段，也没有音频文件。
 * 虽然 {@link SoundEffects} 有内置兜底，但主题包自身「声明了哪些音效」
 * 是它的一部分能力，缺了就等于主题不知道有音效这回事。
 *
 * <p>这类问题不会报错、不会崩溃，只是「点了没声音」，
 * 而且换主题之后才感觉到不同 —— 很难定位。用测试钉住。
 */
public class BuiltInThemeAssetsTest {

    @Test
    public void everyBuiltInThemeDeclaresSounds() throws Exception {
        for (String name : BuiltInThemes.names()) {
            File manifest = manifestOf(name);
            assertTrue("内置主题缺少 manifest: " + name, manifest.isFile());
            String json = read(manifest);
            ThemeSpec spec = ThemeSpec.parse(json);
            assertNotNull("主题「" + name + "」没有 click 音效声明",
                    spec.sound(SoundEffects.KEY_CLICK));
            assertNotNull("主题「" + name + "」没有 success 音效声明",
                    spec.sound(SoundEffects.KEY_SUCCESS));
            assertNotNull("主题「" + name + "」没有 error 音效声明",
                    spec.sound(SoundEffects.KEY_ERROR));
        }
    }

    @Test
    public void declaredSoundFilesExist() throws Exception {
        for (String name : BuiltInThemes.names()) {
            File dir = themeDirOf(name);
            ThemeSpec spec = ThemeSpec.parse(read(manifestOf(name)));
            for (String key : new String[]{
                    SoundEffects.KEY_CLICK,
                    SoundEffects.KEY_SUCCESS,
                    SoundEffects.KEY_ERROR}) {
                String rel = spec.sound(key);
                if (rel == null) {
                    continue; // 上一条测试会报
                }
                assertTrue("主题「" + name + "」声明的音效文件不存在: " + rel,
                        new File(dir, rel).isFile());
            }
        }
    }

    // ------------------------------------------------------------ 工具

    /**
     * 从工作目录往上找主题资源目录。
     *
     * <p>单测的 user.dir 是 {@code native/FunctionLibrary}，
     * 而主题资源在 {@code native/FunctionTheme/src/main/assets/themes}。
     */
    private static File assetsRoot() {
        File cur = new File(System.getProperty("user.dir")).getAbsoluteFile();
        for (int i = 0; i < 4 && cur != null; i++) {
            File candidate = new File(cur,
                    "FunctionTheme/src/main/assets/themes");
            if (candidate.isDirectory()) {
                return candidate;
            }
            cur = cur.getParentFile();
        }
        return new File("native/FunctionTheme/src/main/assets/themes");
    }

    private static File themeDirOf(String name) {
        return new File(assetsRoot(), name);
    }

    private static File manifestOf(String name) {
        return new File(themeDirOf(name), "manifest.json");
    }

    private static String read(File f) throws Exception {
        return new String(java.nio.file.Files.readAllBytes(f.toPath()),
                java.nio.charset.StandardCharsets.UTF_8);
    }
}
