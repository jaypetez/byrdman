import XCTest
import ByrdmanEngine
@testable import Byrdman

/// A scene can come back to the foreground without becoming active (an iPad window beside another app's
/// focused one, Control Centre or a notification over it): the game must still draw, not stay frozen on
/// its last frame until it is tapped.
final class ForegroundTests: XCTestCase {
    /// The controller's display link. It is private: read it by reflection, so the app needs no hook.
    private func displayLink(_ vc: GameViewController, file: StaticString = #filePath, line: UInt = #line) throws -> CADisplayLink {
        let child = Mirror(reflecting: vc).children.first { $0.label == "link" }
        let value = try XCTUnwrap(child?.value, "GameViewController has a stored `link`", file: file, line: line)
        return try XCTUnwrap(value as? CADisplayLink, "viewDidLoad made the display link (Metal is there)", file: file, line: line)
    }

    func testBackInTheForegroundWithoutFocusTheGameStillDraws() throws {
        let vc = GameViewController(store: nil)
        vc.loadViewIfNeeded() // makes the display link, on the main run loop
        defer { vc.disconnected() } // invalidates it, so this controller doesn't step beside the app's own
        let link = try displayLink(vc)
        XCTAssertFalse(link.isPaused, "running after launch")

        vc.resignedActive()     // sceneWillResignActive
        vc.enteredBackground()  // sceneDidEnterBackground
        XCTAssertTrue(link.isPaused, "nothing is drawn in the background")
        vc.enteredForeground()  // sceneWillEnterForeground, and no sceneDidBecomeActive: foreground-inactive

        XCTAssertFalse(link.isPaused, "in the foreground, the display link runs again even before the scene is active")
    }
}
