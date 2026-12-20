package com.widget.noname.common.util;

import android.content.Context;
import android.content.res.AssetManager;
import android.util.Log;

import java.io.BufferedReader;
import java.io.Closeable;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.List;

public class FileUtil {
    private static final String TAG = "FileUtil";
    private static final int MOD_K = 1024;
    private static final DecimalFormat DECIMAL_FORMAT = new DecimalFormat("0.##");
    private static final String GAME_FOLDER = "game";
    private static final String GAME_FILE = "game.js";
    /** 普通 HTML 项目的入口文件名，checkIfGamePath 用它识别非无名杀项目 */
    private static final String HTML_INDEX_FILE = "index.html";
    /** copyFile 的缓冲大小 */
    private static final int BUFFER_SIZE = 8192;

    public static String getFileSize(File file) {
        long length = FileUtil.folderSize(file);

        // 小于 1 MB 时按 KB 显示。
        //
        // 原来只有 MB / GB 两档，3 KB 的 demo 会被格式化成 "0 MB" ——
        // 看起来像空目录，也看不出到底有没有内容。
        if (length < MOD_K * (long) MOD_K) {
            return (length / MOD_K) + " KB";
        }

        float size = FileUtil.fileSizeToMb(length);

        String suffix = " MB";
        if (size >= MOD_K) {
            size = size / MOD_K;
            suffix = " GB";
        }

        return DECIMAL_FORMAT.format(size) + suffix;
    }

    public static float fileSizeToMb(long size) {

        float result = size * 1f / MOD_K;
        result = result / MOD_K;

        return result;
    }

