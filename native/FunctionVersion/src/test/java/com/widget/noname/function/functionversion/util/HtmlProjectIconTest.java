package com.widget.noname.function.functionversion.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

public class HtmlProjectIconTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    private void write(File dir, String name, String content) throws Exception {
        File f = new File(dir, name);
        f.getParentFile().mkdirs();
        Files.write(f.toPath(), content.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    public void picksLargerSizedIconOverFirstUnspecifiedOne() throws Exception {
        File dir = folder.newFolder();
        write(dir, "favicon.ico", "x");
        write(dir, "favicon_128.ico", "x");
        write(dir, "index.html", "<head>"
                + "<link rel=\"icon\" href=\"favicon.ico\">"
                + "<link rel=\"icon\" href=\"favicon_128.ico\" sizes=\"128x128\">"
                + "</head>");
        File icon = HtmlProjectIcon.findIconFile(dir);
        assertEquals(new File(dir, "favicon_128.ico"), icon);
    }

    @Test
    public void picksLargestAmongMultipleDeclaredSizes() throws Exception {
        File dir = folder.newFolder();
        write(dir, "a.png", "x");
        write(dir, "b.png", "x");
        write(dir, "c.png", "x");
        write(dir, "index.html", "<link href='a.png' rel='icon' sizes='16x16 32x32'>"
                + "<link rel='shortcut icon' href='b.png' sizes='512x512'>"
                + "<link rel='apple-touch-icon' href='c.png' sizes='180x180'>");
        assertEquals(new File(dir, "b.png"), HtmlProjectIcon.findIconFile(dir));
    }

    @Test
    public void keepsFirstWhenNoSizesDeclared() throws Exception {
        File dir = folder.newFolder();
        write(dir, "one.ico", "x");
        write(dir, "two.ico", "x");
        write(dir, "index.html", "<link rel=\"icon\" href=\"one.ico\">"
                + "<link rel=\"icon\" href=\"two.ico\">");
        assertEquals(new File(dir, "one.ico"), HtmlProjectIcon.findIconFile(dir));
    }

    @Test
    public void manifestPrefersLargestResolvableIcon() throws Exception {
        File dir = folder.newFolder();
        write(dir, "i48.png", "x");
        write(dir, "i192.png", "x");
        write(dir, "manifest.webmanifest", "{\"icons\":["
                + "{\"src\":\"i48.png\",\"sizes\":\"48x48\",\"type\":\"image/png\"},"
                + "{\"src\":\"i192.png\",\"sizes\":\"192x192\",\"type\":\"image/png\"}"
                + "]}");
        assertEquals(new File(dir, "i192.png"), HtmlProjectIcon.findIconFile(dir));
    }

    @Test
    public void skipsSvgAndFallsBackToRaster() throws Exception {
        File dir = folder.newFolder();
        write(dir, "sprite.svg", "<svg/>");
        write(dir, "icon.png", "x");
        write(dir, "index.html", "<link rel=\"mask-icon\" href=\"sprite.svg\" sizes=\"512x512\">"
                + "<link rel=\"icon\" href=\"sprite.svg\" type=\"image/svg+xml\" sizes=\"256x256\">"
                + "<link rel=\"icon\" href=\"icon.png\" sizes=\"64x64\">");
        assertEquals(new File(dir, "icon.png"), HtmlProjectIcon.findIconFile(dir));
    }

    @Test
    public void returnsNullWhenNoIconExists() throws Exception {
        File dir = folder.newFolder();
        write(dir, "index.html", "<head><title>x</title></head>");
        assertNull(HtmlProjectIcon.findIconFile(dir));
    }
}
