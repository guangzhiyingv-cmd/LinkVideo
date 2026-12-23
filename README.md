# 链接视频 · Android

一个使用 Kotlin、Jetpack Compose 和 Material 3 的本地视频下载器。支持 Android 10 及以上，当前 APK 包含 arm64-v8a 和 x86_64 原生库。

## 使用

1. 粘贴 YouTube、X（推特）、哔哩哔哩或抖音的视频链接，也可以从支持分享文本的应用直接分享到「链接视频」。
2. 选择「最高可用」「720p 优先」或「480p 优先」。画质是优先级，实际格式和画质取决于站点提供的资源。
3. 点击「开始下载」。每次处理一条视频，可在应用内取消；允许通知后也可从通知取消。切换应用不影响正在进行的前台服务。
4. 在「已下载」里打开视频，或使用系统文件管理器查看 Download/LinkVideo。

## 实现与限制

- 使用 [youtubedl-android](https://github.com/yausername/youtubedl-android/releases/tag/0.18.1) 提供本地运行环境和 FFmpeg，内置经过 SHA-256 校验的官方 [yt-dlp 2026.12.12](https://github.com/yt-dlp/yt-dlp/releases/tag/2026.12.12)。未接入第三方解析服务，也不读取浏览器 Cookie、账号或密码。
- 仅用于用户有权保存的公开视频。不支持私密、需要登录、DRM、直播和批量播放列表下载。站点改版、地区规则及访问限制可能使某些公开链接不可下载；上游的[站点列表](https://github.com/yt-dlp/yt-dlp/blob/master/supportedsites.md)不是成功保证。
- 下载过程中强行停止应用会中断当前任务。已完成的视频独立保存在系统下载目录。
- APK 依赖包含 GPL 许可组件，调试包用于本地测试。公开分发前请审查并履行各组件的许可证和对应源码提供义务。

## 构建与测试

需要 JDK 17、Android SDK 平台 36、Build Tools 35.0.0。设置 JAVA_HOME 和 ANDROID_HOME，或使用项目 Temp/Toolchain 下的本地工具。Windows 下运行：

    powershell -NoProfile -ExecutionPolicy Bypass -File .\build-local.ps1 -Verify

构建成功后，调试 APK 位于 dist/LinkVideo-debug.apk。除 APK 外，构建脚本还会运行 URL 解析单元测试和 Android Lint；站点连通性请在 Android 真机上另行验证。建议使用自己有权下载的链接分别验证四站的解析、取消、保存、重新启动后打开文件和分享入口。

## 许可证与第三方组件

本项目源码使用 [GPL-3.0](LICENSE)。第三方组件保留各自的许可。Windows 构建脚本从上游下载并校验 yt-dlp；直接运行 Gradle 前，请先将该版本的官方 yt-dlp 文件保存为 app/src/main/res/raw/ytdlp。

- Android 封装源码：[youtubedl-android 0.18.1](https://github.com/yausername/youtubedl-android/tree/0.18.1)。
- 解析器源码及发行文件：[yt-dlp 2026.12.12](https://github.com/yt-dlp/yt-dlp/releases/tag/2026.12.12)。
- FFmpeg 源码：[FFmpeg 7.1.1](https://ffmpeg.org/releases/ffmpeg-7.1.1.tar.xz)；[上游 Android 构建说明](https://github.com/yausername/youtubedl-android/blob/0.18.1/BUILD_FFMPEG.md)。