    public static long folderSize(File directory) {
        long length = 0;

        if ((null != directory) && directory.isDirectory()) {
            File[] files = directory.listFiles();

            if (null != files) {
                for (File file : files) {
                    if (file.isFile())
                        length += file.length();
                    else
                        length += folderSize(file);
                }
            }
        } else if ((null != directory) && directory.isFile()) {
            length = directory.length();
        }

        return length;
    }

//    public static void extractUriToGame(Context context, Uri uri, File root, String folder,
//                                        ExtractListener listener) {
//
//        if (null != context) {
//            boolean is7Zip = uri.getPath().endsWith(".7z");
//            String destPath = root.getPath() + File.separator + folder;
//            String tempPath = root.getPath() + File.separator;
//            String tempName = is7Zip ? "temp.7z" : "temp.zip";
//            ZipFile zipFile = null;
//            File file = null;
//
//            try {
//                file = new File(tempPath + tempName);
//                File destFile = new File(destPath);
//
//                if (!destFile.exists() || !destFile.isDirectory()) {
//                    boolean mkdirs = destFile.mkdirs();
//                    Log.v(TAG, "extractAll, destFile: " + destFile + ", mkdirs: " + mkdirs);
//
//                    if (!mkdirs) {
//                        if (null != listener) {
//                            listener.onExtractError();
//
//                            return;
//                        }
//                    }
//                }
//
//                copyUriToFile(context, uri, tempPath, tempName, listener);
//
//                if (is7Zip) {
//                    final File tempFile = file;
//                    Z7Extractor.extractFile(tempPath + tempName, destPath, new IExtractCallback() {
//                        @Override
//                        public void onStart() {
//
//                        }
//
//                        @Override
//                        public void onGetFileNum(int fileNum) {
//
//                        }
//
//                        @Override
//                        public void onProgress(String name, long size) {
//                            if (null != listener) {
//                                listener.onExtractProgress(50 + 2);
//                            }
//                        }
//
//                        @Override
//                        public void onError(int errorCode, String message) {
//                            if (null != listener) {
//                                listener.onExtractError();
//                            }
//                        }
//
//                        @Override
//                        public void onSucceed() {
//                            boolean delete = tempFile.delete();
//                            String finalDestPath = root.getPath() + File.separator + folder;
//
//                            File tempFolder = new File(destPath);
//                            tempFolder.renameTo(new File(finalDestPath));
//                            Log.v(TAG, "extractUriToGame, file: " + tempFile + ", delete: " + delete);
//
//                            if (null != listener) {
//                                listener.onExtractDone();
//                            }
//                        }
//                    });
//                } else {
//                    zipFile = new ZipFile(file);
//                    zipFile.setRunInThread(true);
//                    ProgressMonitor progressMonitor = zipFile.getProgressMonitor();
//                    zipFile.extractAll(destPath);
//
//                    while (!progressMonitor.getState().equals(ProgressMonitor.State.READY)) {
//                        if (null != listener) {
//                            listener.onExtractProgress(50 + (progressMonitor.getPercentDone() / 2));
//                        }
//
//                        Thread.sleep(100);
//                    }
//
//                    if (progressMonitor.getResult().equals(ProgressMonitor.Result.SUCCESS)) {
//                        if (null != listener) {
//                            listener.onExtractDone();
//                        }
//                    } else if (progressMonitor.getResult().equals(ProgressMonitor.Result.ERROR)) {
//                        if (null != listener) {
//                            listener.onExtractError();
//                        }
//                    } else if (progressMonitor.getResult().equals(ProgressMonitor.Result.CANCELLED)) {
//                        if (null != listener) {
//                            listener.onExtractCancel();
//                        }
//                    }
//
//                    boolean delete = file.delete();
//                    String finalDestPath = root.getPath() + File.separator + folder;
//
//                    File tempFolder = new File(destPath);
//                    tempFolder.renameTo(new File(finalDestPath));
//                    Log.v(TAG, "extractUriToGame, file: " + file + ", delete: " + delete);
//                }
//
//            } catch (Exception e) {
//                if (null != listener) {
//                    listener.onExtractError();
//                }
//
//                if (null != file) {
//                    boolean delete = file.delete();
//                    Log.v(TAG, "extractUriToGame, failed, file: " + file + ", delete: " + delete);
//                }
//
//                e.printStackTrace();
//            } finally {
//                safeClose(zipFile);
//
//                if (null != listener) {
//                    listener.onExtractSaved(destPath);
//                }
//            }
//        }
//    }
//
//    public static void extractAssetToGame(Context context, String assetName, File root, String folder,
//                                          ExtractListener listener) {
//
//        if (null != context) {
//            String destPath = root.getPath() + File.separator + folder;
//            String tempPath = root.getPath() + File.separator;
//            String tempName = "temp.zip";
//            ZipFile zipFile = null;
//            File file = null;
//
//            try {
//                file = new File(tempPath + tempName);
//                File destFile = new File(destPath);
//
//                if (!destFile.exists() || !destFile.isDirectory()) {
//                    boolean mkdirs = destFile.mkdirs();
//                    Log.v(TAG, "extractAll, destFile: " + destFile + ", mkdirs: " + mkdirs);
//
//                    if (!mkdirs) {
//                        if (null != listener) {
//                            listener.onExtractError();
//
//                            return;
//                        }
//                    }
//                }
//
//                copyAssetToFile(context, assetName, tempPath, tempName, listener);
//
//                zipFile = new ZipFile(file);
//                zipFile.setRunInThread(true);
//                ProgressMonitor progressMonitor = zipFile.getProgressMonitor();
//                zipFile.extractAll(destPath);
//
//                while (!progressMonitor.getState().equals(ProgressMonitor.State.READY)) {
//                    if (null != listener) {
//                        listener.onExtractProgress(50 + (progressMonitor.getPercentDone() / 2));
//                    }
//
//                    Thread.sleep(100);
//                }
//
//                if (progressMonitor.getResult().equals(ProgressMonitor.Result.SUCCESS)) {
//                    if (null != listener) {
//                        listener.onExtractDone();
//                    }
//                } else if (progressMonitor.getResult().equals(ProgressMonitor.Result.ERROR)) {
//                    if (null != listener) {
//                        listener.onExtractError();
//                    }
//                } else if (progressMonitor.getResult().equals(ProgressMonitor.Result.CANCELLED)) {
//                    if (null != listener) {
//                        listener.onExtractCancel();
//                    }
//                }
//
//                boolean delete = file.delete();
//
//                String finalDestPath = root.getPath() + File.separator + folder;
//
//                File tempFolder = new File(destPath);
//                tempFolder.renameTo(new File(finalDestPath));
//
//                Log.v(TAG, "extractUriToGame, file: " + file + ", delete: " + delete);
//            } catch (Exception e) {
//                if (null != listener) {
//                    listener.onExtractError();
//                }
//
//                if (null != file) {
//                    boolean delete = file.delete();
//                    Log.v(TAG, "extractUriToGame, failed, file: " + file + ", delete: " + delete);
//                }
//
//                e.printStackTrace();
//            } finally {
//                safeClose(zipFile);
//
//                if (null != listener) {
//                    listener.onExtractSaved(destPath);
//                }
//            }
//        }
//    }
//
//    public static void copyUriToFile(Context context, Uri uri, String destPath, String destName,
//                                     ExtractListener listener) throws IOException {
//
//        String outFileName = destPath + destName;
//        File dir = new File(destPath);
//        File dbf = new File(outFileName);
//
//        if (!dir.exists()) {
//            boolean ret = dir.mkdirs();
//            Log.v(TAG, "copyUriToFile, mkdir: " + ret + ", dir: " + dir);
//        }
//
//        if (dbf.exists()) {
//            boolean ret = dbf.delete();
//            Log.v(TAG, "copyUriToFile, delete: " + ret + ", file: " + dbf);
//        }
//
//        OutputStream os = new FileOutputStream(outFileName);
//        InputStream is = context.getContentResolver().openInputStream(uri);
//        int available = is.available();
//
//        byte[] buffer = new byte[1024];
//        int length;
//        float copyLength = 0;
//        long lastTime = SystemClock.uptimeMillis();
//        long curTIme = 0;
//
//        while ((length = is.read(buffer)) > 0) {
//            os.write(buffer, 0, length);
//            copyLength += length;
//            curTIme = SystemClock.uptimeMillis();
//
//            if (curTIme - lastTime > 200) {
//                lastTime = curTIme;
//
//                if (null != listener) {
//                    listener.onExtractProgress((int) ((copyLength / available) * 50));
//                }
//            }
//        }
//
//        os.flush();
//        safeClose(os, is);
//    }
//
//    public static void copyAssetToFile(Context context, String assetName, String destPath, String destName,
//                                       ExtractListener listener) throws IOException {
//
//        String outFileName = destPath + destName;
//        File dir = new File(destPath);
//        File dbf = new File(outFileName);
//
//        if (!dir.exists()) {
//            boolean ret = dir.mkdirs();
//            Log.v(TAG, "copyUriToFile, mkdir: " + ret + ", dir: " + dir);
//        }
//
//        if (dbf.exists()) {
//            boolean ret = dbf.delete();
//            Log.v(TAG, "copyUriToFile, delete: " + ret + ", file: " + dbf);
//        }
//
//        OutputStream os = new FileOutputStream(outFileName);
//        InputStream is = context.getAssets().open(assetName);
//        int available = is.available();
//
//        byte[] buffer = new byte[1024];
//        int length;
//        float copyLength = 0;
//        long lastTime = SystemClock.uptimeMillis();
//        long curTIme = 0;
//
//        while ((length = is.read(buffer)) > 0) {
//            os.write(buffer, 0, length);
//            copyLength += length;
//            curTIme = SystemClock.uptimeMillis();
//
//            if (curTIme - lastTime > 200) {
//                lastTime = curTIme;
//
//                if (null != listener) {
//                    listener.onExtractProgress((int) ((copyLength / available) * 50));
//                }
//            }
//        }
//
//        os.flush();
//        safeClose(os, is);
//    }

