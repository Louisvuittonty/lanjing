import Foundation
import XCTest
@testable import Lanjing

final class OriginalDiskCacheTests: XCTestCase {
    private let directory = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
    private let a = URL(string: "https://w.wallhaven.cc/full/ab/wallhaven-ab1234.png")!
    private let png = Data(base64Encoded: "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR4nGPgEpH7DwABpAE8k4sOtwAAAABJRU5ErkJggg==")!

    override func tearDown() {
        try? FileManager.default.removeItem(at: directory)
        super.tearDown()
    }

    private func fetch(_ cache: OriginalDiskCache, _ url: URL, hit: Bool) async throws -> URL {
        let original = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString + ".png")
        defer { try? FileManager.default.removeItem(at: original) }
        let file = try await cache.file(for: url) { [png] in
            if hit { XCTFail("Unexpected second load"); throw ImagePipelineError.network }
            try png.write(to: original)
            return (original, true)
        }
        defer { if file != original { try? FileManager.default.removeItem(at: file) } }
        XCTAssertEqual(file != original, hit)
        XCTAssertEqual(try Data(contentsOf: file), png)
        XCTAssertEqual(file.pathExtension, "png")
        return file
    }

    func testColdLaunchReusesBytesWithoutLoadingAndClearLeavesCopiesAlone() async throws {
        let first = try await fetch(OriginalDiskCache(directory: directory), a, hit: false)
        XCTAssertFalse(FileManager.default.fileExists(atPath: first.path))
        let relaunched = OriginalDiskCache(directory: directory)
        let size = await relaunched.byteCount()
        XCTAssertEqual(size, Int64(png.count))
        let second = try await fetch(relaunched, a, hit: true)
        XCTAssertNotEqual(first, second)
        XCTAssertFalse(FileManager.default.fileExists(atPath: second.path))
        let third = try await relaunched.file(for: a) { throw ImagePipelineError.network }
        defer { try? FileManager.default.removeItem(at: third) }
        XCTAssertNotEqual(second, third)
        await relaunched.clear()
        let empty = await relaunched.byteCount()
        XCTAssertEqual(empty, 0)
        XCTAssertEqual(try Data(contentsOf: third), png)
        _ = try await fetch(relaunched, a, hit: false)
    }

    func testCapacityEvictsLeastRecentlyUsedAcrossLaunches() async throws {
        let b = URL(string: "https://w.wallhaven.cc/full/ab/wallhaven-ab1235.png")!
        let c = URL(string: "https://w.wallhaven.cc/full/ab/wallhaven-ab1236.png")!
        let limit = Int64(png.count * 2)
        let cache = OriginalDiskCache(directory: directory, capacity: limit)
        _ = try await fetch(cache, a, hit: false)
        _ = try await fetch(cache, b, hit: false)
        // Backdate both so the next touch wins even on a coarse clock.
        for path in try FileManager.default.contentsOfDirectory(atPath: directory.path) {
            try FileManager.default.setAttributes([.modificationDate: Date(timeIntervalSince1970: 1000)],
                                                  ofItemAtPath: directory.appendingPathComponent(path).path)
        }
        _ = try await fetch(cache, a, hit: true)
        let next = OriginalDiskCache(directory: directory, capacity: limit)
        _ = try await fetch(next, c, hit: false)
        let size = await next.byteCount()
        XCTAssertEqual(size, limit)
        _ = try await fetch(next, a, hit: true)
        _ = try await fetch(next, c, hit: true)
        _ = try await fetch(next, b, hit: false)
    }

    func testTruncationAndSameLengthCorruptionCauseRefetch() async throws {
        let cache = OriginalDiskCache(directory: directory)
        _ = try await fetch(cache, a, hit: false)
        var changed = png
        changed[45] ^= 1
        for bad in [Data(), Data(png.prefix(32)), changed] {
            let files = try FileManager.default.contentsOfDirectory(at: directory, includingPropertiesForKeys: nil)
            XCTAssertEqual(files.count, 1)
            try bad.write(to: XCTUnwrap(files.first))
            _ = try await fetch(cache, a, hit: false)
            _ = try await fetch(cache, a, hit: true)
        }
    }

    func testOnlyCleanOfficialOriginalURLsParticipate() async throws {
        let cache = OriginalDiskCache(directory: directory)
        for raw in [a.absoluteString + "?apikey=test", a.absoluteString + "#secret",
                    "https://th.wallhaven.cc/full/ab/wallhaven-ab1234.png",
                    "https://w.wallhaven.cc/thumb/ab/wallhaven-ab1234.png",
                    "https://w.wallhaven.cc.example.org/full/ab/wallhaven-ab1234.png",
                    "http://w.wallhaven.cc/full/ab/wallhaven-ab1234.png"] {
            _ = try await fetch(cache, XCTUnwrap(URL(string: raw)), hit: false)
        }
        let size = await cache.byteCount()
        XCTAssertEqual(size, 0)
    }

    func testUnwritableDirectoryDoesNotLoseDownload() async throws {
        try Data([1]).write(to: directory)
        _ = try await fetch(OriginalDiskCache(directory: directory), a, hit: false)
        XCTAssertEqual(try Data(contentsOf: directory), Data([1]))
    }

    func testClearDuringLoadPreventsLateWrite() async throws {
        let cache = OriginalDiskCache(directory: directory)
        let file = try await cache.file(for: a) { [png] in
            await cache.clear()
            let file = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString + ".png")
            try png.write(to: file)
            return (file, true)
        }
        defer { try? FileManager.default.removeItem(at: file) }
        let size = await cache.byteCount()
        XCTAssertEqual(size, 0)
        XCTAssertEqual(try Data(contentsOf: file), png)
    }
}
