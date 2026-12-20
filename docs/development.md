# 折页开发指南

[返回项目首页](../README.md)

## 本地构建

使用 JDK 17 或 21、Android SDK 35 和 Build Tools 35.0.0。仓库包含 Gradle Wrapper。在项目根目录运行以下命令。

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug
```

调试包位于 `app/build/outputs/apk/debug/app-debug.apk`。正式版与调试版使用同一包名。签名不同时无法覆盖安装，建议用独立的测试设备或模拟器。

## 界面测试

安装 Node.js、Playwright 和 Chromium。将 `CHROME` 指向本机浏览器可执行文件。

```sh
npm install --no-save --package-lock=false playwright
CHROME=/usr/bin/chromium node tests/ui.cjs
CHROME=/usr/bin/chromium node tests/signin.cjs
```

测试通过模拟 Android 接口和本地文件请求验证空书架、旧版数据迁移、标签检索、封面回退、折叠重排、双向翻页、书签恢复和更新交互。测试书籍只存在于测试进程中。设置 `SHOTS` 环境变量可以指定截图输出目录。

首页图片来自模拟窗口。真机测试需另外覆盖系统折痕位置、PDF 渲染、书源登录与下载、断网重启和系统安装确认。

## 代码结构

| 路径 | 职责 |
| --- | --- |
| [app.js](../app/src/main/assets/app.js) | 书架、搜索、分类和设置 |
| [read.js](../app/src/main/assets/read.js) | 分页、翻页方向、书签和阅读位置 |
| [MainActivity.java](../app/src/main/java/io/foldreader/MainActivity.java) | 本地阅读器、文件选择器及折叠状态 |
| [SourceActivity.java](../app/src/main/java/io/foldreader/SourceActivity.java) | 独立的书源 WebView 和下载确认 |
| [Books.java](../app/src/main/java/io/foldreader/Books.java) | 文件导入、格式识别、内容提取和去重 |
| [Covers.java](../app/src/main/java/io/foldreader/Covers.java) | 封面提取、缩放与缓存 |

## 书源入口

[SourceLinks](../app/src/main/java/io/foldreader/SourceLinks.java) 内置 `z-lib.sk`、`z-lib.fm` 和 `z-lib.ps`。打开首页、登录或搜索时，优先尝试上次成功且仍在候选列表中的入口。每个入口的初始加载限时 12 秒。主页面连接失败、超时、路径失效、服务端错误或页面无法识别时，按原操作切换入口。全部不可用时显示重试按钮。账号权限、验证码和请求限流交由当前站点处理。登录提交和下载不参与重试。

[SourceDirectory](../app/src/main/java/io/foldreader/SourceDirectory.java) 在打开书源时异步更新候选列表，每 24 小时检查一次。候选耗尽可提前刷新，两次尝试至少相隔 15 分钟。先读取 `go-to-library.sk` 的 `#useful_link_tab` 目录，读取失败再尝试仓库主分支的 [source-hosts.txt](../config/source-hosts.txt)。后者需要支持匿名读取。目录布局、站点验证或网络限制可能影响获取。最后一次有效列表最多缓存 14 天。

维护备用列表时，每行写一个已核实的域名，最多六个。仅接受 `z-lib` 或 `z-library` 加一段由 2 至 12 个小写字母组成的顶级域名的形式。目录只提供候选入口，不能授予密码使用权限。

## 登录与隐私

- 仅网页登录时，应用使用系统 WebView 会话。旧版网页里输入过的密码无法导入。
- 显式选择「记住并登录」后，[SourceAccount](../app/src/main/java/io/foldreader/SourceAccount.java) 用 Android Keystore 的 AES-GCM 密钥加密邮箱和密码。应用关闭备份，清除登录时删除本机凭据和会话。
- [SourceSignIn](../app/src/main/java/io/foldreader/SourceSignIn.java) 仅在匹配的 HTTPS 登录页尝试一次同源表单提交。首次确认列出的内置域名可自动登录。新域名按完整主机名单独确认，有效期 14 天。验证码、二次验证或无法识别的表单需在网页中完成。
- 离线测试使用模拟表单与虚构账号，覆盖域名切换、跨站提交拦截与验证码。真实域名可用性、页面结构及 Android 密钥库行为需在设备上验证。

## 发布与更新

`./gradlew assembleRelease` 生成未签名的 APK。使用 Android Studio 或 `apksigner` 签名，签名密钥与口令应保存在仓库外。升级包必须沿用包名与签名，并递增 `versionCode`。

[版本检查](../app/src/main/java/io/foldreader/Releases.java)通过公开的 `/releases/latest` 跳转获取最新正式版，标签格式为 `vX.Y.Z`。发布前使用 `sha256sum FoldReader-X.Y.Z.apk > FoldReader-X.Y.Z.apk.sha256` 生成校验文件，将两个附件一起上传。客户端下载时限制文件大小并校验 SHA-256。[安装流程](../app/src/main/java/io/foldreader/Updates.java)核对包名、版本名、版本代码和签名后，再调用系统安装器。
