# 在模拟器上验证「压缩包导入」的正确步骤

> 记录原因：曾两次用想当然的方式测试导入，连续撞上 `EACCES` 与
> `requires ACTION_OPEN_DOCUMENT`，误判为应用缺陷，浪费多轮排查。
> 这份文档记录经过验证可行的步骤，下次直接照做。

---

## 关键认知：必须走 Android 的 URI 授权机制

应用的导入入口是 `LaunchActivity` 接收 `Intent.ACTION_VIEW`，
再通过 `DecompressHelper` 解压。它**只能读取通过授权拿到的 URI**：

| 方式 | 结果 | 原因 |
|---|---|---|
| `file:///sdcard/xxx.zip` | ❌ `EACCES (Permission denied)` | 应用无存储权限，Android 10+ 分区存储也不允许直接读 |
| `content://...` 无 flag | ❌ `requires ACTION_OPEN_DOCUMENT or related APIs` | 未授予临时读权限 |
| `content://...` + `--grant-read-uri-permission` | ✅ 可读取 | 拿到临时授权 |

**真实场景**：用户从文件管理器点击压缩包时，系统会自动带上
`FLAG_GRANT_READ_URI_PERMISSION`，所以真实使用不会遇到这些问题。
**测试时必须手动模拟这个授权。**

---

## 正确步骤

### 1. 构造测试压缩包

最小 HTML 项目只需要 `index.html`。注意 zip 内**不要有外层目录**
（`CreateFromDirectory(dir, zip, level, includeBaseDirectory: false)`）。

```powershell
$test = "$root\_test_html_project"
New-Item -ItemType Directory "$test\css","$test\js" -Force
# ...写入 index.html / css/style.css / js/main.js...
Add-Type -AssemblyName System.IO.Compression.FileSystem
[System.IO.Compression.ZipFile]::CreateFromDirectory(
    $test, $zip, [System.IO.Compression.CompressionLevel]::Optimal, $false)
```

### 2. 推送到设备可被 DocumentsProvider 看到的位置

```powershell
adb push _test_project.zip /sdcard/Download/_test_project.zip
```

> 必须放到 `/sdcard/Download` 这类被 `ExternalStorageProvider` 索引进来的目录，
> 否则构造出的 `content://` URI 打不开。

### 3. 用 content:// + 授权 flag 触发（关键）

```powershell
$uri = "content://com.android.externalstorage.documents/document/primary%3ADownload%2F_test_project.zip"

adb shell am start -a android.intent.action.VIEW `
    -d $uri -t "application/zip" `
    --grant-read-uri-permission `
    -n com.widget.noname/.LaunchActivity
```

**三个要点：**

1. `content://com.android.externalstorage.documents/document/...` —
   用系统 ExternalStorageProvider，路径要 URL 编码（`/` → `%2F`，`:` → `%3A`）
2. `-t application/zip` — 必须带 mime，否则匹配不到 intent-filter
3. `--grant-read-uri-permission` — **少了这个就一定失败**

### 4. 确认 intent 已送达

如果应用已经在前台，会输出：

```
Warning: Activity not started, intent has been delivered to currently running top-most instance.
```

这是**正常的**，不是错误。看日志确认：

```powershell
adb logcat -d | Select-String 'DecompressHelper|识别到文件|导入'
```

### 5. 走完 UI 流程（三个必须处理的弹窗）

| 顺序 | 弹窗 | 处理 |
|---|---|---|
| 1 | 教程弹窗（首次） | 循环点击 `text="确定"` 直到消失 |
| 2 | **密码输入对话框** | `setCancelable(false)`，**必须点「确定」**（留空即可，密码是可选的） |
| 3 | 「新建本体目录」 | `input text <名称>` → 收起键盘(`KEYCODE_BACK`) → 点「确定」 |

第 2 步最容易卡住：不点确定，流程不会继续，且日志不会有新输出。

### 6. 成功的标志

日志依次出现：

```
识别到文件: xxx.zip
zip4j 已加载的导入配置: [...]
正在创建临时文件...
正在搜索并修复文件名乱码...
无文件名乱码
压缩包类型: HTML项目包        ← 类型识别正确
开始导入...
正在解压...
正在删除临时文件...
临时文件删除成功
导入成功                      ← 期望结果
```

最后弹出「需要重启才能生效」，属正常提示。

---

## 常见误判（我都犯过）

| 误判 | 事实 |
|---|---|
| 把 `EACCES` 当成应用的 bug | 是我用了 `file://`，应用本来就没有该权限 |
| 把 `requires ACTION_OPEN_DOCUMENT` 当成 bug | 是我漏了 `--grant-read-uri-permission` |
| 以为可以给应用授予 `READ_EXTERNAL_STORAGE` 绕过 | Android 13+ 该权限已失效；`appops MANAGE_EXTERNAL_STORAGE` 也不改变 provider 授权语义 |
| 点「确定」没反应就以为卡死 | 输入框聚焦时拦截点击，需要先 `KEYCODE_BACK` 收起键盘 |

---

## 为什么这次要写下来

同一类错误（凭想象构造测试步骤，然后把自己的操作失误解读成应用缺陷）
已经出现两次。检验标准应当是：**如果测试手法和真实用户路径不一致，
先怀疑测试手法。**
