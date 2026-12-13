import Foundation
import SwiftUI
import UniformTypeIdentifiers

// Every device records only its own safe IDs. No credentials, image URLs,
// account identifiers or local filesystem paths are exchanged.
struct DriveIndex: Codable, Equatable {
    let version: Int
    let ids: [String]

    init(wallpapers: [Wallpaper]) {
        version = 1
        var seen = Set<String>()
        ids = wallpapers.compactMap { item in
            guard item.isSFW, Self.valid(item.id), seen.insert(item.id).inserted else { return nil }
            return item.id
        }
    }

    static func valid(_ id: String) -> Bool {
        id.utf8.count == 6 && id.utf8.allSatisfy { (48...57).contains($0) || (97...122).contains($0) }
    }
    static func decode(_ data: Data) throws -> [String] {
        guard data.count < 524288 else { throw CocoaError(.fileReadTooLarge) }
        let value = try JSONDecoder().decode(Self.self, from: data)
        guard value.version == 1, value.ids.count <= 40000, value.ids.allSatisfy(valid) else {
            throw CocoaError(.fileReadCorruptFile)
        }
        return value.ids
    }
    static func pending(_ remote: [String], excluding local: [Wallpaper], ignored: Set<String>) -> [String] {
        var seen = Set(local.map(\.id)).union(ignored)
        return remote.filter { valid($0) && seen.insert($0).inserted }
    }
}

private actor DriveDirectory {
    func exchange(_ bookmark: Data, shard: UUID, index: DriveIndex) throws -> [String] {
        var stale = false
        let root = try URL(resolvingBookmarkData: bookmark, options: [], relativeTo: nil, bookmarkDataIsStale: &stale)
        guard !stale, root.isFileURL, root.startAccessingSecurityScopedResource() else {
            throw CocoaError(.fileReadNoPermission)
        }
        defer { root.stopAccessingSecurityScopedResource() }
        try Task.checkCancellation()
        let coordinator = NSFileCoordinator()
        let own = root.appendingPathComponent("Lanjing-\(shard.uuidString).json")
        let bytes = try JSONEncoder().encode(index)
        _ = try DriveIndex.decode(bytes)
        var failure: NSError?
        var issue: Error?
        coordinator.coordinate(writingItemAt: own, options: .forReplacing, error: &failure) { url in
            do {
                try Task.checkCancellation()
                if FileManager.default.fileExists(atPath: url.path) {
                    let info = try url.resourceValues(forKeys: [.isSymbolicLinkKey, .fileSizeKey, .isRegularFileKey])
                    guard info.isSymbolicLink != true, info.isRegularFile == true, (info.fileSize ?? Int.max) < 524288 else {
                        throw CocoaError(.fileWriteUnknown)
                    }
                    if try DriveIndex.decode(Data(contentsOf: url)) == index.ids { return }
                }
                try bytes.write(to: url, options: .atomic)
            } catch { issue = error }
        }
        if let failure { throw failure }
        if let issue { throw issue }
        var remote: [String] = []
        let otherFiles = try FileManager.default.contentsOfDirectory(at: root, includingPropertiesForKeys: nil, options: [.skipsHiddenFiles]).filter { url in
            let name = url.lastPathComponent
            return name != own.lastPathComponent && name.hasPrefix("Lanjing-") && name.hasSuffix(".json") && name.count == 49 && UUID(uuidString: String(name.dropFirst(8).dropLast(5))) != nil
        }
        guard otherFiles.count <= 32 else { throw CocoaError(.fileReadTooLarge) }
        for item in otherFiles {
            try Task.checkCancellation()
            coordinator.coordinate(readingItemAt: item, options: [], error: &failure) { url in
                do {
                    let info = try url.resourceValues(forKeys: [.isSymbolicLinkKey, .fileSizeKey, .isRegularFileKey])
                    guard info.isSymbolicLink != true, info.isRegularFile == true, (info.fileSize ?? Int.max) < 524288 else {
                        throw CocoaError(.fileReadCorruptFile)
                    }
                    let data = try Data(contentsOf: url)
                    remote.append(contentsOf: try DriveIndex.decode(data))
                } catch { issue = error }
            }
            if let failure { throw failure }
            if let issue { throw issue }
        }
        return remote
    }
}

@MainActor
final class FavoritesDrive: ObservableObject {
    private static let key = "drive.folder.v1"
    private static let ignoreKey = "drive.ignore.v1"
    private static let deviceKey = "drive.shard.v1"
    private let files = DriveDirectory()
    @Published private(set) var enabled = UserDefaults.standard.data(forKey: FavoritesDrive.key) != nil
    @Published private(set) var message = ""
    @Published private(set) var busy = false
    private var session: Task<Void, Never>?
    private var token = UUID()
    private var importResult: Set<String>?

    func connect(_ folder: URL, favorites: FavoritesStore) {
        guard folder.startAccessingSecurityScopedResource() else { message = "无法访问此文件夹。"; return }
        defer { folder.stopAccessingSecurityScopedResource() }
        do {
            let bookmark = try folder.bookmarkData(options: .minimalBookmark, includingResourceValuesForKeys: nil, relativeTo: nil)
            UserDefaults.standard.set(bookmark, forKey: Self.key)
            enabled = true
            refresh(favorites)
        } catch { message = "未能记住此文件夹，请重新选择。" }
    }

