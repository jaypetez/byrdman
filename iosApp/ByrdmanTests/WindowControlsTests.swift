import XCTest
import ByrdmanEngine
@testable import Byrdman

/// iPadOS 26's window controls (#157): the shell reads their corner from UIKit's corner-adapted safe areas
/// (WindowControlsArea) and hands it to the game, which keeps BACK and GOALS clear of it. CI's simulators run
/// full screen, with no controls, so these feed in stand-in insets; a real iPad in Windowed Apps mode is the
/// owner's check on #157.
final class WindowControlsTests: XCTestCase {
    private let size = CGSize(width: 640, height: 480)

    func testNoControlsWhenTheAdaptedSafeAreasAreThePlainOne() {
        let plain = UIEdgeInsets(top: 24, left: 0, bottom: 20, right: 0)
        XCTAssertEqual(WindowControlsArea.rect(size: size, plain: plain, beside: plain, below: plain), .zero)
        XCTAssertEqual(WindowControlsArea.rect(size: size, plain: .zero, beside: .zero, below: .zero), .zero)
    }

    func testControlsAtTheTopLeftAreTheCornerTheAdaptedAreasStepRound() {
        let beside = UIEdgeInsets(top: 0, left: 86, bottom: 0, right: 0)
        let below = UIEdgeInsets(top: 38, left: 0, bottom: 0, right: 0)
        XCTAssertEqual(WindowControlsArea.rect(size: size, plain: .zero, beside: beside, below: below),
                       CGRect(x: 0, y: 0, width: 86, height: 38))
    }

    func testControlsAtTheTopRightInARightToLeftLayout() {
        let beside = UIEdgeInsets(top: 0, left: 0, bottom: 0, right: 86)
        let below = UIEdgeInsets(top: 38, left: 0, bottom: 0, right: 0)
        XCTAssertEqual(WindowControlsArea.rect(size: size, plain: .zero, beside: beside, below: below),
                       CGRect(x: 640 - 86, y: 0, width: 86, height: 38))
    }

    /// The insets CI's full-screen simulators report (iOS 26): UIKit steps round the screen's rounded corners
    /// too. Read as controls, they would push every menu down on every device.
    func testAScreensRoundedCornersAreNotControls() {
        let phone = UIEdgeInsets(top: 0, left: 62, bottom: 20, right: 62)
        XCTAssertEqual(WindowControlsArea.rect(size: CGSize(width: 874, height: 402), plain: phone, beside: phone,
                                               below: UIEdgeInsets(top: 18, left: 62, bottom: 20, right: 62)), .zero)
        let pad = UIEdgeInsets(top: 0, left: 0, bottom: 20, right: 0)
        XCTAssertEqual(WindowControlsArea.rect(size: CGSize(width: 834, height: 1210), plain: pad,
                                               beside: UIEdgeInsets(top: 0, left: 9.5, bottom: 20, right: 9.5),
                                               below: UIEdgeInsets(top: 9.5, left: 0, bottom: 20, right: 0)), .zero)
    }

    /// Controls in a window whose other corners are rounded: the side that steps in further has them.
    func testControlsBesideARoundedCornerAreStillFound() {
        let below = UIEdgeInsets(top: 38, left: 0, bottom: 0, right: 0)
        XCTAssertEqual(WindowControlsArea.rect(size: size, plain: .zero,
                                               beside: UIEdgeInsets(top: 0, left: 86, bottom: 0, right: 9.5), below: below),
                       CGRect(x: 0, y: 0, width: 86, height: 38))
        XCTAssertEqual(WindowControlsArea.rect(size: size, plain: .zero,
                                               beside: UIEdgeInsets(top: 0, left: 9.5, bottom: 0, right: 86), below: below),
                       CGRect(x: 640 - 86, y: 0, width: 86, height: 38))
    }

