import XCTest
@testable import Lanjing

final class DriveIndexTests: XCTestCase {
    private func item(_ id: String, _ purity: String = "sfw") -> Wallpaper {
        let url = URL(string: "https://example.invalid/unused")!
        return Wallpaper(id: id, path: url, thumbs: WallpaperThumbs(large: url, original: url, small: url), purity: purity)
    }

    func testOnlyPublicIDsWritten() throws {
        let index = DriveIndex(wallpapers: [item("abc123"), item("abc123"), item("def456", "nsfw"), item("123abc", "sketchy"), item("invalid")])
        let data = try JSONEncoder().encode(index)
        XCTAssertEqual(try DriveIndex.decode(data), ["abc123"])
        XCTAssertFalse(String(decoding: data, as: UTF8.self).contains("example"))
    }
    func testNoReimportOfIgnoredOrExistingIDs() {
        XCTAssertEqual(DriveIndex.pending(["abc123", "abc123", "def456", "ijk987"], excluding: [item("ijk987")], ignored: ["def456"]), ["abc123"])
    }
    func testRejectsMalformedOrOversizeFile() {
        for data in [Data(repeating: 0, count: 600000), Data(#"{"ids":["/bad.."],"version":1}"#.utf8), Data(#"{"ids":[],"version":7}"#.utf8)] {
            XCTAssertThrowsError(try DriveIndex.decode(data))
        }
    }
    @MainActor func testAdditionsKeepExistingFavoritesAndSkipSensitive() throws {
        let url = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString + ".json")
        defer { try? FileManager.default.removeItem(at: url) }
        let store = FavoritesStore(fileURL: url)
        store.toggle(item("abc123"))
        store.addPublic([item("def456"), item("abc123"), item("noo123", "nsfw")])
        XCTAssertEqual(FavoritesStore(fileURL: url).wallpapers.map(\.id), ["def456", "abc123"])
    }
}