    func disable() {
        session?.cancel(); token = UUID(); busy = false; enabled = false
        UserDefaults.standard.removeObject(forKey: Self.key)
        message = "已停止同步。文件夹中的记录和本机收藏均保留。"
    }

    func changed(from old: [Wallpaper], to new: [Wallpaper], favorites: FavoritesStore) {
        guard enabled else { return }
        let previous = Set(DriveIndex(wallpapers: old).ids)
        let current = Set(DriveIndex(wallpapers: new).ids)
        guard previous != current else { return }
        let defaults = UserDefaults.standard
        var ignored = Set(defaults.stringArray(forKey: Self.ignoreKey) ?? [])
        ignored.formUnion(previous.subtracting(current))
        ignored.subtract(current)
        defaults.set(Array(ignored), forKey: Self.ignoreKey)
        if current != importResult { refresh(favorites) }
        importResult = nil
    }

    func refresh(_ favorites: FavoritesStore) {
        let defaults = UserDefaults.standard
        guard enabled, let bookmark = defaults.data(forKey: Self.key), favorites.errorMessage == nil else { return }
        let shard = defaults.string(forKey: Self.deviceKey).flatMap(UUID.init(uuidString:)) ?? UUID()
        defaults.set(shard.uuidString, forKey: Self.deviceKey)
        session?.cancel()
        let key = UUID(); token = key
        busy = true
        message = "正在合并安全收藏…"
        session = Task {
            defer { if token == key { busy = false } }
            do {
                try await Task.sleep(for: .milliseconds(700))
                let index = DriveIndex(wallpapers: favorites.wallpapers)
                let remote = try await files.exchange(bookmark, shard: shard, index: index)
                try Task.checkCancellation()
                let ignored = Set(defaults.stringArray(forKey: Self.ignoreKey) ?? []).union(BlockedWallpaperStore.shared.ids)
                let pending = DriveIndex.pending(remote, excluding: favorites.wallpapers, ignored: ignored)
                var additions = [Wallpaper]()
                var skipped = Set<String>()
                for id in pending.prefix(12) {
                    try Task.checkCancellation()
                    do {
                        let item = try await WallhavenAPI.shared.detail(id: id, access: .publicOnly)
                        guard item.id == id, item.isSFW else { continue }
                        additions.append(item)
                    } catch WallhavenAPIError.notFound { skipped.insert(id) }
                      catch WallhavenAPIError.unsafeContent { skipped.insert(id) }
                      catch WallhavenAPIError.forbidden { skipped.insert(id) }
                      catch { break }
                }
                try Task.checkCancellation()
                guard token == key && enabled else { return }
                var exclusions = Set(defaults.stringArray(forKey: Self.ignoreKey) ?? [])
                exclusions.formUnion(skipped)
                defaults.set(Array(exclusions), forKey: Self.ignoreKey)
                let safe = additions.filter { !BlockedWallpaperStore.shared.contains($0.id) && !exclusions.contains($0.id) }
                if !safe.isEmpty {
                    importResult = Set(index.ids).union(safe.map(\.id))
                    favorites.addPublic(safe)
                }
                if favorites.errorMessage != nil { message = "本机收藏无法写入。"; return }
                let more = max(0, pending.count - safe.count - skipped.count)
                message = more == 0 ? "已合并，本次新增 \(safe.count) 张。" : "已新增 \(safe.count) 张。还有 \(more) 张待核验，稍后可继续。"
            } catch {
                guard token == key, !Task.isCancelled else { return }
                message = "未能访问同步文件。请确认文件夹可用，必要时关闭后重新选择。"
            }
        }
    }
}

struct DriveSettingsView: View {
    @EnvironmentObject private var drive: FavoritesDrive
    @EnvironmentObject private var favorites: FavoritesStore
    @State private var picker = false
    @State private var warning = false
    var body: some View {
        List {
            Section {
                if drive.enabled {
                    Button("立即合并") { drive.refresh(favorites) }.disabled(drive.busy)
                    Button("停止同步", role: .destructive) { drive.disable() }
                } else {
                    Button("选择文件夹并开启") { warning = true }
                }
                if !drive.message.isEmpty { Text(drive.message).foregroundStyle(.secondary) }
            } header: { Text("iCloud 云盘") } footer: {
                Text("在各台设备上选择同一个私有 iCloud 云盘文件夹。文件夹由系统同步；选“我的 iPhone”只写本地，不会跨设备。")
            }
            Section("同步范围") {
                Text("仅写入安全壁纸编号，不包含图片、密钥或敏感收藏。请勿使用共享文件夹。")
                Text("打开应用、返回前台或更改收藏时自动合并。每批最多从原站验证 12 张，也可手动继续。取消收藏只影响本机，不删除其他设备的记录。")
            }
        }
        .navigationTitle("同步收藏").navigationBarTitleDisplayMode(.inline)
        .confirmationDialog("将本机安全收藏的编号写入你选择的文件夹，并合并其他设备的安全收藏？", isPresented: $warning, titleVisibility: .visible) {
            Button("继续选择私有文件夹") { picker = true }
            Button("取消", role: .cancel) { }
        }
        .fileImporter(isPresented: $picker, allowedContentTypes: [.folder]) { result in
            if let url = try? result.get() { drive.connect(url, favorites: favorites) }
        }
    }
}
