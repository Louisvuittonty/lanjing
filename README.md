# 岚镜 · Lanjing

岚镜是面向 iPhone 和 iPad 的非官方 Wallhaven 壁纸客户端，支持 iOS 17 及以上版本。可浏览和搜索壁纸、收藏、裁剪编辑原图、预览表盘，也可在桌面添加随机壁纸小组件。无内购、订阅或广告。

[反馈问题](https://github.com/Louisvuittonty/lanjing/issues/new) · [查看构建](https://github.com/Louisvuittonty/lanjing/actions/workflows/lanjing.yml)

## 构建与安装

- 打开 `ios/Lanjing.xcodeproj`，使用 Xcode 26.2 或更新版本。Mac 可运行 `bash ios/scripts/build.sh` 打包未签名版本。若增加 Swift 文件，用 `python3 ios/scripts/generate_project.py` 更新工程。运行 `bash ios/scripts/test.sh` 可做模拟器检查，在线测试与交互用例单独运行。
- 项目默认未签名。安装需为两个 target 分别配置签名，应用标识 `io.github.louisvuittonty.lanjing`，小组件后缀 `.widget`。重新签名时不要移除小组件扩展。
- `main` 分支推送后，GitHub Actions 会自动构建；也可在 Actions 的 **Lanjing iOS** 中手动运行。常规构建产物 `lanjing-device` 包含未签名 IPA 和 SHA-256 校验值，`lanjing-simulator` 包含测试日志及模拟器截图。

## 使用与隐私

- 跟随系统，也可在设置中固定浅色或深色。壁纸浏览使用全屏沉浸控件。访客只取 SFW。用户可自行通过官方接口验证自己的 API key，密钥仅存本机 Keychain，采用 After First Unlock、不同步 iCloud。重签时必须保持同一个 Apple 开发团队、Bundle ID 和钥匙串权限；否则旧签名保存的密钥无法被新签名读取。收藏、搜索记录和屏蔽列表保留在本机，默认不联网同步。可在多个设备上选择同一个私有 iCloud 云盘目录来合并安全收藏编号；不传播删除、敏感收藏、密钥或图片。系统决定文件同步时间。桌面小组件单独获取随机安全壁纸。
- 单张原图下载上限为 50 MiB。完整原图可跨启动复用，缓存上限为 512 MiB。空间不足时优先清除最久未查看的图片，iOS 也可能清理缓存。可在「设置 → 本机存储」查看占用或清除缓存。
- 编辑器最长边 4096 像素。表盘可以预览、裁剪、保存，在“照片”中分享并创建表盘；不会直接安装到手表。作品由 Wallhaven 社区提供，权利归原作者。项目不隶属 wallhaven.cc。
