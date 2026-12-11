import XCTest

/// The app on the simulator (#33), driven like a player: launched fresh, PLAY, the first stage a new player gets (0-1)
/// (the autopilot flies it), to its results; windows of every shape; a resize mid-run. Screenshots are
/// attached to the results, for CI to upload.
final class PlayThroughUITests: XCTestCase {
    private var app: XCUIApplication!

    override func setUpWithError() throws {
        continueAfterFailure = false
        XCUIDevice.shared.orientation = .landscapeLeft
        app = XCUIApplication()
    }

    override func tearDownWithError() throws {
        XCUIDevice.shared.orientation = .landscapeLeft
    }

    private func launch(_ extra: [String] = [], speed: Int = 3) {
        app.launchArguments = ["-resetSaves", "-autopilot", "-speed", String(speed)] + extra
        app.launch()
    }

    private var isPad: Bool { UIDevice.current.userInterfaceIdiom == .pad }

    private var status: String { app.otherElements["status"].firstMatch.label }

    /// Waits until the status line contains [text].
    private func waitFor(_ text: String, timeout: TimeInterval, file: StaticString = #filePath, line: UInt = #line) {
        let status = app.otherElements["status"].firstMatch
        let p = NSPredicate(format: "label CONTAINS %@", text)
        let e = expectation(for: p, evaluatedWith: status)
        let r = XCTWaiter().wait(for: [e], timeout: timeout)
        XCTAssertEqual(r, .completed, "never saw \(text); status: \(status.exists ? status.label : "none")", file: file, line: line)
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
            XCUIDevice.shared.orientation = .portrait
            sleep(3)
            shot("run-portrait")
            XCTAssertTrue(status.contains("screen=Playing stage=1-2") && status.contains("runs=1"), status)
            XCUIDevice.shared.orientation = .landscapeLeft
            sleep(3)
            shot("run-landscape-again")
            XCTAssertTrue(status.contains("screen=Playing stage=1-2") && status.contains("runs=1"), status)
        }
        // Ticks still count: the run goes on.
        let before = ticks()
        sleep(2)
        XCTAssertGreaterThan(ticks(), before, status)
    }

    func testA21x9WindowLaysOutTheTitle() {
        // 21:9 at launch: a band of the window, the rest black.
        launch(["-aspect", "2.3333"])
        waitFor("screen=Title", timeout: 30)
        sleep(1)
        shot("title-21x9")
        XCTAssertTrue(status.contains("band=0,0,"), status)
    }

    func testFullAndTallWindowsLayOutTheMap() {
        // The whole window, and on iPad the tall one (turned upright: a 4:3 band, bars above and below).
        launch()
        waitFor("screen=Title", timeout: 30)
        tap("play")
        waitFor("screen=WorldMap", timeout: 10)
        shot("map-fill")
        if isPad {
            XCUIDevice.shared.orientation = .portrait
            sleep(3)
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
        waitFor("paused=1", timeout: 10)
        shot("paused-after-background")
        XCTAssertTrue(status.contains("runs=1"), status)
    }

    private func ticks() -> Int {
        guard let r = status.range(of: "ticks=") else { return -1 }
        return Int(status[r.upperBound...].prefix { $0.isNumber }) ?? -1
    }
}
