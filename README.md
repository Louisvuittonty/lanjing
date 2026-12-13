# 岚镜 · Lanjing

独立安装的非官方 Wallhaven iPhone / iPad 客户端，iOS 17+。本分支是独立应用，复用同一仓库 Qibi 的原生图库、网络层和导航实现，重新设计了应用入口、设置、图标、发现、图片编辑、表盘预览与桌面小组件。无内购、订阅或广告。无第三方应用的二进制、图标或截图。

- 打开 `ios/Lanjing.xcodeproj`，使用 Xcode 26.2 或更新版本。Mac 可运行 `bash ios/scripts/build.sh` 打包未签名版本。若增加 Swift 文件，用 `python3 ios/scripts/generate_project.py` 更新工程。运行 `bash ios/scripts/test.sh` 可做模拟器检查，在线测试与交互用例单独运行。
- 项目默认未签名。安装需为两个 target 分别配置签名，应用标识 `io.github.louisvuittonty.lanjing`，小组件后缀 `.widget`。重新签名时不要移除小组件扩展。
- 跟随系统，也可在设置中固定浅色或深色。壁纸浏览使用全屏沉浸控件。访客只取 SFW。用户可自行通过官方接口验证自己的 API key，Keychain 仅存本机。收藏、搜索记录和屏蔽列表保留在本机，默认不联网同步。可在多个设备上选择同一个私有 iCloud 云盘目录来合并安全收藏编号；不传播删除、敏感收藏、密钥或图片。系统决定文件同步时间。桌面小组件单独获取随机安全壁纸。
- 原图下载最多 50 MiB；编辑器最长边 4096 像素。表盘可以预览、裁剪、保存，在“照片”中分享并创建表盘；不会直接安装到手表。作品由 Wallhaven 社区提供，权利归原作者。项目不隶属 wallhaven.cc。
