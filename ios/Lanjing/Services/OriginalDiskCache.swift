import CryptoKit
import Foundation
import ImageIO

/// Only verified, encoded originals belong here. Each entry is one atomic file;
/// the name binds its URL key to a content digest, and mtime records last use.
actor OriginalDiskCache {
    static let shared = OriginalDiskCache(directory: URL.cachesDirectory
        .appendingPathComponent("LanjingOriginals-v1", isDirectory: true))

    typealias Download = (file: URL, cacheable: Bool)
    private let directory: URL
    private let capacity: Int64
    private let manager = FileManager.default
    private var generation: UInt64 = 0

    init(directory: URL, capacity: Int64 = 512 * 1024 * 1024) {
        self.directory = directory
        self.capacity = max(0, capacity)
    }

    func byteCount() -> Int64 {
        entries().reduce(0) { $0 + $1.size }
    }

    func clear() {
        // A download started before clearing must not repopulate the directory.
        generation &+= 1
        try? manager.removeItem(at: directory)
    }

    /// The loader retains the pipeline's transport, validation and cancellation
    /// semantics. Both paths transfer ownership of a unique temporary file.
    func file(for url: URL, load: @Sendable () async throws -> Download) async throws -> URL {
        try Task.checkCancellation()
        let key = Self.key(for: url)
        if let key, let file = try cachedCopy(key: key) {
            return try checkedFile(file)
        }
        let started = generation
        try Task.checkCancellation()
        let download = try await load()
        if let key, download.cacheable, started == generation, !Task.isCancelled {
            // Storage pressure or an unavailable cache must never lose a good download.
            try? store(download.file, key: key)
        }
        return try checkedFile(download.file)
    }

    private func checkedFile(_ file: URL) throws -> URL {
        if Task.isCancelled {
            try? manager.removeItem(at: file)
            throw CancellationError()
        }
        return file
    }

    private static func key(for url: URL) -> String? {
        guard let parts = URLComponents(url: url, resolvingAgainstBaseURL: true),
              parts.scheme?.lowercased() == "https", parts.host?.lowercased() == "w.wallhaven.cc",
              parts.user == nil, parts.password == nil, parts.port == nil,
              parts.query == nil, parts.fragment == nil else { return nil }
        let path = parts.percentEncodedPath
        guard path.range(of: #"^/full/([a-zA-Z0-9]{2})/wallhaven-\1[a-zA-Z0-9]{4}\.(jpg|jpeg|png|webp|gif|heic|heif)$"#,
                         options: .regularExpression) != nil else { return nil }
        return digest(Data(path.utf8))
    }

    private static func digest(_ data: Data) -> String {
        SHA256.hash(data: data).map { String(format: "%02x", $0) }.joined()
    }

    private func cachedCopy(key: String) throws -> URL? {
        guard let names = try? manager.contentsOfDirectory(atPath: directory.path),
              let name = names.first(where: { $0.hasPrefix(key + "-") }) else { return nil }
        let source = directory.appendingPathComponent(name)
        guard let data = try? bytes(at: source),
              source.deletingPathExtension().lastPathComponent == key + "-" + Self.digest(data),
              Self.extensions.contains(source.pathExtension) else {
            try? manager.removeItem(at: source)
            return nil
        }
        try Task.checkCancellation()
        let copy = manager.temporaryDirectory.appendingPathComponent("lanjing-image-\(UUID().uuidString)")
            .appendingPathExtension(source.pathExtension)
        do {
            try data.write(to: copy)
        } catch {
            try? manager.removeItem(at: copy)
            // A valid hit must not burn bandwidth if the temporary volume is full.
            throw ImagePipelineError.localFile
        }
        try? manager.setAttributes([.modificationDate: Date()], ofItemAtPath: source.path)
        return copy
    }

    private static let extensions: Set<String> = ["jpg", "jpeg", "png", "webp", "gif", "heic", "heif"]

    private func bytes(at file: URL) throws -> Data {
        let info = try file.resourceValues(forKeys: [.isRegularFileKey, .fileSizeKey, .isSymbolicLinkKey])
        guard info.isRegularFile == true, info.isSymbolicLink != true, let size = info.fileSize,
              size > 0, Int64(size) <= min(capacity, ImagePipeline.maximumDownloadBytes) else {
            throw ImagePipelineError.invalidImage
        }
        let data = try Data(contentsOf: file, options: .mappedIfSafe)
        guard data.count == size else { throw ImagePipelineError.invalidImage }
        return data
    }

    private func store(_ file: URL, key: String) throws {
        let data = try bytes(at: file)
        // ImageIO can accept truncated bodies with a readable header. Check
        // the end marker as well for the two common Wallhaven formats.
        switch file.pathExtension {
        case "jpg", "jpeg": guard data.suffix(2).elementsEqual([0xff, 0xd9]) else { return }
        case "png": guard data.suffix(8).elementsEqual([0x49, 0x45, 0x4e, 0x44, 0xae, 0x42, 0x60, 0x82]) else { return }
        default: break
        }
        let options = [kCGImageSourceShouldCache: false] as CFDictionary
        guard Self.extensions.contains(file.pathExtension),
              let source = CGImageSourceCreateWithData(data as CFData, options),
              CGImageSourceGetCount(source) > 0,
              CGImageSourceGetStatus(source) == .statusComplete,
              CGImageSourceGetStatusAtIndex(source, 0) == .statusComplete else { return }
        let name = key + "-" + Self.digest(data) + "." + file.pathExtension
        try Task.checkCancellation()
        try manager.createDirectory(at: directory, withIntermediateDirectories: true)
        let destination = directory.appendingPathComponent(name)
        try data.write(to: destination, options: .atomic)

        // Never evict a good entry before the new write succeeds. Another
        // request may have filled the same key while we awaited the network.
        let old = entries().filter { $0.url.lastPathComponent != name }
        var total = old.reduce(Int64(data.count)) { $0 + $1.size }
        for entry in old.sorted(by: { $0.date < $1.date }) {
            if entry.url.lastPathComponent.hasPrefix(key + "-") || total > capacity {
                do {
                    try manager.removeItem(at: entry.url)
                    total -= entry.size
                } catch { continue }
            }
        }
    }

    private func entries() -> [(url: URL, size: Int64, date: Date)] {
        let keys: Set<URLResourceKey> = [.isRegularFileKey, .fileSizeKey, .contentModificationDateKey]
        let urls = try? manager.contentsOfDirectory(at: directory, includingPropertiesForKeys: Array(keys))
        return (urls ?? []).compactMap { url in
            guard let info = try? url.resourceValues(forKeys: keys), info.isRegularFile == true,
                  let size = info.fileSize else { return nil }
            return (url, Int64(size), info.contentModificationDate ?? .distantPast)
        }
    }
}
