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
}
