import XCTest

/// The app on the simulator (#33), driven like a player: launched fresh, PLAY, the first stage a new player gets (0-1)
/// (the autopilot flies it), to its results; windows of every shape; a resize mid-run. Screenshots are
/// attached to the results, for CI to upload.
///
/// Waits poll the app's own `status()` (#63): each poll takes a fresh snapshot of the status element, so one that
/// is being swapped out (the app rebuilds it every few frames while a run ticks) reads as "not yet", not a failure.
/// The device is turned only when a test needs it and only when it isn't that way already, and then the test waits
/// for the window's shape in `status()`, not for a simulator confirmation alone.
final class PlayThroughUITests: XCTestCase {
    private var app: XCUIApplication!

    override func setUpWithError() throws {
        continueAfterFailure = false
        app = XCUIApplication()
    }

    private func launch(_ extra: [String] = [], speed: Int = 3) {
        launchSilent(app, ["-resetSaves", "-autopilot", "-speed", String(speed)] + extra)
    }

    private var isPad: Bool { UIDevice.current.userInterfaceIdiom == .pad }

    /// The status line now, or "none" if the element isn't there at this instant (never fails the test).
    private var status: String {
        (try? app.otherElements["status"].firstMatch.snapshot())?.label ?? "none"
    }

    /// Polls the status line until [ok] holds or [timeout] passes; fails with the last status seen and the app's
    /// state. Fails at once if the app is no longer running (a crash shouldn't look like a slow wait).
    @discardableResult
    private func waitUntil(_ what: String, timeout: TimeInterval, file: StaticString = #filePath, line: UInt = #line,
                           _ ok: (String) -> Bool) -> Bool {
        let deadline = Date().addingTimeInterval(timeout)
        var last = "none"
        repeat {
            if app.state == .notRunning {
                XCTFail("the app stopped while waiting for \(what); state: notRunning; last status: \(last)", file: file, line: line)
                return false
            }
            last = status
            if ok(last) { return true }
            RunLoop.current.run(until: Date().addingTimeInterval(0.25))
        } while Date() < deadline
        last = status
        if ok(last) { return true }
        XCTFail("never saw \(what) in \(Int(timeout))s; app state: \(app.state.rawValue); status: \(last)", file: file, line: line)
        return false
    }

    /// Waits until the status line contains [text].
    private func waitFor(_ text: String, timeout: TimeInterval, file: StaticString = #filePath, line: UInt = #line) {
        waitUntil(text, timeout: timeout, file: file, line: line) { $0.contains(text) }
    }

    /// Checks that the status line contains every one of [texts]. A single read can come back empty while the app
    /// swaps the element, so this polls briefly (5 s) instead of asserting on one read.
    private func expect(_ texts: String..., timeout: TimeInterval = 5, file: StaticString = #filePath, line: UInt = #line) {
        waitUntil(texts.joined(separator: " and "), timeout: timeout, file: file, line: line) { s in
            texts.allSatisfy { s.contains($0) }
        }
    }

    /// The game's band (`band=l,t,w,h` in the status), or nil.
    private func band(_ s: String) -> (l: Int, t: Int, w: Int, h: Int)? {
        guard let r = s.range(of: "band=") else { return nil }
        let n = s[r.upperBound...].prefix { $0.isNumber || $0 == "," || $0 == "-" }.split(separator: ",").compactMap { Int($0) }
        guard n.count == 4 else { return nil }
        return (n[0], n[1], n[2], n[3])
    }

    /// Turns the device to [o] only if it isn't already, then waits for the app's window to take that shape.
    /// The turn itself may go unconfirmed ([turnDevice], #63): the window-shape poll below is the real check.
    private func turn(_ o: UIDeviceOrientation, file: StaticString = #filePath, line: UInt = #line) {
        turnDevice(o)
        let tall = o.isPortrait
        waitUntil(tall ? "a tall window" : "a wide window", timeout: 30, file: file, line: line) { s in
            guard let w = self.window(s) else { return false }
            return tall ? w.h > w.w : w.w > w.h
        }
    }

    private func shot(_ name: String) {
        let a = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        let device = UIDevice.current.name.replacingOccurrences(of: " ", with: "_")
        a.name = "\(device)-\(name)"
        a.lifetime = .keepAlways
        add(a)
    }

    private func tap(_ id: String, timeout: TimeInterval = 20) {
        let b = app.buttons[id].firstMatch
        XCTAssertTrue(b.waitForExistence(timeout: timeout), "no \(id) button; status: \(status)")
        b.tap()
    }

    func testFromTheTitleToAStageClear() {
        launch()
        waitFor("screen=Title", timeout: 30)
        turn(.landscapeLeft)
        shot("title")
        tap("play")
        waitFor("screen=WorldMap", timeout: 10)
        shot("map")
        tap("stage:0-1")
        waitFor("screen=Playing stage=0-1", timeout: 10)
        sleep(3)
        shot("stage-0-1")
        waitFor("screen=Results stage=0-1", timeout: 240)
        shot("results")
        expect("runs=1")
    }

