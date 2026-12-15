import XCTest
@testable import Byrdman

/// The app keeps the screen on while it is played (#98). When it may sleep is GameHost's rule (the JVM's
/// GameHostKeepAwakeTest); this checks the running app passes it on to UIKit.
final class IdleTimerTests: XCTestCase {
    func testTheRunningGameKeepsTheScreenOn() {
        // Put back to the system's default: only a frame of the app's own game can turn it on again.
        UIApplication.shared.isIdleTimerDisabled = false
        let deadline = Date().addingTimeInterval(10)
        while !UIApplication.shared.isIdleTimerDisabled && Date() < deadline {
            RunLoop.main.run(until: Date().addingTimeInterval(0.05))
        }
        XCTAssertTrue(UIApplication.shared.isIdleTimerDisabled, "a frame of the game turned the idle timer off")
    }
}
