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
        app.launchArguments = ["-resetSaves", "-autopilot", "-speed", String(speed)] + extra
        app.launch()
    }

    private var isPad: Bool { UIDevice.current.userInterfaceIdiom == .pad }

    /// The status line now, or "none" if the element isn't there at this instant (never fails the test).
    private var status: String {
        (try? app.otherElements["status"].firstMatch.snapshot())?.label ?? "none"
    }

    /// Polls the status line until [ok] holds or [timeout] passes; fails with the last status seen.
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

    /// Waits until the status line contains [text].
    private func waitFor(_ text: String, timeout: TimeInterval, file: StaticString = #filePath, line: UInt = #line) {
        waitUntil(text, timeout: timeout, file: file, line: line) { $0.contains(text) }
    }

    /// The game's window (`window=WxH` in the status), or nil.
    private func window(_ s: String) -> (w: Int, h: Int)? {
        guard let r = s.range(of: "window=") else { return nil }
        let parts = s[r.upperBound...].prefix { $0.isNumber || $0 == "x" }.split(separator: "x")
        guard parts.count == 2, let w = Int(parts[0]), let h = Int(parts[1]), w > 0, h > 0 else { return nil }
        return (w, h)
    }

    /// Turns the device to [o] only if it isn't already, then waits for the app's window to take that shape.
    private func turn(_ o: UIDeviceOrientation, file: StaticString = #filePath, line: UInt = #line) {
        if XCUIDevice.shared.orientation != o { XCUIDevice.shared.orientation = o }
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
        XCTAssertTrue(status.contains("runs=1"), status)
    }

    func testAResizeMidRunKeepsTheRun() {
        launch(["-stage", "1-2"], speed: 1)
        waitFor("screen=Playing stage=1-2", timeout: 30)
        turn(.landscapeLeft)
        sleep(2)
        shot("run-fill")
        // The game's view resized under it: 21:9, then 3:1 (bars at the sides), then back.
        for (k, name) in ["run-21x9", "run-3x1", "run-fill-again"].enumerated() {
            app.buttons["hook:aspect"].firstMatch.tap()
            sleep(2)
            shot(name)
            XCTAssertTrue(status.contains("screen=Playing stage=1-2"), "\(k): \(status)")
            XCTAssertTrue(status.contains("runs=1"), "the same run: \(status)")
        }
        if isPad {
            // An iPad turned upright: a tall window (4:3 band, bars above and below), mid-run.
            turn(.portrait)
            sleep(1)
            shot("run-portrait")
            XCTAssertTrue(status.contains("screen=Playing stage=1-2") && status.contains("runs=1"), status)
            turn(.landscapeLeft)
            sleep(1)
            shot("run-landscape-again")
            XCTAssertTrue(status.contains("screen=Playing stage=1-2") && status.contains("runs=1"), status)
        }
        // Ticks still count: the run goes on.
        let before = ticks()
        XCTAssertGreaterThan(before, -1, status)
        waitUntil("ticks past \(before)", timeout: 10) { self.ticks($0) > before }
    }

    func testA21x9WindowLaysOutTheTitle() {
        // 21:9 at launch: the game's view is a 21:9 band of the window, the rest black. The band is sized by the
        // app (-aspect), so this holds in any orientation: no device turn, no wait on a rotation (#63).
        launch(["-aspect", "2.3333"])
        waitFor("screen=Title", timeout: 30)
        waitFor("band=0,0,", timeout: 10)
        shot("title-21x9")
        XCTAssertTrue(status.contains("band=0,0,"), status)
    }

    func testFullAndTallWindowsLayOutTheMap() {
        // The whole window, and on iPad the tall one (turned upright: a 4:3 band, bars above and below).
        launch()
        waitFor("screen=Title", timeout: 30)
        turn(.landscapeLeft)
        tap("play")
        waitFor("screen=WorldMap", timeout: 10)
        shot("map-fill")
        if isPad {
            turn(.portrait)
            sleep(1)
            shot("map-portrait")
            XCTAssertTrue(status.contains("screen=WorldMap"), status)
            XCTAssertFalse(status.contains("band=0,0,"), "a tall window has bars: \(status)")
        }
    }

    func testLosingFocusPausesTheRun() {
        launch(["-stage", "1-2"], speed: 1)
        waitFor("screen=Playing stage=1-2 paused=0", timeout: 30)
        sleep(2)
        XCUIDevice.shared.press(.home)
        sleep(2)
        app.activate()
        XCTAssertTrue(app.wait(for: .runningForeground, timeout: 30), "the app never came back: \(app.state.rawValue)")
        waitFor("paused=1", timeout: 30)
        shot("paused-after-background")
        XCTAssertTrue(status.contains("screen=Playing stage=1-2"), status)
        XCTAssertTrue(status.contains("runs=1"), status)
    }

    private func ticks(_ s: String? = nil) -> Int {
        let s = s ?? status
        guard let r = s.range(of: "ticks=") else { return -1 }
        return Int(s[r.upperBound...].prefix { $0.isNumber }) ?? -1
    }
}
