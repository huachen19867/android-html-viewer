# 技术日志

## 2026-11-26 v1.0.1 支持页面参数

部分 Canvas 网页会主动降低内部渲染分辨率。在「更多 → 页面参数」加入通用 URL 参数输入，保留当前本地页面路径和锚点，交给原网页读取查询参数。Android WebView 的默认缩放设置沿用首版。仍使用首版发布证书，构建和 APK 签名验证通过。安卓真机交互待验证。

## 2026-11-26 首版通用 Android HTML 查看器

Android 原生 Activity 和系统 WebView，使用 Java 17、Gradle 8.9、AGP 8.7.3、编译及目标 SDK 35，最低 SDK 26。用 Android 官方 [Storage Samples](https://github.com/android/storage-samples/tree/4aee388a401243a954300c677b91fa098a5daf4e) 对照系统文件与目录授权流程。

文件选择器允许所有 MIME 类型，应用再检查文件扩展名或 HTML MIME，兼容把附件标成纯文本或二进制的提供方。外部打开接收标准 HTML MIME；分享还接收常见通用 MIME 的 HTML 附件。系统分享入口受发送方的 Intent 和读取授权影响。

WebView 通过每次打开时生成的独立 HTTPS 地址流式读取文件。目录模式将相对 URL 解析到用户选中的目录树，跨页跳转和脚本请求沿用同一来源。直接打开文件时只提供被授权的单个文件。禁止 WebView 直接读取 `file://` 和 `content://`，不注册 JavaScript 原生接口。默认关闭外部网页资源，用户可为当前页面开启 HTTPS，外部链接交给系统浏览器。

发布版编译及 Gradle Release Lint Vital 通过。APK 签名通过 Android Build Tools 35.0.0 的 `apksigner verify`，确认最低 Android 8.0。未连接安卓设备或模拟器，真机渲染与微信分享仍待验证。本地样本仅用于识别兼容需求。