    func testAResizeMidRunKeepsTheRun() {
        launch(["-stage", "1-2"], speed: 1)
        waitFor("screen=Playing stage=1-2", timeout: 30)
        turn(.landscapeLeft)
        sleep(2)
        shot("run-fill")
        // The game's view resized under it: 21:9, then 3:1 (bars at the sides), then back.
        for name in ["run-21x9", "run-3x1", "run-fill-again"] {
            app.buttons["hook:aspect"].firstMatch.tap()
            sleep(2)
            shot(name)
            waitUntil("the same run after \(name)", timeout: 5) { $0.contains("screen=Playing stage=1-2") && $0.contains("runs=1") }
        }
        if isPad {
            // An iPad turned upright: a tall window (4:3 band, bars above and below), mid-run.
            turn(.portrait)
            sleep(1)
            shot("run-portrait")
            expect("screen=Playing stage=1-2", "runs=1")
            turn(.landscapeLeft)
            sleep(1)
            shot("run-landscape-again")
            expect("screen=Playing stage=1-2", "runs=1")
        }
        // Ticks still count: the run goes on.
        var before = -1
        waitUntil("a ticks count", timeout: 5) { s in before = self.ticks(s); return before > -1 }
        waitUntil("ticks past \(before)", timeout: 10) { self.ticks($0) > before }
    }

    func testA21x9WindowLaysOutTheTitle() {
        // 21:9 at launch: the game's view is a 21:9 band of the window, the rest the launch screen's sky. The app sizes that view
        // (-aspect), so this holds in any orientation, and the test deliberately runs in whatever orientation the
        // device is in (the boot one, as the first test): no turn, no wait on a rotation (#63).
        launch(["-aspect", "2.3333"])
        waitFor("screen=Title", timeout: 30)
        // The game's window (the view, in pixels) is 21:9, and the title fills all of it: the band (in game units, so
        // compare shapes, not sizes) starts at 0,0 and has the window's shape.
        waitUntil("a 21:9 window filled by the band", timeout: 10) { s in
            guard let w = self.window(s), let b = self.band(s) else { return false }
            let shape = Double(w.w) / Double(w.h)
            return abs(shape - 2.3333) < 0.02 && b.l == 0 && b.t == 0 && b.h > 0 && abs(Double(b.w) / Double(b.h) - shape) < 0.01
        }
        shot("title-21x9")
    }

    func testFullAndTallWindowsLayOutTheMap() {
        // The whole window, and on iPad the tall one (turned upright: a 4:3 band, bars above and below).
        launch()
        waitFor("screen=Title", timeout: 30)
        turn(.landscapeLeft)
        tap("play")
        waitFor("screen=WorldMap", timeout: 10)
        // The tap came through UIKit as one touch (#150): if PLAY ever does nothing here, the status line in the
        // failure says whether the app saw the touch at all. Don't tap again on a failure: it would hide a lost tap.
        expect("touchDowns=1 touchUps=1 touchCancels=0")
        shot("map-fill")
        if isPad {
            turn(.portrait)
            sleep(1)
            shot("map-portrait")
            waitUntil("a tall window with bars on the map", timeout: 5) { s in
                s.contains("screen=WorldMap") && s.contains("band=") && !s.contains("band=0,0,")
            }
            // Leave the device as the other tests expect it.
            turn(.landscapeLeft)
        }
    }

    /// Waits until XCUITest knows the app has left the foreground (#206). On a slow simulator it probably still
    /// had the app as in front 2 s after Home: `activate()` did nothing and the app stayed behind the Home screen.
    private func waitUntilItLeft(timeout: TimeInterval = 30, file: StaticString = #filePath, line: UInt = #line) {
        let deadline = Date().addingTimeInterval(timeout)
        while app.state == .runningForeground && Date() < deadline {
            RunLoop.current.run(until: Date().addingTimeInterval(0.25))
        }
        let s = app.state
        XCTAssertTrue(s == .runningBackground || s == .runningBackgroundSuspended,
                      "the app never went to the background after Home; state: \(s.rawValue)", file: file, line: line)
    }

    func testLosingFocusPausesTheRun() {
        launch(["-stage", "1-2"], speed: 1)
        waitFor("screen=Playing stage=1-2 paused=0", timeout: 30)
        turn(.landscapeLeft)
        sleep(2)
        XCUIDevice.shared.press(.home)
        waitUntilItLeft()
        sleep(1)
        app.activate()
        XCTAssertTrue(app.wait(for: .runningForeground, timeout: 30), "the app never came back: \(app.state.rawValue)")
        waitFor("paused=1", timeout: 30)
        shot("paused-after-background")
        expect("screen=Playing stage=1-2", "runs=1")
    }

    private func ticks(_ s: String? = nil) -> Int {
        let s = s ?? status
        guard let r = s.range(of: "ticks=") else { return -1 }
        return Int(s[r.upperBound...].prefix { $0.isNumber }) ?? -1
    }
}
