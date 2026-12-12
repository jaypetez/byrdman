import XCTest
import GameController
import ByrdmanEngine
@testable import Byrdman

/// The GameController wiring (#37) with a software controller (`GCController.withExtendedGamepad()`, whose
/// buttons a test can set): its buttons and stick reach the shared key routing, the touch buttons hide, and a
/// disconnect mid-run pauses the run. Plus the app's Info.plist promises for trackpads and controllers.
final class ControllerTests: XCTestCase {
    private var game: IosGame!
    private var nanos: Int64 = 1_000_000_000

    override func setUp() {
        game = IosGame(clock: MachClock(), store: nil)
    }

    /// [n] display refreshes at 60 Hz in an iPhone-sized landscape window, then the main queue's handlers.
    private func frames(_ n: Int) {
        for _ in 0..<n {
            nanos += 16_666_667
            game.step(nanos: nanos, width: 2556, height: 1179, scale: 3, safeLeft: 0, safeTop: 0, safeRight: 0, safeBottom: 0)
        }
        RunLoop.main.run(until: Date().addingTimeInterval(0.05))
    }

    /// Changes the pads' handlers have passed on to the game (see [counting]).
    private var delivered = 0

    /// [input]'s handler (Controllers') also counts each change it passes on.
    private func counting(_ input: GCControllerButtonInput) {
        let inner = input.pressedChangedHandler
        input.pressedChangedHandler = { [weak self] b, v, p in
            inner?(b, v, p)
            self?.delivered += 1
        }
    }

    private func counting(_ stick: GCControllerDirectionPad) {
        let inner = stick.valueChangedHandler
        stick.valueChangedHandler = { [weak self] s, x, y in
            inner?(s, x, y)
            self?.delivered += 1
        }
    }

    /// Makes [change] on a pad, then runs the main queue until its handler has passed it on to the game. The
    /// handlers come on the main queue (`handlerQueue`), some time after the change: a fixed wait can miss them
    /// while the host app's main thread is busy (its own frames, its audio starting), and the press then lands
    /// after the frames meant to follow it.
    private func deliver(_ change: () -> Void) {
        let before = delivered
        change()
        let end = Date().addingTimeInterval(5)
        while delivered == before && Date() < end { RunLoop.main.run(until: Date().addingTimeInterval(0.01)) }
        XCTAssertGreaterThan(delivered, before, "the pad's change never reached the game: \(game.status())")
    }

    private func value(_ key: String) -> Int {
        let s = game.status()
        guard let r = s.range(of: key + "=") else { return -1 }
        return Int(s[r.upperBound...].prefix { $0.isNumber }) ?? -1
    }

    func testAPadPlaysAndItsDisconnectPausesTheRun() throws {
        let controllers = Controllers(game: game)
        game.startStage(id: "1-1", toBoss: false)
        frames(5)
        let pad = GCController.withExtendedGamepad()
        controllers.connect(pad)
        let gp = try XCTUnwrap(pad.extendedGamepad)
        counting(gp.buttonA)
        counting(gp.leftThumbstick)
        XCTAssertEqual(value("hidden"), 0, game.status())
        // A: the first tap starts the run.
        deliver { gp.buttonA.setValue(1) }
        frames(3)
        deliver { gp.buttonA.setValue(0) }
        frames(90)
        XCTAssertEqual(value("hidden"), 1, "a pad in use hides the touch buttons: \(game.status())")
        XCTAssertEqual(value("drawn"), 0, game.status())
        let jumps = value("jumps")
        deliver { gp.buttonA.setValue(1) }
        frames(3)
        deliver { gp.buttonA.setValue(0) }
        frames(60)
        XCTAssertGreaterThan(value("jumps"), jumps, "pad A jumped: \(game.status())")
        // The stick pushed up is a jump too.
        let jumps2 = value("jumps")
        deliver { gp.leftThumbstick.setValueForXAxis(0, yAxis: 1) }
        frames(3)
        deliver { gp.leftThumbstick.setValueForXAxis(0, yAxis: 0) }
        frames(60)
        XCTAssertGreaterThan(value("jumps"), jumps2, "the stick jumped: \(game.status())")
        XCTAssertEqual(value("paused"), 0)
        // Disconnected mid-run (the system's notification, as the app gets it): the run waits on its pause menu.
        NotificationCenter.default.post(name: .GCControllerDidDisconnect, object: pad)
        frames(2)
        XCTAssertEqual(value("paused"), 1, "a disconnect mid-run pauses: \(game.status())")
        XCTAssertEqual(value("hidden"), 0, game.status())
        // Menu on a second pad resumes.
        let pad2 = GCController.withExtendedGamepad()
        controllers.connect(pad2)
        let menu = try XCTUnwrap(pad2.extendedGamepad?.buttonMenu)
        counting(menu)
        deliver { menu.setValue(1) }
        frames(2)
        deliver { menu.setValue(0) }
        frames(2)
        XCTAssertEqual(value("paused"), 0, game.status())
    }

    /// Space pressed and let go, through GCKeyboard (fromUIKit false) or UIKit's presses.
    private func space(down: Bool, fromUIKit: Bool) {
        _ = game.keyboardKey(usage: Int32(GCKeyCode.spacebar.rawValue), down: down, fromUIKit: fromUIKit)
    }

