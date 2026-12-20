package com.widget.noname.function.functionversion.util;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Log;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 从 HTML 项目里找图标。
 *
 * <h3>找的顺序</h3>
 * <ol>
 *   <li>{@code manifest.webmanifest} 的 {@code icons[].src}（标准来源，最可靠）</li>
 *   <li>{@code index.html} 里所有 {@code <link rel="...icon...">} 图标</li>
 *   <li>项目根目录下的 {@code icon.png} / {@code favicon.ico} 等常见文件名</li>
 * </ol>
 *
 * <h3>多个图标怎么选</h3>
 * 一个页面经常写多个 icon（例如云·原神写了不带尺寸的 favicon.ico
 * 和 {@code sizes="128x128"} 的图标）。版本页卡片只有 44dp，
 * 所以优先选「声明的尺寸最大」的那个；都没写 sizes 时才用先出现的那个。
 * SVG（mask-icon / .svg）BitmapFactory 解不了，直接跳过。
 *
 * <p>找不到就返回 null，调用方回退到「当前主题配置的应用图标」。
 */
public final class HtmlProjectIcon {

    private static final String TAG = "HtmlProjectIcon";

    private static final Pattern LINK_TAG = Pattern.compile("(?is)<link\\b[^>]*>");
    private static final Pattern ATTR = Pattern.compile(
            "(?is)([a-zA-Z_:][-a-zA-Z0-9_:.]*)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)')");
    private static final Pattern SIZE_TOKEN = Pattern.compile("(?i)(\\d+)\\s*[xX]\\s*(\\d+)");

