import XCTest
import SwiftUI
@testable import Lanjing

final class LanjingAppTests: XCTestCase {
    func testFourRootTabsPlusNativeSearch() {
        XCTAssertEqual(LanjingRootTab.allCases, [.home, .discover, .favorites, .settings])
    }

    func testWidgetLinks() {
        XCTAssertEqual(WidgetLink(URL(string: "lanjing://wallpaper/abc456")!)?.id, "abc456")
        for url in ["lanjing://wallpaper/a", "lanjing://wallpaper/abc456?next=other", "lanjing://other/abc456", "lanjing://wallpaper/ab/abc456", "https://wallpaper/abc456", "lanjing://wallpaper/abc456#x"] {
            XCTAssertNil(WidgetLink(URL(string: url)!))
        }
    }

    func testEditorAperture() {
        let size = CGSize(width: 2200, height: 1100)
        let crop = EditorCrop().pixels(size, ratio: 1)
        XCTAssertEqual(crop, CGRect(x: 550, y: 0, width: 1100, height: 1100))
        XCTAssertEqual(EditorCrop().pixels(size, ratio: 2), CGRect(origin: .zero, size: size))
    }

    func testEditorGestureNeverExposesOutsidePixels() {
        let size = CGSize(width: 3000, height: 2000)
        for ratio: CGFloat in [0.43, 396.0 / 484, 1, 1.5, 2.4] {
            for dx in [-12000, 0, 12000] {
                let crop = EditorCrop().moved(size, ratio: ratio, scale: 10, anchor: .topLeading,
                                               translation: CGSize(width: dx, height: -dx), frame: size)
                XCTAssertEqual(crop.zoom, 8)
                XCTAssertTrue(CGRect(origin: .zero, size: size).contains(crop.pixels(size, ratio: ratio)))
            }
        }
    }
}
