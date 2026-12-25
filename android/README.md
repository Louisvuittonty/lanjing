# 岚镜 Android 1.0.0 (1)

由 iOS v1.0.0-b6 移植，独立 Android 工程，Kotlin + Compose。Android 8.0 起，目标 API 35。JDK 17、Gradle 8.9、Android SDK 35。在此目录执行 `gradle testDebugUnitTest assembleDebug`，调试包位于 `app/build/outputs/apk/debug/app-debug.apk`。GitHub Actions 临时调试签名不保证不同构建间一致，请勿作为正式发行签名。

访客仅取安全壁纸。API Key 可选，经官方设置接口验证后由 Android Keystore 保护，重启应用需重新验证再开启其他分级。收藏、搜索历史和屏蔽保存在本机，无 iCloud 同步。原图缓存 512 MiB，单张 50 MiB，支持 PNG 和 JPEG。Android 10+ 保存至相册 Pictures/Lanjing，8–9 保存至应用外部专属 Pictures（卸载会删除）。表盘为预览，不会安装到手表。桌面小组件仅读取安全缩略图，自动更新由系统调度。

测试覆盖默认分级、组合掩码、搜索转义、随机翻页和 CDN 地址。真机验收建议：亮暗模式切换、旋转、离线重试、搜索返回、收藏重启、原图保存、缩放裁剪和桌面刷新。非官方客户端，作品版权归原作者。
