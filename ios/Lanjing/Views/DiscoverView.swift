import SwiftUI

private struct DiscoverTopic: Identifiable, Hashable {
    let title: String
    let query: String
    var id: String { query }

    static let nature = DiscoverTopic(title: "自然", query: "nature")
    static let shelves: [DiscoverTopic] = [
        .init(title: "太空", query: "space"), .nature,
        .init(title: "城市风光", query: "cityscape"),
        .init(title: "摄影", query: "photography"),
        .init(title: "抽象", query: "abstract"),
        .init(title: "科幻", query: "science fiction"),
        .init(title: "Apple Watch 表盘", query: "apple watch face")
    ]
    static let landscapes: [DiscoverTopic] = [
        .init(title: "森林", query: "forest"), .init(title: "山峦", query: "mountain"),
        .init(title: "海洋", query: "ocean"), .init(title: "水下世界", query: "underwater")
    ]
}

// Each shelf observes only its own feed. FeedStore validates the entire page,
// deduplicates IDs and retains the last successful page if a refresh fails.
@MainActor
private final class DiscoverPreviews: ObservableObject {
    private var feeds: [DiscoverTopic: FeedStore] = [:]
    private var requests: [DiscoverTopic: Task<Void, Never>] = [:]

    func feed(_ topic: DiscoverTopic) -> FeedStore {
        if let existing = feeds[topic] { return existing }
        let feed = FeedStore()
        feeds[topic] = feed
        return feed
    }

    // A brief scroll or tab switch may cancel the waiter, not the shared request.
    func load(_ visible: Set<DiscoverTopic>, refresh: Bool = false) async {
        let topics = DiscoverTopic.shelves.flatMap { $0 == .nature ? DiscoverTopic.landscapes : [$0] }
        var pending: [Task<Void, Never>] = []
        for topic in topics where visible.contains(topic) {
            guard !Task.isCancelled else { return }
            if let running = requests[topic] {
                pending.append(running)
            } else {
                let feed = feed(topic)
                guard refresh || (feed.pageRevision == 0 && feed.errorMessage == nil) else { continue }
                let task = Task { @MainActor [weak self] in
                    await feed.reload(query: topic.query, kind: .favorites,
                                      filters: SearchFilters(purity: .sfw), access: .publicOnly)
                    self?.requests[topic] = nil
                }
                requests[topic] = task
                pending.append(task)
            }
            if pending.count == 2 { await pending.removeFirst().value }
        }
        for task in pending { await task.value }
    }
}

private struct DiscoverVisibility: PreferenceKey {
    static let space = "lanjing.discover.viewport"
    static var defaultValue: Set<DiscoverTopic> { [] }
    static func reduce(value: inout Set<DiscoverTopic>, nextValue: () -> Set<DiscoverTopic>) {
        value.formUnion(nextValue())
    }
}

private struct DiscoverLayout {
    let viewport: CGRect
    var wide: Bool { viewport.width >= 700 }
    var inset: CGFloat { wide ? 24 : 16 }
    var photoWidth: CGFloat {
        let width = viewport.width - inset * 2
        return wide ? min(480, width / 2.2) : min(148, max(94, width / 3.18))
    }
    var photoHeight: CGFloat { photoWidth * (wide ? 9.0 / 16 : 1.9) }
    var coverWidth: CGFloat { wide ? viewport.width / 2.95 : min(340, viewport.width * 0.66) }
}

@MainActor
struct DiscoverView: View {
    @StateObject private var previews = DiscoverPreviews()
    @State private var visible: Set<DiscoverTopic> = []
    @State private var imageRetryEpoch = 0

    var body: some View {
        GeometryReader { proxy in
            let layout = DiscoverLayout(viewport: CGRect(origin: .zero, size: proxy.size))
            ScrollView {
                LazyVStack(alignment: .leading, spacing: 22) {
                    ForEach(DiscoverTopic.shelves) { topic in
                        VStack(alignment: .leading, spacing: 5) {
                            header(topic, inset: layout.inset)
                            if topic == .nature {
                                ScrollView(.horizontal, showsIndicators: false) {
                                    HStack(alignment: .top, spacing: 12) {
                                        ForEach(DiscoverTopic.landscapes) { item in
                                            preview(item, layout: layout, cover: true)
                                        }
                                    }
                                    .scrollTargetLayout()
                                }
                                .contentMargins(.horizontal, layout.inset, for: .scrollContent)
                                .scrollTargetBehavior(.viewAligned)
                            } else {
                                preview(topic, layout: layout, cover: false)
                            }
                        }
                    }
                }
                .padding(.bottom, 36)
            }
            .coordinateSpace(name: DiscoverVisibility.space)
            .onPreferenceChange(DiscoverVisibility.self) { visible = $0 }
            .task(id: visible) { [visible] in
                guard !visible.isEmpty else { return }
                do { try await Task.sleep(for: .milliseconds(140)) } catch { return }
                await previews.load(visible)
            }
            .refreshable {
                imageRetryEpoch &+= 1
                await previews.load(visible, refresh: true)
            }
            .environment(\.lanjingImageRetryEpoch, imageRetryEpoch)
            .accessibilityIdentifier("discover.screen")
        }
        .background(LanjingTheme.canvas.ignoresSafeArea())
        .navigationTitle("发现")
        .navigationBarTitleDisplayMode(.large)
    }

