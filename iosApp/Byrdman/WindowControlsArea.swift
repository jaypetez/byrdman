import UIKit

/// Where iPadOS 26 puts a resizable window's close, minimise and full-screen buttons (#157): over one top
/// corner, inside the plain safe area, so the game's BACK and GOALS (4 units from the top left) could sit
/// under them and a child's tap close the window. UIKit doesn't report the rectangle itself; it reports a
/// safe area adapted round it, either beside it (`.horizontal`) or below it (`.vertical`). The rectangle is
/// what those two leave out of the plain safe area. The game keeps its buttons clear of it.
enum WindowControlsArea {
    /// The controls' rectangle in a view of `size` points, from its plain safe insets and the insets of its
    /// safe area adapted beside them and below them; `.zero` when there are none (an iPhone, a full-screen
    /// iPad, or any window without them, where all three are the same).
    static func rect(size: CGSize, plain: UIEdgeInsets, beside: UIEdgeInsets, below: UIEdgeInsets) -> CGRect {
        let bottom = below.top
        // Half a point of slack: insets in fractions of a point are not a window's controls.
        guard bottom > plain.top + 0.5, size.width > 0 else { return .zero }
        if beside.left > plain.left + 0.5 { return CGRect(x: 0, y: 0, width: beside.left, height: bottom) }
        if beside.right > plain.right + 0.5 {
            return CGRect(x: size.width - beside.right, y: 0, width: beside.right, height: bottom)
        }
        // Below them, but not which side they're on: the whole top, to be safe.
        return CGRect(x: 0, y: 0, width: size.width, height: bottom)
    }

    /// The controls' rectangle in `view`, in its points (the app builds for iOS 26, so the API is always there).
    @MainActor static func rect(in view: UIView) -> CGRect {
        rect(size: view.bounds.size, plain: view.safeAreaInsets,
             beside: view.edgeInsets(for: .safeArea(cornerAdaptation: .horizontal)),
             below: view.edgeInsets(for: .safeArea(cornerAdaptation: .vertical)))
    }
}
