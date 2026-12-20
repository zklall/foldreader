<h1 align="center">折页 · FoldReader</h1>

<p align="center">为 Android 手机和折叠屏设计的电子书阅读器<br>
外屏单页，展开双页，合上后从原处接着读。</p>

<p align="center">
  <a href="https://github.com/zklall/foldreader/releases/latest"><strong>下载 Android 版</strong></a> ·
  <a href="https://github.com/zklall/foldreader/releases">版本记录</a> ·
  <a href="docs/development.md">开发指南</a>
</p>

<p align="center">
  <img src="docs/empty.png" width="30%" alt="手机书架，可从本地导入或从书源下载">
  <img src="docs/fold.png" width="64%" alt="折叠屏展开后，正文从左页接续到右页，避开中间折痕"><br>
  <em>手机书架与折叠屏双页阅读</em>
</p>

## 阅读

- **双页排版**　屏幕展开后，先读左页，再读右页。向左滑动翻到下一组。每本书都能在「Aa → 翻页方向」里单独切换阅读顺序。
- **进度与书签**　折叠屏幕或调整字号后，仍能从原来的段落继续阅读。点右上角的书签图标，就能从「书签」回到这一页。
- **离线阅读**　支持 EPUB、TXT 和 PDF。书籍、书签和进度保存在本机。

## 书架

支持本地导入，也可以在「书源」中登录自己的 Z-Library 账号，按书名、作者或分类搜索和下载。

书架优先展示原版封面，按书源标签归入科幻、侦探小说、严肃文学等类别。支持按书名、作者、分类和标签搜索，输入 `#旅行` 可只查标签。

## 书源与登录

开发版会记住上次可用的入口，连接失败时自动切换。选择「记住并登录」后，应用在本机加密保存账号和密码。新域名需要单独确认信任。可在书源页清除登录和已保存的密码。

## 安装

支持 Android 8.0 及以上。在[最新发布页](https://github.com/zklall/foldreader/releases/latest)的 **Assets** 中下载 `.apk` 文件。更新时直接覆盖安装，卸载会清除本地书架和阅读记录。
