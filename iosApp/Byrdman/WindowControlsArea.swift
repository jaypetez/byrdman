import UIKit

/// Where iPadOS 26 puts a resizable window's close, minimise and full-screen buttons (#157): over one top
/// corner, inside the plain safe area, so the game's BACK and GOALS (4 units from the top left) could sit
/// under them and a child's tap close the window. UIKit doesn't report the rectangle itself; it reports a
/// safe area adapted round it, either beside it (`.horizontal`) or below it (`.vertical`). The rectangle is
/// what those two leave out of the plain safe area. The game keeps its buttons clear of it.
///
/// UIKit also adapts both areas round the screen's own rounded corners, on every device: a full-screen
/// iPhone's `.vertical` top is 18 pt with nothing at the sides (CI, iOS 26 simulators), a full-screen iPad's
/// is 9.5 pt with 9.5 pt at BOTH sides. The controls sit over one corner only, so they are what one side
/// steps in by more than the other.
enum WindowControlsArea {
    /// How much more one side must step in than the other to be the controls (three buttons in a row, far
    /// wider than this) and not two corners of slightly different radius.
    static let minExtraWidth: CGFloat = 20

    /// The controls' rectangle in a view of `size` points, from its plain safe insets and the insets of its
    /// safe area adapted beside them and below them; `.zero` when there are none (an iPhone, a full-screen
    /// iPad, or any window without them, where only the rounded corners are stepped round).
    static func rect(size: CGSize, plain: UIEdgeInsets, beside: UIEdgeInsets, below: UIEdgeInsets) -> CGRect {
        let bottom = below.top
        guard bottom > plain.top, size.width > 0 else { return .zero }
        let left = beside.left - plain.left
        let right = beside.right - plain.right
        if left - right >= minExtraWidth { return CGRect(x: 0, y: 0, width: beside.left, height: bottom) }
        if right - left >= minExtraWidth {
            return CGRect(x: size.width - beside.right, y: 0, width: beside.right, height: bottom)
        }
        return .zero
    }

    #if TEST_HOOKS
    /// Tests: read instead of UIKit's two adapted insets, as CI's full-screen simulators have no controls to report.
    @MainActor static var standIn: (beside: UIEdgeInsets, below: UIEdgeInsets)?
    #endif

    /// The controls' rectangle in `view`, in its points (the app builds for iOS 26, so the API is always there).
    @MainActor static func rect(in view: UIView) -> CGRect {
        #if TEST_HOOKS
        if let s = standIn { return rect(size: view.bounds.size, plain: view.safeAreaInsets, beside: s.beside, below: s.below) }
        #endif
        return rect(size: view.bounds.size, plain: view.safeAreaInsets,
                    beside: view.edgeInsets(for: .safeArea(cornerAdaptation: .horizontal)),
                    below: view.edgeInsets(for: .safeArea(cornerAdaptation: .vertical)))
    }
}
