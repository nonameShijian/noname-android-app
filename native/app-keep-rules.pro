# ============================================================================
# keep 规则：R8 开启后会「静默失效」的反射点
#
# 背景：本项目的 release 构建当前 minifyEnabled=false，所以下面这些问题
# 现在都还没暴露出来。一旦按 FUTURE.md 第七项开启 R8，凡是「按类名/按字段名
# 反射」的地方都会在运行时失败，而编译期完全没有提示 —— 表现为启动后黑屏、
# 功能页打不开、游戏资源加载不了这类难查的问题。
#
# 所以这里先把规则写全，等真正开启 R8 时直接生效。
#
# 规则按「反射点 → 后果」组织，每条都标注了源码位置，方便以后核对。
#
# 注意：本文件由 app 模块通过 proguardFiles 引用（见 app-build-extras.gradle），
# 不需要在每个 library 模块里重复配置。
# ============================================================================

# ---------------------------------------------------------------------------
# 1. 功能模块（最危险的一处）
# ---------------------------------------------------------------------------
# 反射点：FunctionManager.newInstance()
#   Class.forName("com.widget.noname.function." + path)
#   cls.getConstructor(Context.class).newInstance(context)
# 来源：FunctionKey 里的常量（FunctionGameShell / FunctionImport / ...）
#
# 不 keep 的后果：所有功能页打不开，而且是在启动时集中失败 ——
# 用户看到的是「打开应用就黑屏」。
#
# 反射是按完整类名 + 无参反射构造器走的，所以必须 keep 类名与构造器。
-keep class com.widget.noname.function.FunctionGameShell { <init>(android.content.Context); }
-keep class com.widget.noname.function.FunctionImport { <init>(android.content.Context); }
-keep class com.widget.noname.function.FunctionVersion { <init>(android.content.Context); }
-keep class com.widget.noname.function.FunctionServer { <init>(android.content.Context); }
-keep class com.widget.noname.function.FunctionTheme { <init>(android.content.Context); }
-keep class com.widget.noname.function.FunctionSettings { <init>(android.content.Context); }

# 兜底：以后新增功能模块时，上面那条按类名的规则就要再补一行。
# 如果不想每次手动维护，可以改成下面这条（代价是功能模块整体不混淆）：
#-keep class com.widget.noname.function.Function* extends com.widget.noname.common.function.BaseFunction { *; }

# ---------------------------------------------------------------------------
# 2. DialogX 对话框样式
# ---------------------------------------------------------------------------
# 反射点：DialogThemeResolver.applyPresetStyle()
#   Class.forName(Settings.getDialogTheme()).getMethod("style").invoke(null)
# 类名来自设置里存的字符串：
#   com.kongzue.dialogx.style.MaterialStyle / MIUIStyle / IOSStyle / KongzueStyle
#
# 不 keep 的后果：对话框样式静默回退到 MaterialStyle（有 try/catch，
# 不会崩，但用户选的样式全部失效）。
-keep class com.kongzue.dialogx.style.** { *; }
-keep class com.kongzue.dialogx.interfaces.DialogXStyle { *; }

# DialogThemeResolver 自己的 applyPresetStyle 里也写了类名常量，一并保住
-keep class com.widget.noname.theme.DialogThemeResolver { *; }
-keep class com.widget.noname.theme.DialogStyleProxy { *; }

# ---------------------------------------------------------------------------
# 3. WebView 资源加载器
# ---------------------------------------------------------------------------
# 反射点：Settings（第 182 行附近）
#   Class.forName("org.apache.cordova.webviewfilesystemloader.WebViewFileSystemLoader")
#   clazz.getMethod("setLoadAssets", boolean.class)
# 以及 native-lib 里对 setPrefix / setLoadAssets 的反射调用。
#
# 不 keep 的后果：游戏页面加载不了资源（本地文件走的正是这个 loader），
# 表现为进游戏后白屏 / 素材全丢。
-keep class org.apache.cordova.webviewfilesystemloader.** { *; }
-keepclassmembers class org.apache.cordova.webviewfilesystemloader.WebViewFileSystemLoader {
    public void setPrefix(java.lang.String);
    public void setLoadAssets(boolean);
}

# ---------------------------------------------------------------------------
# 4. 设置页 PreferenceFragmentCompat 的 RecyclerView 字段
# ---------------------------------------------------------------------------
# 反射点：ThemePreferenceLayouts.findRecyclerView()
#   PreferenceFragmentCompat.getDeclaredField("mList")
#
# 不 keep 的后果：设置页的条目文字颜色不跟随主题（有 fallback，不会崩，
# 但页面背景和文字色会不一致）。
-keepclassmembers class androidx.preference.PreferenceFragmentCompat {
    private * mList;
}

# ---------------------------------------------------------------------------
# 5. 主题资源加载（备用路径）
# ---------------------------------------------------------------------------
# 反射点：ExternalResourceLoader
#   AssetManager.class.getMethod("addAssetPath", String.class)
# 这是系统 API，R8 动不了它；这里保住自己的类，防止 R8 把整类删掉
# （目前没有任何调用方，属于「未来可能启用」的路径）。
-keep class com.widget.noname.theme.ExternalResourceLoader { *; }

# ---------------------------------------------------------------------------
# 6. 其他已知反射点（来自 FUTURE.md 第七项的实测清单）
# ---------------------------------------------------------------------------
# FunctionImport 通过反射改 DialogX 内部字段 textView
#   TabLayout.TabView.class.getDeclaredField("textView")
# 不 keep 的后果：导入页 Tab 显示异常
-keepclassmembers class com.google.android.material.tabs.TabLayout$TabView {
    * textView;
}

# Cordova 插件：PluginManager 按类名实例化
-keep class * extends org.apache.cordova.CordovaPlugin { *; }
-keep public class * extends org.apache.cordova.CordovaPlugin {
    public java.lang.String getServiceName();
}

# ---------------------------------------------------------------------------
# 7. WebView 的 JS 桥
# ---------------------------------------------------------------------------
# addJavascriptInterface 注入的对象，方法名靠 @JavascriptInterface 注解 +
# 字符串调用，混淆方法名会让网页侧调不到。
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.widget.noname.function.functionlibrary.bridge.** { *; }
-keep class com.widget.noname.common.manager.WebViewManager { *; }

# ---------------------------------------------------------------------------
# 8. 主题系统的数据类
# ---------------------------------------------------------------------------
# 这些类通过 fastjson 的反射反序列化 / 序列化（例如 ThemeSpec 读 manifest），
# 字段名即 JSON 键名，混淆后会读不到数据。
-keep class com.widget.noname.theme.ThemeSpec { *; }
-keep class com.widget.noname.theme.ThemeSpec$* { *; }
-keep class com.widget.noname.theme.DialogThemeConfig { *; }
-keep class com.widget.noname.theme.ThemeResolver { *; }
-keep class com.widget.noname.theme.ThemeResolver$Style { *; }

# fastjson 的泛型信息在混淆后容易丢失
-keepattributes Signature
-keepattributes *Annotation*
-keepattributes InnerClasses
