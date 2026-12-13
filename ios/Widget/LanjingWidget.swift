import AppIntents
import Foundation
import SwiftUI
import WidgetKit

enum RefreshInterval: String, AppEnum {
    case halfHour, hour, threeHours, sixHours, day
    static var typeDisplayRepresentation: TypeDisplayRepresentation = "刷新间隔"
    static var caseDisplayRepresentations: [Self: DisplayRepresentation] = [
        .halfHour: "30 分钟", .hour: "1 小时", .threeHours: "3 小时",
        .sixHours: "6 小时", .day: "24 小时"
    ]
    var seconds: TimeInterval {
        switch self {
        case .halfHour: return 1800
        case .hour: return 3600
        case .threeHours: return 10800
        case .sixHours: return 21600
        case .day: return 86400
        }
    }
}

struct WallpaperIntent: WidgetConfigurationIntent {
    static var title: LocalizedStringResource = "随机壁纸"
    static var description = IntentDescription("仅展示安全壁纸，实际刷新时间由系统决定。")
    @Parameter(title: "刷新间隔", default: .hour) var interval: RefreshInterval
}

private struct WallpaperEntry: TimelineEntry {
    let date = Date()
    let photo: WidgetPhoto?
}

private struct Provider: AppIntentTimelineProvider {
    typealias Entry = WallpaperEntry
    typealias Intent = WallpaperIntent
    func placeholder(in context: Context) -> Entry { Entry(photo: nil) }
    func snapshot(for configuration: WallpaperIntent, in context: Context) async -> Entry {
        Entry(photo: WidgetPhoto.cached())
    }
    func timeline(for configuration: WallpaperIntent, in context: Context) async -> Timeline<Entry> {
        let fresh = await WidgetPhoto.fetch()
        let entry = Entry(photo: fresh ?? WidgetPhoto.cached())
        let delay = fresh == nil ? 1800 : configuration.interval.seconds
        return Timeline(entries: [entry], policy: .after(entry.date.addingTimeInterval(delay)))
    }
}

private struct WallpaperView: View {
    let entry: WallpaperEntry
    @Environment(\.colorScheme) private var scheme
    var body: some View {
        GeometryReader { geometry in
            if let photo = entry.photo {
                Image(uiImage: photo.image).resizable().scaledToFill()
                    .frame(width: geometry.size.width, height: geometry.size.height)
                    .clipped().accessibilityLabel("查看壁纸详情")
            } else {
                VStack(spacing: 8) {
                    Image(systemName: "mountain.2.fill").font(.largeTitle)
                    Text("岚镜 · 随机壁纸").font(.caption.bold())
                }
                .foregroundStyle(.primary)
                .frame(maxWidth: .infinity, maxHeight: .infinity)
            }
        }
        .containerBackground(for: .widget) {
            LinearGradient(colors: scheme == .dark ? [.black, .teal.opacity(0.4)] : [.white, .mint.opacity(0.4)],
                           startPoint: .topLeading, endPoint: .bottomTrailing)
        }
        .widgetURL(entry.photo.flatMap { URL(string: "lanjing://wallpaper/\($0.id)") })
    }
}

@main
struct LanjingWidget: Widget {
    var body: some WidgetConfiguration {
        AppIntentConfiguration(kind: "LanjingWidget", intent: WallpaperIntent.self, provider: Provider()) {
            WallpaperView(entry: $0)
        }
        .configurationDisplayName("随机壁纸")
        .description("随机展示一张安全壁纸，轻点查看详情。")
        .supportedFamilies([.systemSmall, .systemMedium, .systemLarge, .systemExtraLarge])
        .contentMarginsDisabled()
    }
}
