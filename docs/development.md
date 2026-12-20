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
```

测试通过模拟 Android 接口和本地文件请求验证空书架、旧版数据迁移、标签检索、封面回退、折叠重排、双向翻页、书签恢复和更新交互。测试书籍只存在于测试进程中。设置 `SHOTS` 环境变量可以指定截图输出目录。

首页图片来自开发分支的模拟窗口。真机测试需另外覆盖系统折痕位置、PDF 渲染、书源登录与下载、断网重启和系统安装确认。

## 代码结构

| 路径 | 职责 |
| --- | --- |
| [app.js](../app/src/main/assets/app.js) | 书架、搜索、分类和设置 |
| [read.js](../app/src/main/assets/read.js) | 分页、翻页方向、书签和阅读位置 |
| [MainActivity.java](../app/src/main/java/io/foldreader/MainActivity.java) | 本地阅读器、文件选择器及折叠状态 |
| [SourceActivity.java](../app/src/main/java/io/foldreader/SourceActivity.java) | 独立的书源 WebView 和下载确认 |
| [Books.java](../app/src/main/java/io/foldreader/Books.java) | 文件导入、格式识别、内容提取和去重 |
| [Covers.java](../app/src/main/java/io/foldreader/Covers.java) | 封面提取、缩放与缓存 |

## 发布与更新

`./gradlew assembleRelease` 生成未签名的 APK。使用 Android Studio 或 `apksigner` 签名，签名密钥与口令应保存在仓库外。升级包必须沿用包名与签名，并递增 `versionCode`。

[版本检查](../app/src/main/java/io/foldreader/Releases.java)匿名读取 GitHub 最新正式版，要求仓库支持公开访问。标签格式为 `vX.Y.Z`，附件名为 `FoldReader-X.Y.Z.apk`。下载时校验文件大小和 GitHub 提供的 SHA-256。[安装流程](../app/src/main/java/io/foldreader/Updates.java)核对包名、版本名、版本代码和签名后，再调用系统安装器。