    private static void safeClose(Closeable... closeables) {
        if (null != closeables) {
            for (Closeable cl : closeables) {
                try {
                    if (null != cl) {
                        cl.close();
                    }
                } catch (IOException e) {
                    e.printStackTrace();
                }
            }
        }
    }

//    private static final String DO_NOT_DEL_PATH = "files";
//    private static final String CACHE_CODE_PATH = "code_cache";
//
//    public static void backupWebContentToPath(Context context, String curPath, String toPath) {
//
//        if (null != context) {
//            MyApplication.getThreadPool().execute(() -> {
//                try {
//                    File root = context.getFilesDir().getParentFile();
//
//                    if (root != null) {
//                        String[] files = new String[]{
//                                "app_database",
//                                "app_textures",
//                                "app_webview",
//                                "cache",
//                                "shared_prefs"
//                        };
//
//                        String rootPath = root.getPath() + File.separator;
//                        String backPath = curPath + "/backup/";
//                        String restorePath = toPath + "/backup/";
//
//                        // 1.backup
//                        for (String file : files) {
//                            copy(rootPath + file + File.separator,
//                                    backPath + file + File.separator);
//                        }
//
//                        // 2.restore
//                        File restoreFile = new File(restorePath);
//
//                        if (restoreFile.exists() && restoreFile.isDirectory()) {
//                            for (String file : files) {
//                                String from = restorePath + file + File.separator;
//                                String to = rootPath + file + File.separator;
//                                File del = new File(to);
//                                del.delete();
//                                copy(from, to);
//                            }
//                        }
//
//                        MsgVersionControl msg = new MsgVersionControl();
//                        msg.setMsgType(MsgVersionControl.MSG_TYPE_CHANGE_ASSET_FINISH);
//                        EventBus.getDefault().post(msg);
//                    }
//                } catch (Exception e) {
//                    e.printStackTrace();
//                }
//            });
//        }
//    }

