import XCTest

final class LanjingUITests: XCTestCase {
    @MainActor func testIndependentNavigation() {
        let app = XCUIApplication()
        app.launchArguments = ["-AppleLanguages", "(zh-Hans)", "-welcome.v1", "YES", "--lanjing-test-presentation"]
        app.launch()
        let tabs = app.tabBars.firstMatch
        XCTAssertTrue(tabs.waitForExistence(timeout: 20))
        for name in ["发现", "收藏", "设置", "首页"] {
            let button = tabs.buttons[name].firstMatch
            XCTAssertTrue(button.waitForExistence(timeout: 8))
            button.tap()
            XCTAssertTrue(button.isSelected)
        }
    }

    #if DEBUG && targetEnvironment(simulator)
    @MainActor func testSearchTabReturn() throws {
        guard #available(iOS 26.0, *) else { throw XCTSkip("Native tab reselect") }
        continueAfterFailure = false
        let app = XCUIApplication()
        app.launchArguments = ["-AppleLanguages", "(zh-Hans)", "-welcome.v1", "YES",
                               "--lanjing-test-presentation", "--lanjing-preview-search"]
        app.launch()
        let field = app.descendants(matching: .any)["search.field"].firstMatch
        XCTAssertTrue(field.wait(for: \.isHittable, toEqual: true, timeout: 20))
        for word in ["nature", "cosplay"] {
            let suggestion = app.buttons["search.suggestion.\(word)"].firstMatch
            XCTAssertTrue(suggestion.wait(for: \.isHittable, toEqual: true, timeout: 10))
            suggestion.tap()
            let results = app.scrollViews["collection.screen"].firstMatch
            XCTAssertTrue(results.waitForExistence(timeout: 15))
            let button = app.tabBars.buttons.matching(NSPredicate(format: "identifier == %@ OR label IN %@",
                "navigation.search", ["搜索", "搜索壁纸", "Search"])).firstMatch
            XCTAssertTrue(button.wait(for: \.isHittable, toEqual: true, timeout: 12))
            button.tap()
            XCTAssertTrue(app.buttons["search.history.\(word)"].firstMatch.wait(for: \.isHittable, toEqual: true, timeout: 12))
            XCTAssertTrue(field.wait(for: \.isHittable, toEqual: true, timeout: 10))
            XCTAssertGreaterThan(field.frame.width, app.frame.width * 0.53)
            XCTAssertGreaterThan(field.frame.midY, app.frame.midY)
            XCTAssertFalse(app.keyboards.firstMatch.exists)
        }
        field.tap()
        field.typeText("7")
        XCTAssertEqual(field.value as? String, "7")
    }

    @MainActor func testDetailMotion() throws {
        guard #available(iOS 26.0, *) else { throw XCTSkip("Requires the native search dock") }
        continueAfterFailure = false
        let app = XCUIApplication()
        app.launchArguments = ["-AppleLanguages", "(zh-Hans)", "-welcome.v1", "YES",
                               "--lanjing-test-presentation", "--lanjing-preview-search"]
        app.launch()

        let field = app.descendants(matching: .any)["search.field"].firstMatch
        let keyboard = app.keyboards.firstMatch
        XCTAssertTrue(field.wait(for: \.isHittable, toEqual: true, timeout: 15))
        XCTAssertFalse(keyboard.exists)
        field.tap()
        field.typeText("nature\n")
        let card = app.scrollViews["collection.screen"].buttons["wallpaper.qa0000"].firstMatch
        XCTAssertTrue(card.wait(for: \.isHittable, toEqual: true, timeout: 15))
        card.tap()

        let preview = app.images["detail.preview"].firstMatch
        XCTAssertTrue(preview.waitForExistence(timeout: 15))
        func checkChrome(_ visible: Bool) {
            for id in ["detail.backToSearch", "detail.back", "detail.zoom", "detail.save", "detail.relatedHandle"] {
                let button = app.buttons[id].firstMatch
                XCTAssertTrue(button.wait(for: \.isHittable, toEqual: visible, timeout: 6),
                              "\(id) should be hittable: \(visible)")
            }
        }
        checkChrome(true)
        let original = preview.frame
        XCTAssertFalse(original.isEmpty)
        // Tap inside the viewport, not the possibly cropped image bounds.
        let artwork = app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.45))
        // Do not stop collecting native dock evidence on a chrome assertion.
        continueAfterFailure = true
        for visible in [false, true] {
            artwork.tap()
            checkChrome(visible)
            XCTAssertTrue(preview.exists)
            let frame = preview.frame
            XCTAssertEqual(frame.minX, original.minX, accuracy: 2)
            XCTAssertEqual(frame.minY, original.minY, accuracy: 2)
            XCTAssertEqual(frame.width, original.width, accuracy: 2)
            XCTAssertEqual(frame.height, original.height, accuracy: 2)
        }

        app.buttons["detail.backToSearch"].firstMatch.tap()
        XCTAssertTrue(app.buttons["search.history.nature"].firstMatch.wait(for: \.isHittable, toEqual: true, timeout: 12))
        XCTAssertTrue(field.wait(for: \.isHittable, toEqual: true, timeout: 10))
        let dock = field.frame, screen = app.frame
        XCTAssertGreaterThan(dock.midY, screen.midY)
        XCTAssertGreaterThan(dock.width, screen.width * 0.53)
        XCTAssertFalse(app.buttons["search.submit"].firstMatch.isHittable)
        XCTAssertFalse(app.keyboards.firstMatch.exists)
        field.tap()
        field.typeText("7")
        XCTAssertEqual(field.value as? String, "7")
    }
    #endif
}
