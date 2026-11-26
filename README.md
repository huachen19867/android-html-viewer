# HTML 查看器 for Android

在安卓手机上打开本地 `.html`、`.htm` 和 `.xhtml`。静态网页和带 JavaScript 的交互页面都由 Android 系统 WebView 渲染。支持 Android 8.0 及以上版本。

[从 GitHub Releases 下载 APK](https://github.com/huachen19867/android-html-viewer/releases/latest)

## 使用

打开应用，点「选择 HTML 文件」。如果微信或文件管理器提供「用其他应用打开」或「分享」，也可以从那里选择「HTML 查看器」。如果附件入口没有列出查看器，可以把文件保存到手机，再从查看器里选择。

如果 HTML 引用了同目录里的图片、CSS、脚本或其他页面，点「从文件夹打开」。先选择包含网页及其资源的目录，再从列表里选入口 HTML。可以进入子目录选择页面。

「更多」菜单提供重新加载、全屏和网页联网。联网默认关闭，可以为当前打开的网页手动允许外部 HTTPS 资源。点击页面里的外部链接会交给系统浏览器。全屏时按系统返回键恢复工具栏。

网页如果提供画质、主题等 URL 查询参数，可在「更多 → 页面参数」中输入，例如 `quality=high`。参数名和值由网页定义。应用参数会重新加载当前页面，清空输入可移除参数。

应用通过系统文件选择器和分享授权读取文件。打开单个文件时，文件提供方只授予该文件的访问权限。同目录资源需要通过文件夹打开。依赖服务器端运行环境、Service Worker 或 HTTP 明文资源的网页存在兼容性限制。网页的渲染能力取决于手机安装的 Android System WebView 版本。

## 构建

安装 JDK 17 和 Android SDK 35。在项目根目录运行 `./gradlew :app:assembleDebug`，Windows 使用 `gradlew.bat :app:assembleDebug`。调试包位于 `app/build/outputs/apk/debug/`。公开安装包来自 `assembleRelease` 并使用独立发布密钥签名。

项目实现和验证记录见 [技术日志](TECHNICAL_LOG.md)。Gradle Wrapper 使用 [Apache License 2.0](GRADLE-WRAPPER-LICENSE.txt)。