    public static void copyFileUsingFileChannels(String source, String dest) {
        try (FileChannel inputChannel = new FileInputStream(source).getChannel();
             FileChannel outputChannel = new FileOutputStream(dest).getChannel()) {
            outputChannel.transferFrom(inputChannel, 0, inputChannel.size());
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    public static void copy(String fromFile, String toFile) {
        File[] currentFiles;
        File root = new File(fromFile);

        if (!root.exists()) {
            return;
        }

        currentFiles = root.listFiles();

        File targetDir = new File(toFile);
        if (!targetDir.exists()) {
            targetDir.mkdirs();
        }

        if (null != currentFiles) {
            for (File currentFile : currentFiles) {
                if (currentFile.isDirectory()) {
                    copy(currentFile.getPath() + "/", toFile + currentFile.getName() + "/");
                } else {
                    copyFileUsingFileChannels(currentFile.getPath(), toFile + currentFile.getName());
                }
            }
        }
    }

    public static boolean isAssetFileExist(Context context, String url) {
        try {
            AssetManager assets = context.getAssets();
            String[] list = assets.list("");
            for (String file : list) {
                if (file.equals(url)) {
                    return true;
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }

        return false;
    }

    /**
     * 判断某个目录是不是一个可导入的游戏项目。
     *
     * <p>支持两种结构：
     * <ol>
     *   <li>无名杀项目：{@code <dir>/game/game.js}</li>
     *   <li>普通 HTML 项目：{@code <dir>/index.html}</li>
     * </ol>
     *
     * <p>注意第二种是后加的：早期版本只识别 game/game.js，
     * 导致导入的 HTML 项目在版本管理的扫描列表里看不到。
     */
    public static boolean checkIfGamePath(File file) {
        if (null == file || !file.exists() || !file.isDirectory()) {
            return false;
        }

        // 无名杀项目：game 目录下有 game.js
        File[] gameFolders = file.listFiles(dir -> dir.isDirectory() && GAME_FOLDER.equals(dir.getName()));

        if (null != gameFolders && gameFolders.length == 1) {
            File gameFolder = gameFolders[0];
            File[] gameJs = gameFolder.listFiles(f -> f.isFile() && GAME_FILE.equals(f.getName()));

            if (null != gameJs && gameJs.length > 0) {
                return true;
            }
        }

        // 普通 HTML 项目：根目录下有 index.html
        File[] htmlFiles = file.listFiles(f -> f.isFile() && HTML_INDEX_FILE.equals(f.getName()));
        return (null != htmlFiles) && (htmlFiles.length > 0);
    }

    public static List<File> findGameInPath(File root) {
        ArrayList<File> list = new ArrayList<>();

        if (FileUtil.checkIfGamePath(root)) {
            list.add(root);
        }

        if (null != root) {
            File[] files = root.listFiles();

            if (null != files) {
                for (File file : files) {
                    if (FileUtil.checkIfGamePath(file)) {
                        list.add(file);
                    } else {
                        list.addAll(findGameInPath(file));
                    }
                }
            }
        }

        return list;
    }

    /**
     * 递归删除文件或目录。
     *
     * <p>原实现直接 {@code file.listFiles().length}，目录为空或不可读时会抛 NPE，
     * 被外层 catch 吞掉后只是返回 false，调用方看不出真正原因。
     * 这里改成先判空，空目录也能正常删除自身。
     */
    public static boolean deleteFolderRecursively(File file) {
        if (null == file || !file.exists()) {
            return false;
        }

        if (file.isDirectory()) {
            File[] children = file.listFiles();

            if (null != children) {
                for (File child : children) {
                    // 继续删，单个子项失败不影响其它项
                    deleteFolderRecursively(child);
                }
            }
        }

        return file.delete();
    }

    /**
     * 把 assets 下的整个目录复制到指定路径。
     */
    public static boolean copyAssetFolder(AssetManager assetManager, String fromAssetPath, String toPath) {
        try {
            String[] files = assetManager.list(fromAssetPath);

            if (null == files || files.length == 0) {
                // assets 不是目录，按单文件处理
                return copyAsset(assetManager, fromAssetPath, toPath);
            }

            File target = new File(toPath);
            if (!target.exists() && !target.mkdirs()) {
                Log.e(TAG, "copyAssetFolder: 无法创建目录 " + toPath);
                return false;
            }

            boolean res = true;
            for (String file : files) {
                res &= copyAssetFolder(assetManager, fromAssetPath + "/" + file, toPath + "/" + file);
            }
            return res;
        } catch (Exception e) {
            Log.e(TAG, "copyAssetFolder 失败: " + fromAssetPath + " -> " + toPath, e);
            return false;
        }
    }

    /**
     * 把 assets 下的单个文件复制到指定路径。
     */
    public static boolean copyAsset(AssetManager assetManager, String fromAssetPath, String toPath) {
        InputStream in = null;
        OutputStream out = null;

        try {
            in = assetManager.open(fromAssetPath);
            File target = new File(toPath);

            File parent = target.getParentFile();
            if (null != parent && !parent.exists() && !parent.mkdirs()) {
                Log.e(TAG, "copyAsset: 无法创建目录 " + parent.getAbsolutePath());
                return false;
            }

            out = new FileOutputStream(target);
            copyFile(in, out);
            return true;
        } catch (Exception e) {
            Log.e(TAG, "copyAsset 失败: " + fromAssetPath + " -> " + toPath, e);
            return false;
        } finally {
            safeClose(in, out);
        }
    }

    /**
     * 把输入流的内容原样写到输出流。不做 close，由调用方负责。
     */
    public static void copyFile(InputStream in, OutputStream out) throws IOException {
        byte[] buffer = new byte[BUFFER_SIZE];
        int read;

        while ((read = in.read(buffer)) != -1) {
            out.write(buffer, 0, read);
        }

        out.flush();
    }

    /**
     * 读取文本文件为字符串（UTF-8）。
     *
     * <p>文件不存在时抛 IOException 而不是返回空串，
     * 让调用方能区分「读失败」和「内容为空」。
     */
    public static String readFileToString(File file) throws IOException {
        if (null == file || !file.exists()) {
            throw new IOException("File does not exist: " + (null != file ? file.getAbsolutePath() : "null"));
        }

        StringBuilder content = new StringBuilder();
        BufferedReader reader = null;

        try {
            reader = new BufferedReader(new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8));

            String line;
            boolean first = true;
            while ((line = reader.readLine()) != null) {
                if (!first) {
                    content.append('\n');
                }
                content.append(line);
                first = false;
            }

            return content.toString();
        } finally {
            safeClose(reader);
        }
    }
}
