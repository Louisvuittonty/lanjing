# 岚镜 Android 1.0.0-b2

Android 原生 Compose 界面采用雾白与珍珠白玻璃层、石墨文字和一致的深色配色。首页、发现、搜索、筛选、收藏与设置统一圆角、层级和分段选择；详情保留原图为主，信息按需展开，并保留收藏、屏蔽、标签、作者、色板、相似搜索、缩放、裁剪、分享与保存。

底部导航为半透明浮层，使用公开 Android edge-to-edge / WindowInsets API，为系统导航与强制手势区、刘海和 IME 留空间，并关闭导航栏对比度强制 scrim。系统手势条由系统绘制，不覆盖伪造装饰。平台合成器对 backdrop blur 的支持因设备与 API 不同，本版使用原生半透明层及高光描边；不承诺真实背景模糊。侧向横屏及各厂商手势区仍需真机验收。

访客安全内容、分级授权与加密存储、屏蔽、收藏、下载、编辑、API、小组件均保留。构建命令：`gradle --no-daemon assembleDebug testDebugUnitTest`。CI APK 为临时 debug 签名，仅供安装验证，不是可升级正式签名。版本号 1.0.0-b2 / versionCode 2。
