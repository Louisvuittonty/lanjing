import SwiftUI
import UIKit

struct SettingsView: View {
    @EnvironmentObject private var access: AccessStore
    @AppStorage("appearance") private var appearance = 0
    @AppStorage("defaultSort") private var sort = FeedKind.latest
    @AppStorage("zoom.fit") private var fit = false
    @AppStorage("unblurNSFW") private var unblur = false
    @EnvironmentObject private var drive: FavoritesDrive
    private let site = URL(string: "https://wallhaven.cc")!
    private let project = URL(string: "https://github.com/Louisvuittonty/qibi-wallpapers/tree/ios/lanjing")!

    var body: some View {
        List {
            Section("账户") {
                NavigationLink { APIKeySettingsView() } label: {
                    LabeledContent {
                        Text(access.isKeyVerified ? "已连接" : (access.hasAPIKey ? "待验证" : "登录"))
                    } label: { Label("Wallhaven", systemImage: "person.crop.circle") }
                }.accessibilityIdentifier("settings.apiKey")
                NavigationLink { RatingGuide() } label: { Label("敏感内容", systemImage: "eye.trianglebadge.exclamationmark") }
                if access.sensitiveEnabled {
                    Toggle("不模糊显示成人内容缩略图", isOn: $unblur)
                }
            }
            Section("显示") {
                Picker(selection: $appearance) {
                    Text("跟随系统").tag(0)
                    Text("浅色").tag(1)
                    Text("深色").tag(2)
                } label: { Label("外观", systemImage: "circle.lefthalf.filled") }
                    .accessibilityIdentifier("settings.appearance")
                Picker(selection: $sort) {
                    ForEach(FeedKind.allCases) { kind in Text(kind.title).tag(kind) }
                } label: { Label("默认排序", systemImage: "arrow.up.arrow.down") }
                Picker(selection: $fit) {
                    Text("填满屏幕").tag(false)
                    Text("完整图片").tag(true)
                } label: { Label("默认缩放", systemImage: "arrow.up.left.and.arrow.down.right") }
                NavigationLink { DriveSettingsView() } label: {
                    LabeledContent {
                        Text(drive.enabled ? "已开启" : "已关闭")
                    } label: { Label("通过 iCloud 同步收藏", systemImage: "icloud") }
                }
                NavigationLink { WidgetHelp() } label: { Label("小组件", systemImage: "square.grid.2x2") }
            }
            OriginalCacheSection()
            Section("支持") {
                NavigationLink { AboutLanjing() } label: { Label("关于本应用", systemImage: "info.circle") }
                NavigationLink { ConnectionDiagnosticsView() } label: { Label("连接诊断", systemImage: "network") }
                ShareLink(item: project) { Label("分享本应用", systemImage: "square.and.arrow.up") }
                Link(destination: URL(string: "https://github.com/Louisvuittonty/qibi-wallpapers/issues/new")!) {
                    Label("发送反馈", systemImage: "envelope")
                }
                Link(destination: site) { Label("访问 wallhaven.cc", systemImage: "safari") }
            }
            Section {
                Link("服务条款", destination: site.appendingPathComponent("terms"))
                Link("隐私政策", destination: site.appendingPathComponent("privacy-policy"))
            } footer: {
                Text("岚镜  ·  版本 \(Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? "1.0.0")")
                    .frame(maxWidth: .infinity).padding(.vertical, 18)
            }
        }
        .listStyle(.insetGrouped)
        .navigationTitle("设置")
        .onChange(of: access.hasAPIKey) { _, hasKey in if !hasKey { unblur = false } }
    }
}

private struct OriginalCacheSection: View {
    @State private var bytes: Int64?
    @State private var confirm = false
    @State private var clearing = false

    var body: some View {
        Section {
            Button {
                confirm = true
            } label: {
                LabeledContent {
                    if let bytes, !clearing {
                        Text(bytes == 0 ? "0 KB" : ByteCountFormatter.string(fromByteCount: bytes, countStyle: .binary))
                    } else { ProgressView() }
                } label: { Label("清除原图缓存", systemImage: "internaldrive") }
            }
            .accessibilityIdentifier("settings.clearOriginals")
            .disabled(clearing || (bytes ?? 0) == 0)
            .confirmationDialog("清除原图缓存？", isPresented: $confirm, titleVisibility: .visible) {
                Button("清除缓存", role: .destructive) {
                    clearing = true
                    Task {
                        await OriginalDiskCache.shared.clear()
                        bytes = await OriginalDiskCache.shared.byteCount()
                        clearing = false
                    }
                }
                Button("取消", role: .cancel) {}
            } message: {
                Text("不会删除收藏或已保存到相册的照片。下次查看这些壁纸时可能需要重新下载。")
            }
            .task { bytes = await OriginalDiskCache.shared.byteCount() }
        } header: {
            Text("本机存储")
        } footer: {
            Text("已看过的原图会保存在本机，重新打开时优先读取。最多缓存 512 MB，优先清理最久未查看的图片。")
        }
    }
}

private struct RatingGuide: View {
    var body: some View {
        List {
            Section("内容分级") {
                Text("安全（SFW）").font(.headline) + Text("\n默认只浏览这类壁纸。")
                Text("敏感（Sketchy）").font(.headline) + Text("\n部分图片可能不适合公开场合。")
                Text("成人（NSFW）").font(.headline) + Text("\n仅限符合当地法律的成年人。请在账户设置中连接自己的密钥并主动确认，再从首页选择分级。")
            }
            Section {
                Text("分级由 wallhaven.cc 社区标注，可能有误。可在壁纸右上角的更多菜单里屏蔽，或前往原站举报。")
                Link("查看分级规则", destination: URL(string: "https://wallhaven.cc/rules")!)
            }
        }.navigationTitle("敏感内容").navigationBarTitleDisplayMode(.inline)
    }
}

private struct AboutLanjing: View {
    var body: some View {
        List {
            Section("壁纸来源") {
                Text("岚镜是独立的第三方客户端。壁纸、标签和搜索结果来自 Wallhaven API，作品权利归原作者。请在分享或转载前确认授权。")
            }
            Section("浏览与编辑") {
                Text("轻点图片隐藏控件，双击或捏合缩放。上滑查看相似壁纸，点右侧滑杆编辑。下载按钮保存原图，编辑器另存新图。")
                Text("使用英文标签或原站查询语法搜索。默认排序在下次启动时生效。")
            }
            Section("隐私") {
                Text("搜索词和图片请求直接发给原站及图片域名。可选密钥存于本机钥匙串，只在向官方 API 请求授权数据时使用。请勿在反馈中提供密钥。")
                Text("收藏、历史和屏蔽列表保存在本机，不随 Wallhaven 账户同步。若开启云盘合并，仅把安全收藏编号写入所选目录。卸载前请先保存所需壁纸。只有按下保存按钮才会申请添加照片的权限。")
            }
        }.navigationTitle("关于本应用").navigationBarTitleDisplayMode(.inline)
    }
}
