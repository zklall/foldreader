# foldreader · 折页

面向 Android 手机和折叠屏的本地阅读器。使用 Java、Jetpack WindowManager 和 Android System WebView。支持 Android 8.0 及以上，建议更新系统 WebView 后使用。

<img src="docs/shelf.png" width="30%" alt="手机书架"> <img src="docs/fold.png" width="64%" alt="展开双页阅读">

<img src="docs/source.png" width="30%" alt="书源和分类搜索"> <img src="docs/edit.png" width="30%" alt="书籍管理"> <img src="docs/list.png" width="30%" alt="列表书架">

上图为 Chromium 模拟窗口截图。真实设备的字体、系统边距与折痕位置会有差异。

## 使用

1. 首次打开可直接阅读三本内置古文、诗歌选集。点书架右上角的加号，从系统文件选择器导入 EPUB、TXT 或 PDF。
2. 在「书源」输入自己确认过的 Z-Library HTTPS 域名。点「登录」或「打开」，在站点页面登录。留意顶部显示的实际域名，遇到可疑跳转请关闭。不要把密码、Cookie、个人链接放进代码或问题报告。
3. 从站点首页查找书籍，或在书源页搜索框输入关键词后点箭头，也可以点分类图标搜索。快捷搜索使用站点常见的 `/s/关键词` 路径。站点规则可能更改，遇到错误请从首页搜索。
4. 在站点选择有权下载的 EPUB、PDF 或 TXT。收到 HTTPS 文件下载请求后，应用会显示来源与文件名。确认后保留下载页面，等待书籍加入本地书架。站点登录限制和下载额度仍然适用。若站点使用 Blob、一次性链接或限制内嵌浏览器，可将已有文件从系统文件选择器导入。
5. 书架按科幻、侦探小说、严肃文学等文学类别筛选。点书架旁的筛选图标展开所有分类。点书籍旁的「…」展开书源标签或分类，点原始标签可查找同标签书籍。支持多选分类和自定义标签。搜索框可检索书名、作者、分类和标签，输入 `#旅行` 只搜标签。书签页汇总全书架的书签。
6. 点按两侧或滑动翻页，点中间隐藏工具栏。点左下角跳转章节或拖动进度，右上角保存书签，Aa 调整字号和主题。双指缩放 PDF。宽度达到 620 CSS 像素时自动双页。系统报告竖向折痕且可用宽度足够时避开铰链，横向半折时使用上半屏。

## 双页与书源标签

- 默认从左到右。展开后先读左页，再读右页，向左滑或点右侧翻到下一组。点 Aa → 翻页方向，可单独为每本书切换到从右到左，翻页方向随之切换。不会把正文镜像或改为竖排。书签仍以文字位置或 PDF 页为准。EPUB 和 TXT 的页码按排版计算，长书分段计页，百分比表示整本进度。
- 从详情页下载时，应用尝试读取当前页面的分类、标签和 Book 结构化数据。确认框显示识别到的前几个标签。直接从搜索结果下载或站点改版时，可能无法获取标签。不会为补标签自动联网查询书架中的旧书。重新下载同一文件可更新书源标签，保留用户的手动分类和进度。
- 自动分类先匹配书源标签，再尝试 EPUB 主题和手动标签。未识别时列入「未分类」。映射使用中英文关键词，允许一本书属于多个类别。可用「自动分类」取消手动覆盖。原始标签始终保留，支持精确到标签字段的搜索。

<img src="docs/settings.png" width="62%" alt="阅读方向设置"> <img src="docs/categories.png" width="30%" alt="文学分类">

## 书籍封面

书架、列表、继续阅读和书签共用同一张封面，保持原始比例。下载确认后优先尝试当前书籍详情页提供的 HTTPS 图片。直接从结果页下载时，只有能按编号匹配书籍才使用该条结果的封面。图片请求不附带账号 Cookie，需额外认证的图片可能无法读取。

应用只在本地保存处理后的封面图片，不保存远端封面链接。没有可用书源图时，会从 EPUB 2 / 3 的封面声明、封面页或常见封面文件名中查找图片，最后才用国风封面。旧版导入的 EPUB 可在首次显示时自动读取本地原件。旧版没有记录书源封面，重复下载同一文件可以补图并保留原进度。不会把 PDF 第一页或普通插图强行当作封面。

## 检查更新

<img src="docs/updates.png" width="30%" alt="首次授权"> <img src="docs/updateLatest.png" width="30%" alt="检查更新">

第一次从 [GitHub Releases](https://github.com/zklall/foldreader/releases/latest) 的 Assets 下载 APK，直接覆盖安装。仓库为私有，浏览器需要先登录有权限的 GitHub 账号。请勿卸载旧版，以保留书架和阅读记录。

1. 打开「更新 → 授权 GitHub → 创建令牌」。在 GitHub 的 **Only select repositories** 中只选 `zklall/foldreader`，仓库权限 **Contents** 选择 **Read-only**。把新建的细粒度令牌粘贴到手机上的原生授权框并点「验证」。无需提供 GitHub 密码或向他人发送令牌。
2. 以后打开「更新」会查询最新正式发布。点「下载更新」，校验通过后点「覆盖安装」。首次按系统提示允许折页安装应用，返回并在系统安装界面确认。若系统清理缓存或应用进程已退出，请重新下载。
3. 令牌通过 Android Keystore 加密保存在本机，仅向 GitHub API 发送。点授权旁的退出图标清除本机授权。要撤销令牌，请到 GitHub 设置删除。授权过期可重新创建。书源登录与更新授权互相独立。

更新只接受 GitHub Release 的 `v主版本.次版本.修订号` 正式版及对应的 `FoldReader-版本号.apk` 附件。验证附件大小、GitHub 提供的 SHA-256、包名、签名、版本名和递增版本代码后才会交给系统安装器。

## 本地数据

- 应用使用网络权限和请求安装应用权限。书源与阅读器使用不同 WebView。远程页面没有原生 JavaScript 接口。密码直接输入站点，下载通过系统 CookieManager 按请求地址获取会话。书源页面可以清除 Cookie，建议同时使用站点的退出功能。
- 原件、提取内容、书签、进度和标签保存在应用私有空间。没有云端同步。移除书籍或卸载应用会清除对应数据。卸载前请自行保留原始文件。
- EPUB 按书脊顺序提取正文和常见位图，重排后显示，不执行书中脚本。复杂排版、受保护的 EPUB、加密 PDF 和 MOBI 暂不支持。单文件最大 150 MB，TXT 上限 16 MB，EPUB 解压读取上限 96 MB。
- 应用与 Z-Library 没有关联。联网可用性取决于站点、所在网络和系统 WebView。本项目没有内置账号。

## 构建和测试

使用 JDK 17 或 21、Android SDK 35 和 Build Tools 35.0.0。在项目根目录运行以下命令。

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug
./gradlew assembleRelease
```

调试包在 `app/build/outputs/apk/debug/app-debug.apk`。发布构建生成未签名 APK，可用 Android Studio 的 Generate Signed App Bundle or APK 或 SDK 的 apksigner 签名。更新安装需要与原安装包相同的签名密钥。密钥保存在仓库外。

界面测试使用本机 Chromium 及 Playwright，模拟 Android 接口，不访问书源。

```sh
npm install --no-save --package-lock=false playwright
CHROME=/usr/bin/chromium node tests/ui.cjs
```

真机验收建议覆盖登录后重启、一次授权下载、断网重开、折叠再展开、点书签恢复，以及清除登录后重新访问站点。单元测试对 PDF 使用页数替身，真机仍需检查系统 PdfRenderer 的表现。
