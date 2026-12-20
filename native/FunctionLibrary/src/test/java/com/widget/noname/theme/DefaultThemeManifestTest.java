package com.widget.noname.theme;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * 「默认主题」的 manifest 与代码实际支持的键保持一致。
 *
 * <p>为什么需要这个测试：默认主题以前是空 manifest，全靠 {@code theme_defaults.xml}
 * 兜底，两边永远不会对不上。现在它改成显式声明所有键，一旦代码里改了键名、
 * 或者 manifest 里写了代码不认识的键，界面上不会有任何报错 ——
 * 只是那个颜色悄悄退回 fallback，很难发现。这里把它钉住。
 *
 * <p>数据源是 FunctionTheme 模块 assets 下的真实文件，不是拷贝一份常量 ——
 * 否则测试通过而真机上仍然是旧的。
 */
public class DefaultThemeManifestTest {

    /** 相对 {@code native/} 的路径（单测的 user.dir 是模块目录 native/FunctionLibrary） */
    private static final String MANIFEST_RELATIVE = "FunctionTheme/src/main/assets/themes/默认主题/manifest.json";

    private static java.io.File findManifest() {
        java.io.File dir = new java.io.File(System.getProperty("user.dir"));
        // 从模块目录往上找到 native/，再从那里拼相对路径；最多退三层，避免死循环
        for (int i = 0; i < 3 && dir != null; i++) {
            java.io.File candidate = new java.io.File(dir, MANIFEST_RELATIVE);
            if (candidate.isFile()) {
                return candidate;
            }
            dir = dir.getParentFile();
        }
        return null;
    }

    private static String readManifest() throws IOException {
        java.io.File file = findManifest();
        assertNotNull("找不到默认主题的 manifest（user.dir="
                + System.getProperty("user.dir") + "）", file);
        try (InputStream in = new java.io.FileInputStream(file)) {
            byte[] buf = new byte[(int) file.length()];
            int read = 0;
            while (read < buf.length) {
                int n = in.read(buf, read, buf.length - read);
                if (n < 0) {
                    break;
                }
                read += n;
            }
            return new String(buf, 0, read, StandardCharsets.UTF_8);
        }
    }

    @Test
    public void manifestParses() throws IOException {
        ThemeSpec spec = ThemeSpec.parse(readManifest());
        assertEquals("默认主题", spec.getName());
        assertNotNull(spec.getAuthor());
    }

    @Test
    public void declaresEveryStyleColorKey() throws IOException {
        ThemeSpec spec = ThemeSpec.parse(readManifest());
        // 与 ThemeResolver.Style 里的键一一对应
        String[] keys = {
                "primary", "on_primary", "background", "surface", "surface_panel",
                "on_surface", "on_surface_dim", "divider",
                "on_panel", "on_panel_dim", "divider_on_panel",
        };
        for (String key : keys) {
            assertNotNull("默认主题缺少颜色键: " + key, spec.color(key));
        }
    }

    @Test
    public void hasDarkPalette() throws IOException {
        ThemeSpec spec = ThemeSpec.parse(readManifest());
        assertTrue("默认主题应当自带深色色板", spec.hasDarkColors());
    }

    @Test
    public void darkPaletteCoversEveryStyleColorKey() throws IOException {
        ThemeSpec spec = ThemeSpec.parse(readManifest());
        ThemeSpec dark = spec.withDarkColors();
        String[] keys = {
                "primary", "on_primary", "background", "surface", "surface_panel",
                "on_surface", "on_surface_dim", "divider",
                "on_panel", "on_panel_dim", "divider_on_panel",
        };
        for (String key : keys) {
            assertNotNull("深色色板缺少: " + key, dark.color(key));
        }
    }

    @Test
    public void darkDiffersFromLightWhereItMatters() throws IOException {
        ThemeSpec spec = ThemeSpec.parse(readManifest());
        ThemeSpec dark = spec.withDarkColors();
        // 页面底色必须在夜间真的变深，否则整个夜间模式没意义
        int lightBg = spec.color("background");
        int darkBg = dark.color("background");
        assertTrue("夜间页面底色应当比浅色更暗",
                ContrastColors.luminance(darkBg) < ContrastColors.luminance(lightBg));
        // 正文色要跟着反过来
        assertTrue("夜间正文应当比浅色正文更亮",
                ContrastColors.luminance(dark.color("on_surface"))
                        > ContrastColors.luminance(spec.color("on_surface")));
    }

    @Test
    public void darkTextStaysReadableOnDarkSurface() throws IOException {
        ThemeSpec spec = ThemeSpec.parse(readManifest());
        ThemeSpec dark = spec.withDarkColors();
        for (String[] pair : new String[][]{
                {"on_surface", "surface"},
                {"on_panel", "surface_panel"},
        }) {
            int text = dark.color(pair[0]);
            int bg = dark.color(pair[1]);
            double ratio = ContrastColors.contrast(text, bg);
            assertTrue(pair[0] + " 在夜间的 " + pair[1] + " 上对比度只有 "
                            + String.format("%.2f", ratio) + "，低于 AA",
                    ratio >= ContrastColors.MIN_CONTRAST);
        }
    }

    @Test
    public void declaresDimensAndTypography() throws IOException {
        ThemeSpec spec = ThemeSpec.parse(readManifest());
        assertNotNull(spec.dimen("corner_radius"));
        assertNotNull(spec.dimen("corner_radius_small"));
        assertNotNull(spec.typography("title_size"));
        assertNotNull(spec.typography("body_size"));
    }

    @Test
    public void unknownKeysAreRejected() throws IOException {
        ThemeSpec spec = ThemeSpec.parse(readManifest());
        // 防止手滑写出代码不认识的键（会静默退回 fallback）
        assertNull(spec.color("no_such_color_key"));
    }
}
