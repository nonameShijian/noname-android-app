package com.widget.noname.common.manager;

import android.graphics.Typeface;
import android.util.Log;

import java.util.HashMap;

public enum FontManager {
    INSTANCE;

    /**
     * 全局正文字体（行楷）。
     *
     * <p>注意：这里的 key 必须与 {@code MyApplication} 里加载的字体一致。
     * 此前加载的是 xingkai.ttf，却注册成了 "xinwei"，导致名字与实际字体不符。
     * 主界面按钮另有自己的字体（新魏，见 NButton），两者是不同的字形。
     */
    private static final String FONT_DEFAULT = "xingkai";

    private HashMap<String, Typeface> typefaceHashMap = new HashMap<>();

    public static FontManager getInstance() {
        return INSTANCE;
    }

    public void setTypeFace(String key, Typeface typeface) {
        typefaceHashMap.put(key, typeface);
        Log.e("FontManager", String.valueOf(typefaceHashMap));
    }

    public Typeface getTypeface() {
        return getTypeface(FONT_DEFAULT);
    }

    public Typeface getTypeface(String key) {
        return typefaceHashMap.get(key);
    }
}
