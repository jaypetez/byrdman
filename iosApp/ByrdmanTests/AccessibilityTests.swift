import XCTest
import ByrdmanEngine
@testable import Byrdman

/// iOS's Reduce Motion and text size reach the game (#99). What the game does with them is the engine's
/// (the JVM's GameHostPhoneAccessTest); these check the reading.
final class AccessibilityTests: XCTestCase {
    func testTextSizesMapToAndroidsFontScales() {
        func scale(_ c: UIContentSizeCategory) -> Float { IosAccess.shared.fontScale(category: c.rawValue) }
        for c in [UIContentSizeCategory.extraSmall, .small, .medium, .large, .unspecified] { XCTAssertEqual(scale(c), 1, c.rawValue) }
        XCTAssertEqual(scale(.extraLarge), 1.15)
        for c in [UIContentSizeCategory.extraExtraLarge, .extraExtraExtraLarge, .accessibilityMedium, .accessibilityLarge,
                  .accessibilityExtraLarge, .accessibilityExtraExtraLarge, .accessibilityExtraExtraExtraLarge] {
            XCTAssertEqual(scale(c), 1.3, c.rawValue)
        }
    }

    /// The game is told the opposite of the system's setting, so only reading it again puts it right.
    func testReduceMotionIsReadAgainWhenItChangesAndWhenTheAppComesBack() {
        let vc = GameViewController()
        let system = UIAccessibility.isReduceMotionEnabled
        XCTAssertEqual(vc.game.phoneNoAnimations, system, "read at launch")
        vc.game.phoneNoAnimations = !system
        NotificationCenter.default.post(name: UIAccessibility.reduceMotionStatusDidChangeNotification, object: nil)
        XCTAssertEqual(vc.game.phoneNoAnimations, system, "read when it changes")
        vc.game.phoneNoAnimations = !system
        vc.enteredForeground()
        XCTAssertEqual(vc.game.phoneNoAnimations, system, "read when the app comes back")
    }
}