    func testWithAGCKeyboardUIKitsReportsOfTheSameKeysAreNotASecondPress() {
        game.startStage(id: "1-1", toBoss: false)
        frames(5)
        XCTAssertTrue(game.isGameKey(usage: Int32(GCKeyCode.spacebar.rawValue)))
        XCTAssertFalse(game.isGameKey(usage: Int32(GCKeyCode.keyQ.rawValue)))
        XCTAssertEqual(UIKeyboardHIDUsage.keyboardSpacebar.rawValue, GCKeyCode.spacebar.rawValue, "UIKit and GameController share HID usages")
        game.gcKeyboard = true
        space(down: true, fromUIKit: false)
        frames(3)
        space(down: false, fromUIKit: false)
        frames(90)
        // A quick press: GCKeyboard's down and up, then UIKit's down and up for the same press.
        let jumps = value("jumps")
        space(down: true, fromUIKit: false)
        frames(2)
        space(down: false, fromUIKit: false)
        space(down: true, fromUIKit: true)
        space(down: false, fromUIKit: true)
        frames(60)
        XCTAssertEqual(value("jumps"), jumps + 1, "one press, one jump: \(game.status())")
        // Esc the same way: one pause, not a pause and an unpause.
        let esc = Int32(GCKeyCode.escape.rawValue)
        _ = game.keyboardKey(usage: esc, down: true, fromUIKit: false)
        _ = game.keyboardKey(usage: esc, down: false, fromUIKit: false)
        _ = game.keyboardKey(usage: esc, down: true, fromUIKit: true)
        _ = game.keyboardKey(usage: esc, down: false, fromUIKit: true)
        frames(2)
        XCTAssertEqual(value("paused"), 1, game.status())
    }

    /// UIKit's down and up first, then GCKeyboard's first down and up for the same press: one jump (KeyboardPaths).
    func testUIKitFirstThenGCKeyboardsFirstReportOfTheSamePressIsOneJump() {
        game.startStage(id: "1-1", toBoss: false)
        game.gcKeyboard = true
        frames(5)
        space(down: true, fromUIKit: true)
        frames(3)
        space(down: false, fromUIKit: true)
        frames(90)
        // That started the run through UIKit. Now a quick press seen by UIKit, then late by GCKeyboard.
        let jumps = value("jumps")
        space(down: true, fromUIKit: true)
        space(down: false, fromUIKit: true)
        space(down: true, fromUIKit: false)
        frames(3)
        space(down: false, fromUIKit: false)
        frames(60)
        XCTAssertEqual(value("jumps"), jumps + 1, "one press, one jump: \(game.status())")
        XCTAssertTrue(game.status().contains("kb=gc "), game.status())
    }

    func testUIKitsPressesPlayUntilAGCKeyboardReportsAKey() {
        game.startStage(id: "1-1", toBoss: false)
        game.gcKeyboard = true // connected but silent, as the simulator under typeKey
        frames(5)
        space(down: true, fromUIKit: true)
        frames(3)
        space(down: false, fromUIKit: true)
        frames(90)
        let jumps = value("jumps")
        space(down: true, fromUIKit: true)
        frames(3)
        space(down: false, fromUIKit: true)
        frames(60)
        XCTAssertEqual(value("jumps"), jumps + 1, game.status())
        XCTAssertEqual(value("hidden"), 1, game.status())
    }

    /// Esc on the app's view controller (the simulator's typeKey can't deliver Esc, so the UI test can't): it is a key
    /// command ahead of the system's use of it, and it pauses a run and resumes it, one back a press.
    func testEscIsAKeyCommandThatPausesAndResumesTheRun() throws {
        let vc = GameViewController()
        vc.loadViewIfNeeded()
        let esc = try XCTUnwrap(vc.keyCommands?.first { $0.input == UIKeyCommand.inputEscape })
        XCTAssertTrue(esc.wantsPriorityOverSystemBehavior)
        XCTAssertEqual(esc.repeatBehavior, .nonRepeatable, "a held Esc must not repeat")
        XCTAssertEqual(esc.action, #selector(GameViewController.escapeCommand))
        var t: CFTimeInterval = 100
        vc.now = { t }
        game = vc.game
        game.startStage(id: "1-1", toBoss: false)
        frames(5)
        XCTAssertEqual(value("paused"), 0, game.status())
        vc.escapeCommand()
        frames(2)
        XCTAssertEqual(value("paused"), 1, "Esc pauses: \(game.status())")
        XCTAssertEqual(value("escCommands"), 1, game.status())
        t += 1
        vc.escapeCommand()
        frames(2)
        XCTAssertEqual(value("paused"), 0, "Esc again, a second later, resumes: \(game.status())")
    }

    /// Two Esc commands 0.1 s apart (a held Esc repeating, on a system that repeats key commands) are one back.
    func testTwoEscCommandsInQuickSuccessionAreOneBack() {
        let vc = GameViewController()
        vc.loadViewIfNeeded()
        var t: CFTimeInterval = 100
        vc.now = { t }
        game = vc.game
        game.startStage(id: "1-1", toBoss: false)
        frames(5)
        vc.escapeCommand()
        t += 0.1
        vc.escapeCommand()
        frames(2)
        XCTAssertEqual(value("paused"), 1, "one back: paused, not paused and resumed: \(game.status())")
        XCTAssertEqual(value("escCommands"), 2, "both arrived: \(game.status())")
    }

    func testInfoPlistTakesTrackpadClicksAsTouchesAndListsControllers() throws {
        let info = Bundle.main.infoDictionary ?? [:]
        XCTAssertEqual(info["UIApplicationSupportsIndirectInputEvents"] as? Bool, true)
        let profiles = try XCTUnwrap(info["GCSupportedGameControllers"] as? [[String: Any]])
        XCTAssertTrue(profiles.contains { $0["ProfileName"] as? String == "ExtendedGamepad" })
    }
}
