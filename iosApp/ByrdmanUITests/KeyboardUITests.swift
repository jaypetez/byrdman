import XCTest

/// A stage played with a hardware keyboard on the simulator (#37): no autopilot, no touches until the end. Space
/// starts the run and jumps, Up and W jump, Down and S slide, Right throws, Esc pauses and resumes. While keys are
/// used the touch buttons are hidden; a tap brings them back. The status line says what the game saw.
final class KeyboardUITests: XCTestCase {
    private var app: XCUIApplication!

    override func setUpWithError() throws {
        continueAfterFailure = false
        // Only when needed: the other tests leave it landscape, and setting it again can time out on the iPhone.
        if XCUIDevice.shared.orientation != .landscapeLeft { XCUIDevice.shared.orientation = .landscapeLeft }
        app = XCUIApplication()
    }

    private var status: String { app.otherElements["status"].firstMatch.label }

    private func waitFor(_ text: String, timeout: TimeInterval, file: StaticString = #filePath, line: UInt = #line) {
        let status = app.otherElements["status"].firstMatch
        let e = expectation(for: NSPredicate(format: "label CONTAINS %@", text), evaluatedWith: status)
        let r = XCTWaiter().wait(for: [e], timeout: timeout)
        XCTAssertEqual(r, .completed, "never saw \(text); status: \(status.exists ? status.label : "none")", file: file, line: line)
    }

    private func value(_ key: String) -> Int {
        let s = status
        guard let r = s.range(of: " " + key + "=") else { return -1 }
        return Int(s[r.upperBound...].prefix { $0.isNumber }) ?? -1
    }

    /// Waits until the status's number [key] is at least [atLeast].
    private func waitFor(_ key: String, atLeast: Int, timeout: TimeInterval, file: StaticString = #filePath, line: UInt = #line) {
        let deadline = Date().addingTimeInterval(timeout)
        while value(key) < atLeast && Date() < deadline { usleep(200_000) }
        XCTAssertGreaterThanOrEqual(value(key), atLeast, "\(key); status: \(status)", file: file, line: line)
    }

    private func shot(_ name: String) {
        let a = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        a.name = UIDevice.current.name.replacingOccurrences(of: " ", with: "_") + "-" + name
        a.lifetime = .keepAlways
        add(a)
    }

    private func key(_ k: XCUIKeyboardKey) { app.typeKey(k, modifierFlags: []) }
    private func key(_ k: String) { app.typeKey(k, modifierFlags: []) }

    func testAStagePlayedWithTheKeyboard() {
        app.launchArguments = ["-resetSaves", "-stage", "1-1", "-speed", "1"]
        app.launch()
        waitFor("screen=Playing stage=1-1 paused=0", timeout: 30)
        sleep(1)
        XCTAssertEqual(value("hidden"), 0, status)
        shot("keys-before")

        // Space: the first tap starts the run, and the touch buttons hide.
        key(.space)
        waitFor("hidden=1", timeout: 10)
        waitFor("drawn=0", timeout: 10)
        sleep(2)
        shot("keys-playing")

        // Jumps from Space, Up and W, a second apart (each lands first; twice round, as a respawn eats some).
        let jumps = value("jumps")
        for k in [XCUIKeyboardKey.space.rawValue, XCUIKeyboardKey.upArrow.rawValue, "w"] + [XCUIKeyboardKey.space.rawValue, XCUIKeyboardKey.upArrow.rawValue, "w"] {
            key(k)
            sleep(1)
        }
        waitFor("jumps", atLeast: jumps + 3, timeout: 10)

        // Slides from Down and S.
        // A slide starts only on the ground, so a few tries.
        let slides = value("slides")
        for k in [XCUIKeyboardKey.downArrow.rawValue, "s", XCUIKeyboardKey.downArrow.rawValue, "s", XCUIKeyboardKey.downArrow.rawValue, "s"] {
            key(k)
            sleep(1)
        }
        waitFor("slides", atLeast: slides + 2, timeout: 10)
        key(.rightArrow) // a throw (if the bird has seeds; the shared tests check it lands)

        // Esc pauses; the pause menu shows its buttons.
        key(.escape)
        waitFor("paused=1", timeout: 10)
        XCTAssertGreaterThan(value("drawn"), 0, status)
        shot("keys-paused")
        // Esc again resumes (after the countdown the run goes on) with the buttons still hidden.
        key(.escape)
        waitFor("paused=0", timeout: 10)
        waitFor("drawn=0", timeout: 10)

        // Keep playing by keyboard for a while: the run moves on.
        sleep(4)
        let ticks = value("ticks")
        for i in 0..<12 {
            key(i % 3 == 2 ? XCUIKeyboardKey.downArrow.rawValue : XCUIKeyboardKey.space.rawValue)
            sleep(1)
        }
        XCTAssertTrue(status.contains("screen=Playing stage=1-1") || status.contains("screen=Results stage=1-1"), status)
        XCTAssertGreaterThan(value("ticks"), ticks, "the run went on: \(status)")
        XCTAssertTrue(status.contains("runs=1"), "the same run: \(status)")
        shot("keys-later")

        // A touch brings the touch buttons back.
        if status.contains("screen=Playing") {
            app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.7)).tap()
            waitFor("hidden=0", timeout: 10)
            shot("keys-touched")
        }
    }
}