    /// The app's own game in its real window, through the real UIKit reads (`edgeInsets(for:)`): on CI's
    /// full-screen iPhone and iPad simulators there are no window controls, so the rectangle is empty and the game
    /// is handed none (its layout then is the system safe area's, as before #157). It guards against rounded
    /// corners read as controls; that controls do reach the game is the next test's.
    @MainActor func testAFullScreenWindowHasNoControlsAndTheGameIsGivenNone() throws {
        let windows = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.flatMap { $0.windows }
        let vc = try XCTUnwrap(windows.compactMap { $0.rootViewController as? GameViewController }.first, "the app's own game")
        let view = try XCTUnwrap(vc.view)
        XCTAssertNotNil(view.window, "the game's view is in its window")
        view.setNeedsLayout()
        view.layoutIfNeeded()
        // A few frames, so the display link has stepped the game with what the window reports now.
        RunLoop.main.run(until: Date().addingTimeInterval(0.5))
        let plain = view.safeAreaInsets
        let beside = view.edgeInsets(for: .safeArea(cornerAdaptation: .horizontal))
        let below = view.edgeInsets(for: .safeArea(cornerAdaptation: .vertical))
        let seen = "window \(view.bounds.size), plain \(plain), beside \(beside), below \(below)"
        print("WindowControlsTests: \(seen)")
        XCTAssertEqual(WindowControlsArea.rect(in: view), .zero, seen)
        for sub in view.subviews where sub is MetalView {
            XCTAssertEqual(WindowControlsArea.rect(in: sub), .zero, "the game's view: \(seen)")
        }
        XCTAssertTrue(vc.game.status().contains(" controls=0,0,0,0"), vc.game.status())
    }

    /// The frame hands the game the rectangle, in drawable pixels: stand-in insets for controls 86 x 38 pt at the
    /// top left, in the app's own running game, and none again once they are gone.
    @MainActor func testTheRunningGameIsHandedTheControlsInPixels() throws {
        let windows = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.flatMap { $0.windows }
        let vc = try XCTUnwrap(windows.compactMap { $0.rootViewController as? GameViewController }.first, "the app's own game")
        let view = try XCTUnwrap(vc.view.subviews.first { $0 is MetalView } ?? (vc.view as? MetalView), "the game's view")
        let status = { vc.game.status() }
        func run(until done: @escaping () -> Bool) {
            let end = Date().addingTimeInterval(10)
            while !done(), Date() < end { RunLoop.main.run(until: Date().addingTimeInterval(0.05)) }
        }
        var beside = view.safeAreaInsets
        beside.left += 86
        var below = view.safeAreaInsets
        below.top += 38
        defer { WindowControlsArea.standIn = nil }
        WindowControlsArea.standIn = (beside, below)
        run { !status().contains(" controls=0,0,0,0") }
        let scale = view.contentScaleFactor
        XCTAssertTrue(status().contains(" controls=0,0,\(Int(beside.left * scale)),\(Int(below.top * scale))"),
                      "beside \(beside), below \(below), scale \(scale): \(status())")
        WindowControlsArea.standIn = nil
        run { status().contains(" controls=0,0,0,0") }
        XCTAssertTrue(status().contains(" controls=0,0,0,0"), status())
    }

    /// BACK is under a stand-in for the controls (86 x 38 pt at the top left of the smallest window, 2 px a
    /// point) until the game is told of them; then it moves clear, and so does every other button.
    func testTheGameMovesBackClearOfTheControlsItIsGiven() {
        let game = IosGame(clock: MachClock(), store: nil)
        let controls = CGRect(x: 0, y: 0, width: 172, height: 76) // pixels
        var nanos: Int64 = 1_000_000_000_000
        func step() {
            nanos += 16_666_667
            game.step(nanos: nanos, width: 1280, height: 960, scale: 2, safeLeft: 0, safeTop: 0, safeRight: 0, safeBottom: 0)
        }
        func buttons() -> [(String, CGRect)] {
            (0..<game.buttonCount()).map { i in
                (game.buttonId(i: i), CGRect(x: CGFloat(game.buttonLeft(i: i)), y: CGFloat(game.buttonTop(i: i)),
                                             width: CGFloat(game.buttonRight(i: i) - game.buttonLeft(i: i)),
                                             height: CGFloat(game.buttonBottom(i: i) - game.buttonTop(i: i))))
            }
        }
        step()
        game.press(id: "play")
        step()
        let before = buttons()
        let back = before.first { $0.0 == "back" }
        XCTAssertNotNil(back, "BACK on the world map: \(before.map { $0.0 })")
        XCTAssertTrue(back?.1.intersects(controls) ?? false, "the stand-in covers BACK before the game knows of it")

        game.windowControls(left: 0, top: 0, right: Float(controls.maxX), bottom: Float(controls.maxY))
        step()
        let after = buttons()
        XCTAssertTrue(after.contains { $0.0 == "back" }, "\(after.map { $0.0 })")
        for (id, r) in after {
            XCTAssertFalse(r.intersects(controls), "\(id) at \(r) is under the window controls \(controls)")
        }
    }
}
