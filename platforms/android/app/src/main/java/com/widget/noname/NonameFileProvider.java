package com.widget.noname;

import androidx.core.content.FileProvider;

/**
 * 自定义 FileProvider。
 *
 * <p>{@link androidx.core.content.FileProvider} 在同一个进程里只能实例化一次：
 * 它内部用 {@code ContentProvider} 的静态 authority 映射，一旦进程内已经出现了
 * {@code androidx.core.content.FileProvider}（例如 cordova-plugin-file 的
 * {@code ${applicationId}.cdv.core.file.provider}），后续所有同类的 provider
 * 都会共享那一个实例的 authority，导致：
 *
 * <pre>
 *   SecurityException: The authority com.widget.noname.fileprovider
 *     does not match the one of the contentProvider:
 *     com.widget.noname.cdv.core.file.provider
 * </pre>
 *
 * <p>表现为：主题详情页的视频预览（ExoPlayer 通过 FileProvider 读取私有目录
 * 的 mp4）播放失败，以及分享文件、应用内安装 APK 等所有走 FileProvider 的功能失效。
 *
 * <p>继承出一个独立类后，Android 会把它当作独立的 ContentProvider 类型
 * 注册，不再与 Cordova 的那个冲突。
 */
public class NonameFileProvider extends FileProvider {
}
