import XCTest

/// A stage played with a hardware keyboard on the simulator (#37): no autopilot, no touches until the end. Space
/// starts the run and jumps, Up and W jump, Down and S slide, Right throws (Esc: see the note in the test). While keys are
/// used the touch buttons are hidden; a tap brings them back. The status line says what the game saw.
final class KeyboardUITests: XCTestCase {
    private var app: XCUIApplication!

    override func setUpWithError() throws {
        continueAfterFailure = false
        // Only when needed: the other tests leave it landscape, and setting it again can time out on the iPhone.
        turnDevice(.landscapeLeft)
        app = XCUIApplication()
    }

    /// One fresh snapshot of the status line ("none" while the app is swapping the element: it rebuilds it every
    /// few frames while a run ticks, #63). Never asserted on alone: the waits below poll it.
    private var status: String {
        (try? app.otherElements["status"].firstMatch.snapshot())?.label ?? "none"
    }

    /// Polls the status line until [ok] holds or [timeout] passes; fails with the last status seen (#63's pattern).
    @discardableResult
    private func waitUntil(_ what: String, timeout: TimeInterval, file: StaticString = #filePath, line: UInt = #line,
                           _ ok: (String) -> Bool) -> Bool {
        let deadline = Date().addingTimeInterval(timeout)
        var last = "none"
        repeat {
            last = status
            if ok(last) { return true }
            RunLoop.current.run(until: Date().addingTimeInterval(0.25))
        } while Date() < deadline
        last = status
        if ok(last) { return true }
        XCTFail("never saw \(what) in \(Int(timeout))s; status: \(last)", file: file, line: line)
        return false
    }

    private func waitFor(_ text: String, timeout: TimeInterval = 10, file: StaticString = #filePath, line: UInt = #line) {
        waitUntil(text, timeout: timeout, file: file, line: line) { $0.contains(text) }
    }

    private static func value(_ key: String, in s: String) -> Int? {
        guard let r = s.range(of: " " + key + "=") else { return nil }
        return Int(s[r.upperBound...].prefix { $0.isNumber })
    }

    /// The status's number [key], read from a status that has it (polled briefly).
    private func value(_ key: String, file: StaticString = #filePath, line: UInt = #line) -> Int {
        var v = -1
        waitUntil("\(key)=", timeout: 5, file: file, line: line) { s in
            guard let n = Self.value(key, in: s) else { return false }
            v = n
            return true
        }
        return v
    }

    /// Waits until the status's number [key] is at least [atLeast].
    private func waitFor(_ key: String, atLeast: Int, timeout: TimeInterval, file: StaticString = #filePath, line: UInt = #line) {
        waitUntil("\(key) >= \(atLeast)", timeout: timeout, file: file, line: line) { s in (Self.value(key, in: s) ?? -1) >= atLeast }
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
        app.launchArguments = ["-resetSaves", "-silent", "-stage", "1-1", "-speed", "1"]
        app.launch()
        waitFor("screen=Playing stage=1-1 paused=0", timeout: 30)
        // The turn in setUp may have gone unconfirmed (#63): this is the real check.
        waitUntil("a wide window", timeout: 30) { s in self.window(s).map { $0.w > $0.h } ?? false }
        sleep(1)
        waitFor("hidden=0")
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

        // No Esc here: XCUITest's typeKey(.escape) never reaches the app on the simulator (CI: neither
        // pressesBegan nor the Esc key command saw it, escPresses=0 escCommands=0). Pause by Esc is covered by
        // ControllerTests (the key command and the shared routing) and the JVM's GameHostKeysTest.

        // Keep playing by keyboard for a while: the run moves on.
        sleep(4)
        let ticks = value("ticks")
        for i in 0..<12 {
            key(i % 3 == 2 ? XCUIKeyboardKey.downArrow.rawValue : XCUIKeyboardKey.space.rawValue)
            sleep(1)
        }
        waitUntil("the same run, gone on", timeout: 5) { s in
            (s.contains("screen=Playing stage=1-1") || s.contains("screen=Results stage=1-1")) && s.contains("runs=1") &&
                (Self.value("ticks", in: s) ?? -1) > ticks
        }
        shot("keys-later")

        // A touch brings the touch buttons back.
        var playing = false
        waitUntil("a status", timeout: 5) { s in
            playing = s.contains("screen=Playing")
            return s != "none"
        }
        if playing {
            app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.7)).tap()
            waitFor("hidden=0", timeout: 10)
            shot("keys-touched")
        }
    }
}
