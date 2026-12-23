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

    func testControlsOnNeitherSideKeepTheWholeTop() {
        let below = UIEdgeInsets(top: 38, left: 0, bottom: 0, right: 0)
        XCTAssertEqual(WindowControlsArea.rect(size: size, plain: .zero, beside: .zero, below: below),
                       CGRect(x: 0, y: 0, width: 640, height: 38))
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