    private func header(_ topic: DiscoverTopic, inset: CGFloat) -> some View {
        HStack(spacing: 12) {
            Text(topic.title).font(.title3.bold()).accessibilityAddTraits(.isHeader)
            Spacer(minLength: 0)
            NavigationLink {
                WallpaperCollectionView(title: topic.title, query: topic.query)
            } label: {
                HStack(spacing: 4) {
                    Text("查看全部")
                    Image(systemName: "chevron.right").font(.caption2.bold())
                }
                .font(.subheadline)
                .foregroundStyle(LanjingTheme.accent)
                .frame(minHeight: 44)
                .contentShape(Rectangle())
            }
            .layoutPriority(1)
            .accessibilityLabel("查看全部\(topic.title)壁纸")
            .accessibilityIdentifier("discover.seeAll.\(topic.id)")
        }
        .padding(.horizontal, inset)
    }

    private func preview(_ topic: DiscoverTopic, layout: DiscoverLayout, cover: Bool) -> some View {
        DiscoverStrip(topic: topic, layout: layout, cover: cover, feed: previews.feed(topic)) {
            Task { await previews.load([topic], refresh: true) }
        }
        .background {
            // Lazy stacks can construct offscreen rows. Require a real intersection
            // on both axes, including the independently scrolling nature covers.
            GeometryReader { proxy in
                let frame = proxy.frame(in: .named(DiscoverVisibility.space))
                let overlap = frame.intersection(layout.viewport)
                let shown = !overlap.isNull && overlap.height >= 32 && overlap.width >= frame.width * 0.3
                Color.clear.preference(key: DiscoverVisibility.self, value: shown ? [topic] : [])
            }
        }
    }
}

@MainActor
private struct DiscoverStrip: View {
    let topic: DiscoverTopic
    let layout: DiscoverLayout
    let cover: Bool
    @ObservedObject var feed: FeedStore
    @ObservedObject var blocked = BlockedWallpaperStore.shared
    let retry: () -> Void
    @Environment(\.dynamicTypeSize) private var textSize
    private let shape = RoundedRectangle(cornerRadius: 15, style: .continuous)

    var body: some View {
        let photos = feed.wallpapers.filter { $0.isSFW && !blocked.contains($0.id) }
        VStack(spacing: 6) {
            if cover {
                landscape(photos.first)
            } else if !photos.isEmpty {
                gallery(Array(photos.prefix(10)))
            } else if feed.errorMessage == nil && (feed.isLoading || feed.pageRevision == 0) {
                placeholders
            }
            if !feed.isLoading, feed.errorMessage != nil || (photos.isEmpty && feed.pageRevision > 0) {
                status(feed.errorMessage ?? "暂无可显示的壁纸")
                    .frame(minHeight: !cover && photos.isEmpty ? layout.photoHeight : 0)
            }
        }
        .frame(width: cover ? layout.coverWidth : nil)
    }

    private func gallery(_ photos: [Wallpaper]) -> some View {
        ScrollView(.horizontal, showsIndicators: false) {
            LazyHStack(spacing: 10) {
                ForEach(photos) { photo in
                    NavigationLink {
                        WallpaperDetailView(wallpaper: photo, relatedPurity: .sfw)
                    } label: {
                        RemoteImage(url: photo.thumbs.large, maxPixel: 800)
                            .frame(width: layout.photoWidth, height: layout.photoHeight)
                            .clipShape(shape)
                            .contentShape(shape)
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("\(topic.title)壁纸，\(photo.resolution)")
                    .accessibilityHint("打开壁纸详情")
                    .accessibilityIdentifier("discover.photo.\(topic.id).\(photo.id)")
                }
            }
            .scrollTargetLayout()
        }
        .contentMargins(.horizontal, layout.inset, for: .scrollContent)
        .scrollTargetBehavior(.viewAligned)
        .frame(height: layout.photoHeight)
    }

    private func landscape(_ photo: Wallpaper?) -> some View {
        NavigationLink {
            WallpaperCollectionView(title: topic.title, query: topic.query)
        } label: {
            ZStack {
                Color(uiColor: .secondarySystemBackground)
                if let photo {
                    RemoteImage(url: photo.thumbs.large, maxPixel: 800).id(photo.id)
                    Color.black.opacity(0.32)
                }
                Text(topic.title)
                    .font(.title2.bold())
                    .foregroundStyle(photo == nil ? Color.primary : Color.white)
                    .multilineTextAlignment(.center)
                    .padding(12)
            }
            .frame(width: layout.coverWidth, height: max(textSize.isAccessibilitySize ? 210 : 138,
                                                         layout.coverWidth * 0.54))
            .clipShape(shape)
            .contentShape(shape)
        }
        .buttonStyle(.plain)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("查看全部\(topic.title)壁纸")
        .accessibilityIdentifier("discover.nature.\(topic.id)")
    }

    private var placeholders: some View {
        HStack(spacing: 10) {
            ForEach(0..<6, id: \.self) { _ in
                shape.fill(Color(uiColor: .secondarySystemBackground))
                    .frame(width: layout.photoWidth, height: layout.photoHeight)
            }
        }
        .padding(.leading, layout.inset)
        .frame(width: layout.viewport.width, alignment: .leading)
        .clipped()
        .overlay { ProgressView().tint(LanjingTheme.accent) }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("正在加载\(topic.title)壁纸")
    }

    private func status(_ message: String) -> some View {
        VStack(spacing: 2) {
            Text(message).font(.footnote).foregroundStyle(.secondary)
                .multilineTextAlignment(.center).fixedSize(horizontal: false, vertical: true)
            Button(action: retry) {
                Label("重试", systemImage: "arrow.clockwise")
                    .font(.subheadline.weight(.medium)).frame(minHeight: 44)
            }
            .accessibilityLabel("重新加载\(topic.title)壁纸")
            .accessibilityIdentifier("discover.retry.\(topic.id)")
        }
        .padding(.horizontal, layout.inset)
        .frame(maxWidth: .infinity)
    }
}