    private static final Pattern MANIFEST_ICONS =
            Pattern.compile("(?is)\"icons\"\\s*:\\s*\\[(.*?)\\]");
    private static final Pattern MANIFEST_OBJECT = Pattern.compile("(?s)\\{[^{}]*\\}");
    private static final Pattern JSON_SRC =
            Pattern.compile("(?is)\"src\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern JSON_SIZES =
            Pattern.compile("(?is)\"sizes\"\\s*:\\s*\"([^\"]*)\"");
    private static final Pattern JSON_TYPE =
            Pattern.compile("(?is)\"type\"\\s*:\\s*\"([^\"]*)\"");

    private HtmlProjectIcon() {
    }

    /** 候选图标：路径 + 声明的 sizes + MIME type（都可能为 null） */
    private static final class Candidate {
        String href;
        String sizes;
        String type;
    }

    /**
     * 在项目根目录里找图标并解码。
     *
     * @param projectDir HTML 项目根目录
     * @return 解码好的图标；找不到或解不出返回 null
     */
    @Nullable
    public static Bitmap load(@Nullable File projectDir) {
        File file = findIconFile(projectDir);
        if (file == null) {
            return null;
        }
        try {
            return BitmapFactory.decodeFile(file.getAbsolutePath());
        } catch (Throwable t) {
            Log.w(TAG, "图标解码失败: " + file, t);
            return null;
        }
    }

    /** 在项目目录里定位图标文件；找不到返回 null */
    @Nullable
    public static File findIconFile(@Nullable File projectDir) {
        if (projectDir == null || !projectDir.isDirectory()) {
            return null;
        }

        // 1. manifest.webmanifest / manifest.json
        File manifest = firstExisting(projectDir,
                "manifest.webmanifest", "manifest.json", "app.webmanifest");
        if (manifest != null) {
            File f = pickBest(projectDir, iconsFromManifest(readText(manifest)));
            if (f != null) {
                return f;
            }
        }

        // 2. index.html 的 <link rel="icon"> / apple-touch-icon 等
        File index = firstExisting(projectDir, "index.html", "index.htm");
        if (index != null) {
            File f = pickBest(projectDir, iconsFromHtml(readText(index)));
            if (f != null) {
                return f;
            }
        }

        // 3. 常见文件名
        return firstExisting(projectDir,
                "icon.png", "icon.jpg", "icon.jpeg", "icon.webp",
                "favicon.ico", "favicon.png");
    }

    /**
     * 从 webmanifest 里取所有候选图标。
     *
     * <p>不引入 JSON 库：这里只找 icons 数组里的几个简单字段，正则够用。
     */
    @NonNull
    private static List<Candidate> iconsFromManifest(@Nullable String json) {
        List<Candidate> out = new ArrayList<>();
        if (json == null) {
            return out;
        }
        Matcher array = MANIFEST_ICONS.matcher(json);
        if (!array.find()) {
            return out;
        }
        String body = array.group(1);
        Matcher obj = MANIFEST_OBJECT.matcher(body);
        while (obj.find()) {
            String s = obj.group();
            Candidate c = new Candidate();
            Matcher src = JSON_SRC.matcher(s);
            if (src.find()) {
                c.href = src.group(1);
            }
            Matcher sizes = JSON_SIZES.matcher(s);
            if (sizes.find()) {
                c.sizes = sizes.group(1);
            }
            Matcher type = JSON_TYPE.matcher(s);
            if (type.find()) {
                c.type = type.group(1);
            }
            if (c.href != null && !c.href.isEmpty()) {
                out.add(c);
            }
        }
        return out;
    }

    /** 从 index.html 里取出所有 rel 含 icon 的 <link> 候选 */
    @NonNull
    private static List<Candidate> iconsFromHtml(@Nullable String html) {
        List<Candidate> out = new ArrayList<>();
        if (html == null) {
            return out;
        }
        Matcher link = LINK_TAG.matcher(html);
        while (link.find()) {
            String tag = link.group();
            String rel = null, href = null, sizes = null, type = null;
            Matcher attr = ATTR.matcher(tag);
            while (attr.find()) {
                String name = attr.group(1).toLowerCase(Locale.ROOT);
                String value = attr.group(2) != null ? attr.group(2) : attr.group(3);
                switch (name) {
                    case "rel":
                        rel = value == null ? null : value.toLowerCase(Locale.ROOT);
                        break;
                    case "href":
                        href = value;
                        break;
                    case "sizes":
                        sizes = value;
                        break;
                    case "type":
                        type = value;
                        break;
                    default:
                        break;
                }
            }
            if (rel == null || href == null || href.isEmpty()) {
                continue;
            }
            // rel 可能是 "shortcut icon" / "apple-touch-icon" / "mask-icon"（mask 不算）
            boolean isIcon = false;
            for (String token : rel.trim().split("\\s+")) {
                if (token.equals("icon") || token.startsWith("apple-touch-icon")) {
                    isIcon = true;
                    break;
                }
            }
            if (!isIcon) {
                continue;
            }
            Candidate c = new Candidate();
            c.href = href;
            c.sizes = sizes;
            c.type = type;
            out.add(c);
        }
        return out;
    }

    /**
     * 在所有候选里选一个：能解析到本地文件、且声明的尺寸最大者优先；
     * 尺寸相同（或都没写 sizes）时保留先出现的那个。
     */
    @Nullable
    private static File pickBest(@NonNull File projectDir, @NonNull List<Candidate> candidates) {
        File best = null;
        int bestScore = -1;
        for (Candidate c : candidates) {
            if (isSvg(c)) {
                continue;
            }
            File f = resolve(projectDir, c.href);
            if (f == null) {
                continue;
            }
            int score = sizeScore(c.sizes);
            if (score > bestScore) {
                best = f;
                bestScore = score;
            }
        }
        return best;
    }

    private static boolean isSvg(@NonNull Candidate c) {
        if (c.type != null && c.type.toLowerCase(Locale.ROOT).contains("svg")) {
            return true;
        }
        return c.href != null && c.href.toLowerCase(Locale.ROOT).contains(".svg");
    }

    /** sizes="128x128" / "16x16 32x32" 里取最大的正方形边长；没写返回 0 */
    private static int sizeScore(@Nullable String sizes) {
        if (sizes == null || sizes.trim().isEmpty()) {
            return 0;
        }
        int best = 0;
        Matcher m = SIZE_TOKEN.matcher(sizes);
        while (m.find()) {
            try {
                int w = Integer.parseInt(m.group(1));
                int h = Integer.parseInt(m.group(2));
                best = Math.max(best, Math.min(w, h));
            } catch (NumberFormatException ignored) {
            }
        }
        return best;
    }

    /** 把相对路径解析成项目内的真实文件；不在项目内或不存在时返回 null */
    @Nullable
    private static File resolve(@NonNull File projectDir, @Nullable String relPath) {
        if (relPath == null || relPath.isEmpty()) {
            return null;
        }
        // 去掉前导 ./ 和 /
        String p = relPath.trim();
        while (p.startsWith("./")) {
            p = p.substring(2);
        }
        while (p.startsWith("/")) {
            p = p.substring(1);
        }
        // 不允许跳出项目目录（../ 这种直接拒掉）
        if (p.contains("..")) {
            return null;
        }
        File f = new File(projectDir, p);
        return f.isFile() ? f : null;
    }

    @Nullable
    private static File firstExisting(@NonNull File dir, @NonNull String... names) {
        for (String n : names) {
            File f = new File(dir, n);
            if (f.isFile() && f.length() > 0) {
                return f;
            }
        }
        return null;
    }

    @Nullable
    private static String readText(@NonNull File f) {
        try {
            byte[] bytes = java.nio.file.Files.readAllBytes(f.toPath());
            return new String(bytes, java.nio.charset.StandardCharsets.UTF_8);
        } catch (Throwable t) {
            return null;
        }
    }
}
