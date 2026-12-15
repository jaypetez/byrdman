import XCTest
import GameController
import ByrdmanEngine
@testable import Byrdman

/// The app keeps the screen on while it is played (#98). When it may sleep is GameHost's rule (the JVM's
/// GameHostKeepAwakeTest); these check that UIKit gets the answer, and that the app tells the host of input.
final class IdleTimerTests: XCTestCase {
    private var nanos: Int64 = 1_000_000_000_000

    private func step(_ game: IosGame, seconds: Double) {
        nanos += Int64(seconds * 1_000_000_000)
        game.step(nanos: nanos, width: 2556, height: 1179, scale: 3, safeLeft: 0, safeTop: 0, safeRight: 0, safeBottom: 0)
    }

    /// Leaves [game] alone for 5 minutes and a bit, so its screen may sleep.
    private func leaveAlone(_ game: IosGame, file: StaticString = #filePath, line: UInt = #line) {
        step(game, seconds: 0.016)
        step(game, seconds: 301)
        XCTAssertFalse(game.keepAwake, "idle for 5 minutes", file: file, line: line)
    }

    func testTheRunningGameKeepsTheScreenOn() throws {
        let windows = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.flatMap { $0.windows }
        let vc = try XCTUnwrap(windows.compactMap { $0.rootViewController as? GameViewController }.first, "the app's own game")
        vc.becameActive() // the tests before this one may have left it idle for 5 minutes
        // Put back to the system's default: only a frame of the app's game can turn it on again.
        UIApplication.shared.isIdleTimerDisabled = false
        let deadline = Date().addingTimeInterval(10)
        while !UIApplication.shared.isIdleTimerDisabled && Date() < deadline {
            RunLoop.main.run(until: Date().addingTimeInterval(0.05))
        }
        XCTAssertTrue(UIApplication.shared.isIdleTimerDisabled, "a frame of the game turned the idle timer off")
    }

    func testComingBackToTheAppKeepsTheScreenOnAgain() {
        let vc = GameViewController() // its view isn't loaded, so only this test steps its game
        leaveAlone(vc.game)
        vc.becameActive()
        step(vc.game, seconds: 0.016)
        XCTAssertTrue(vc.game.keepAwake)
    }

    func testAKeyTheGameDoesNotUseKeepsTheScreenOn() {
        let game = IosGame(clock: MachClock(), store: nil)
        let q = Int32(GCKeyCode.keyQ.rawValue)
        XCTAssertFalse(game.isGameKey(usage: q))
        leaveAlone(game)
        XCTAssertFalse(game.keyboardKey(usage: q, down: true, fromUIKit: false))
        step(game, seconds: 0.016)
        XCTAssertTrue(game.keepAwake)
    }

    /// Y and the right stick do nothing in the game. GameController calls their handlers later, on the main queue.
    func testAPadsUnusedButtonAndStickKeepTheScreenOn() throws {
        let game = IosGame(clock: MachClock(), store: nil)
        let controllers = Controllers(game: game)
        defer { withExtendedLifetime(controllers) {} } // the pad holds it weakly (#92)
        let pad = GCController.withExtendedGamepad()
        controllers.connect(pad)
        let gp = try XCTUnwrap(pad.extendedGamepad)
        for (what, act) in [("Y", { gp.buttonY.setValue(1) }), ("the right stick", { gp.rightThumbstick.setValueForXAxis(0, yAxis: 1) })] {
            leaveAlone(game)
            act()
            let deadline = Date().addingTimeInterval(5)
            while !game.keepAwake && Date() < deadline {
                RunLoop.main.run(until: Date().addingTimeInterval(0.01))
                step(game, seconds: 0.016)
            }
            XCTAssertTrue(game.keepAwake, what)
        }
    }
}
