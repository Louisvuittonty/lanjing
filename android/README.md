# 岚镜 Android 1.0.0-b13

原生 Kotlin / Compose。桌面名称「岚镜」，版本 `1.0.0-b13`（`versionCode 13`），包名 `io.github.louisvuittonty.lanjing.android.glass13`，支持 Android 8.0（API 26）及以上。

[b13 修复记录](../docs/project-memory/logs/2026.md#and-20261230-b13-preview) · [上一版 b12 下载与校验](https://github.com/Louisvuittonty/lanjing/releases/tag/android-v1.0.0-b12)

b13 使用独立调试包名，可与 b12 并装，不继承旧版的收藏和设置。无需卸载旧版。

在「设置 → Wallhaven」验证并授权后，「直接显示敏感和成人缩略图」同时控制两类缩略图。默认关闭，两类均模糊；开启后两类均清晰。此开关不改变分级筛选。

## 按钮和手势对照

- `LanjingApp`、`Assets.xcassets/AccentColor` → `MainActivity`、`Glass`：首页 / 收藏 / 设置（房子、爱心、齿轮）和单独的圆形放大镜。滑动底栏选中镜片，松手切换；按压回弹。日/夜强调色按 sRGB 取整 `#0465DD` / `#4DABFF`；雾白底、纯白分组、深色分层。Android 12+ 底栏与详情胶囊使用内容图层局部采样 + BlurEffect；其他控件用高光渐变和半透明层，旧平台回退。系统条、强制手势区、刘海、IME 联合避让，键盘出现不画 Dock；不伪造系统手势条。
- `HomeView`、`HomeSortStrip`、`HomePagingSurface`、`HomeTouchGestures`、`BrowseChrome` → 无大标题，横滚轨依次随机、最新、热门、排行榜 · 最近…、收藏最多、浏览最多；排行选中后再次点开七档周期，默认最近 1 周。左右滑网格分页，选择镜片随动，松手后加载，保留各排序滚动位置；下拉刷新。右侧双箭头仅折叠第二行。安全/敏感/成人可组合，锁标打开账户。`FiltersView` → × 取消、勾应用、方向轨、三类开关至少留一个；保留最低分辨率和顺序，搜索排序收进筛选。
- `WallpaperSearchView`、`WallpaperCollectionView` → 底部输入框、清词、× 退回原标签、最近 12 条可单删/全清、固定参考词、键盘提交。结果页返回输入页，详情双箭头直达输入页；系统返回逐层处理，键盘可能先关闭。
- 安卓不再提供独立发现页。`FavoritesView` → 本机说明与逐项恢复、点中间标题按编号/分辨率/已有标签搜索、计数、确认后批量保存可见收藏，可取消。
- `SettingsView`、`APIKeySettingsView` → inset 分组图标行、外观/默认排序/默认缩放菜单、小组件帮助、公共图库诊断、分享项目、官网与反馈、缓存与恢复操作。独立 Wallhaven 页面：验证、复验、替换、删除确认，成人授权另行确认。访客默认安全；密钥仍在本机加密，重启重新验证，授权关闭清除非安全浏览状态。保留原图 512 MiB 缓存、单张 50 MiB 上限与安全随机小组件。
- `WallpaperDetailView`、`ZoomableImageView` → 全屏；左上返回、搜索快捷返回和分辨率/大小，右上信息/更多（屏蔽、转官网举报、分享原站链接、在原站查看）。左下竖排适应/填满、顺时针旋转，右下竖排保存原图、收藏。所有控件按主题显示半透明亮色玻璃与深色字形（收藏爱心可用语义强调色）；轻点隐显，双击放大/复位，双指缩放平移，上拉下方露出的相似图片或轻点短横条看相似。详情构图不修改下载原图；Android 详情不提供手表预览或编辑器入口。

## 差异与验证范围

Android 图标和玻璃折射不是 SF Symbols 或 iOS 私有材质。翻页使用 Compose Pager 单页吸附和 22% 阈值，不逐项复制 UIKit 方向判定、速度预测、边缘阻尼；系统返回无 iOS 原生搜索坞交互预览。不接 iCloud、Watch 配对或主体分割。API 26–28 保存到应用专属外部图片目录，29+ 到 Pictures/Lanjing。不同 ROM 的透明度、小白条、横屏和字号、无障碍、真实 CDN/账户与桌面小组件仍需设备验收。

在 `android` 执行 `gradle --no-daemon assembleDebug testDebugUnitTest`。CI 检查单元测试（含分级、手势阈值、查询编码、榜单、历史与裁剪边界）、APK 签名、包名、版本、标签、最低 API 和 SHA-256。无正式发布。

## b4 glass/inset and account behavior

- The Compose root now draws edge-to-edge beneath status/navigation bars. Safe insets are reserved only for floating controls and the bottom dock; gallery content keeps a dock-aware end spacer so the last row remains reachable above the gesture area.
- Status/navigation contrast is disabled where supported, while the existing graphics-layer frosted glass is used by the dock. This keeps the image surface full-bleed without a solid system-bar band.
- Restricted (`sketchy` and `nsfw`) cards always load a real image-derived thumbnail through a blur modifier from first composition; clear frames are not shown during loading/recycling. As of b13, the explicit reveal setting covers both sensitive and adult thumbnails after authorization.
- Encrypted saved keys are silently verified on cold launch in the background with bounded retries. Previously explicit consent is persisted for the same saved key, never granted to a newly entered key, and is cleared on key deletion/opt-out. Transient verification failures leave the saved key and consent available for retry but do not unlock content.
- b4 uses `versionCode 4`, `versionName 1.0.0-b4`, and debug suffix `.glass4` for side-by-side installation.

## b5 fixed glass chrome and edge-to-edge masonry

- The top sort/purity controls remain in their original order, width/spacing and safe vertical position beneath status icons; only the home masonry is moved to a full-window sibling layer behind them. No scroll-triggered chrome collapse or repositioning is added.
- The home pager stays edge-to-edge vertically, with only 16 dp horizontal gutters. Its staggered grid owns the top content padding (max of status/cutout inset + the existing menu top offset + measured controls + 10 dp gap), so scrolling carries thumbnails under the stationary menu and into the status-bar region. The single graphics-layer capture wraps the pager and menu together; the dock and filter/detail overlays remain outside it. Bottom content padding uses the maximum navigation/gesture/cutout inset plus the dock footprint, without double-counting. Pager and per-sort scroll state remain in place when opening details; pull-to-refresh feedback is positioned below the menu.
- Restricted image previews keep the local veil and the 0.8-scaled 24 dp blur with 0.08 veil alpha. Android 12+ uses Compose blur; Android 8–11 uses the existing Coil 3 CPU transformation with hardware bitmaps disabled for those restricted requests only. The image painter is recreated when wallpaper id or restricted status changes. Public images, authorization and the explicit reveal path are unchanged.
- b5 uses `versionCode 5`, `versionName 1.0.0-b5`, and debug suffix `.glass5`. CI checks package, version, label, signature, unit tests and APK SHA-256.

## b6 collapsed safety rail, themed detail and related masonry

- Home and search sensitivity/adult rails start collapsed on cold start. Each rail owns independent composition state, so sort paging, recomposition, access restore and detail return do not reset an explicit toggle. The measured initial sort-row height is available before the first frame; home keeps its original menu offset and 10 dp grid gap.
- Detail actions follow the selected app theme (including explicit override), with bright translucent glass and dark glyphs in light mode; favorite may retain its semantic heart tint. System status/navigation icon flags follow the foreground theme. The two detail actions now share one balanced bottom row with related/save/favorite; zoom, rotate, original save, favorite, share, info, report, block, and gestures remain. Android-only watch preview and image editor, including its launcher provider/path and source, are removed; unrelated iOS assets are untouched.
- Similar wallpapers reuse `FeedGrid`/`Gallery`, their real access filter and pagination. A same-frame measured fixed header contributes its height to staggered-grid scroll padding, so the first cards begin below it and scroll behind it/status icons. The body extends edge-to-edge; only horizontal safe gutters are fixed, and the final row retains safe gesture-area clearance. Header/system-bar ramps stay translucent; inner related details and BackHandler remain nested.
- CI adds rail default and related-swipe/zoom/pinch/axis regressions, and verifies the `.glass6` debug APK, `versionCode 6`, `1.0.0-b6`, label and API 26.

## b7 详情内嵌相似图

- 移除发现导航与专题页，保留底栏滑选及独立搜索。
- 固定的详情玻璃按钮按参考调整：左上返回与图片尺寸、右上信息与更多、左下构图/旋转、右下保存/收藏。
- 双列相似图在同一个滚动区域里先露出顶部，拖动时连续穿过固定顶部控件；短横条可轻点展开，下拉或返回可回到照片。

## b8 shared home and detail glass

- Detail capsules now use the existing home toolbar glass gradient, border and theme text colors. The bottom navigation keeps its existing backdrop lens.
- The home ranking menu and filter sheet, detail info/more panels and confirmations share one themed popup surface. Its opacity applies to the background, not the text, icons or gestures. Detail placement and related-wallpaper scrolling are unchanged.

## b9 immersive search and keyboard

- Search results use the home grid inset policy: the search header is fixed and measured independently, and only scrollable content padding reserves the header and bottom dock. The list draws behind both system bars. Search controls use the shared glass style.
- The search entry autofocuses, requests the IME and places its single input bar above the greater of the IME and navigation/gesture inset. The redundant blue submit card above history is removed; history, suggestions and keyboard submission are preserved.

## b10 search return

Returning from search results clears only the draft query. Recent search history stays available.

## b11 弹卡与收藏沉浸

- 下拉菜单、筛选底单、壁纸信息/更多以及详情、收藏、设置的对话框共用首页按钮的主题 surface 渐变（不透明度 97% → 76% → 90%），文字和图标独立绘制。
- 收藏页固定标题、搜索入口和批量操作，同帧测量标题及进度行。首排预留顶部安全区、控件与间隔，上滑后图片从控件后方延伸至状态栏，末排可滚出底栏和系统手势区。
- CI 检查 APK v2 签名；设置页版本取自构建配置。真机回归建议覆盖深浅主题、弹卡拖动与取消、收藏筛选空态及批量进度变化。

## b12 顶部按钮对齐

- 首页、搜索结果、收藏和详情页的顶部圆钮及胶囊统一高 46dp。收藏与搜索结果共用 194dp 标题条，窄屏时为两侧按钮留位。收藏标题与张数两行居中，优先显示完整张数。
- 详情页左右两组顶部胶囊等长。底部导航和详情页下方操作保持 b11 布局。见 [2026 年开发记录](../docs/project-memory/logs/2026.md#and-20261226-b12)。
