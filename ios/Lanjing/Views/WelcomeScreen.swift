import SwiftUI

struct WelcomeScreen: View {
    let proceed: () -> Void
    @State private var agreed = false

    var body: some View {
        ScrollView {
            VStack(spacing: 27) {
                Image("Horizon").resizable().scaledToFit().frame(width: 94, height: 94)
                    .clipShape(RoundedRectangle(cornerRadius: 22, style: .continuous))
                    .shadow(color: .blue.opacity(0.18), radius: 22, y: 10)
                Text("欢迎使用岚镜").font(.largeTitle.bold())
                VStack(spacing: 22) {
                    row("photo.on.rectangle.angled", "每日新壁纸", "浏览来自 Wallhaven 的社区作品。")
                    row("slider.horizontal.3", "为屏幕构图", "调整比例、旋转画面，或只保留主体的色彩。")
                    row("heart", "收藏喜欢的作品", "保存到本机，随时查看或批量下载。")
                }
                Spacer(minLength: 12)
                VStack(spacing: 16) {
                    Text("图库可能包含不适合未成年人查看的内容。默认仅显示安全分级。")
                        .multilineTextAlignment(.center).font(.footnote).foregroundStyle(.secondary)
                    Toggle("我已年满 18 周岁", isOn: $agreed).font(.headline)
                        .accessibilityIdentifier("welcome.age")
                    Button { proceed() } label: {
                        Text("同意并继续").font(.headline).frame(maxWidth: .infinity).padding(.vertical, 7)
                    }
                    .buttonStyle(.borderedProminent).buttonBorderShape(.capsule).disabled(!agreed)
                    .accessibilityIdentifier("welcome.continue")
                    Text("继续即表示同意 Wallhaven 的[使用条款](https://wallhaven.cc/terms)和[隐私政策](https://wallhaven.cc/privacy-policy)。")
                        .font(.footnote).foregroundStyle(.secondary).multilineTextAlignment(.center)
                }
            }.padding(.horizontal, 32).padding(.vertical, 40).frame(maxWidth: 510).frame(maxWidth: .infinity)
        }.interactiveDismissDisabled()
    }

    private func row(_ symbol: String, _ title: String, _ caption: String) -> some View {
        HStack(spacing: 18) {
            Image(systemName: symbol).font(.system(size: 28)).foregroundStyle(.tint).frame(width: 42)
            VStack(alignment: .leading, spacing: 4) {
                Text(title).font(.headline)
                Text(caption).font(.subheadline).foregroundStyle(.secondary).fixedSize(horizontal: false, vertical: true)
            }
            Spacer(minLength: 0)
        }
    }
}

struct WidgetLink: Identifiable {
    let id: String
    init?(_ url: URL) {
        guard url.scheme == "lanjing", url.host == "wallpaper", url.port == nil, url.user == nil,
              url.password == nil, url.query == nil, url.fragment == nil,
              url.pathComponents.count == 2, url.lastPathComponent.utf8.count == 6,
              Wallpaper.isValidID(url.lastPathComponent) else { return nil }
        id = url.lastPathComponent.lowercased()
    }
}

struct WidgetDestination: View {
    let link: WidgetLink
    @Environment(\.dismiss) private var dismiss
    @ObservedObject private var blocked = BlockedWallpaperStore.shared
    @State private var item: Wallpaper?
    @State private var failed = false
    @State private var retry = 0
    var body: some View {
        Group {
            if let item, !blocked.contains(item.id) {
                NavigationStack { WallpaperDetailView(wallpaper: item) }
            } else {
                VStack(spacing: 20) {
                    if failed || blocked.contains(link.id) {
                        Text(blocked.contains(link.id) ? "这张壁纸已在本机屏蔽" : "暂时无法加载这张壁纸")
                        if !blocked.contains(link.id) { Button("重试") { retry += 1 } }
                    } else { ProgressView() }
                    Button("关闭") { dismiss() }
                }
            }
        }.task(id: retry) {
            guard !blocked.contains(link.id) else { return }
            failed = false
            let result = try? await WallhavenAPI.shared.detail(id: link.id, access: .publicOnly)
            guard !Task.isCancelled else { return }
            guard let result, result.isSFW, result.id == link.id else { failed = true; return }
            item = result
        }
    }
}

struct WidgetHelp: View {
    var body: some View {
        List {
            Section {
                Image("Horizon").resizable().scaledToFill().frame(maxWidth: .infinity, minHeight: 170, maxHeight: 190)
                    .clipShape(RoundedRectangle(cornerRadius: 25, style: .continuous))
                    .listRowInsets(EdgeInsets())
            }
            Section("让壁纸点亮主屏幕") {
                Text("长按主屏幕空白处，轻点“编辑” → “添加小组件”，搜索“岚镜”。")
                Text("选定尺寸后添加。轻点壁纸即可查看详情。")
                Text("默认每小时刷新。长按小组件，选择“编辑小组件”可更改频率；实际时间由系统调度。")
            }
            Section { Text("小组件独立请求随机安全壁纸，不读取你的密钥、收藏或本机屏蔽列表。签名时需要保留并签署小组件扩展。") }
        }.navigationTitle("小组件").navigationBarTitleDisplayMode(.inline)
    }
}
