import UIKit

/// The game's buzzes on iOS (#36): the shared HapticMap's choice ([IosGame.buzz]: 1 light, 2 medium,
/// 3 heavy) played as an impact. The engine keeps no buzz while the haptics setting is off, so this plays
/// whatever it is given. The generators are prepared ahead (while a run is being played, and again after
/// each buzz), so the Taptic Engine answers at once. iPads with no haptics do nothing, silently.
final class GameHaptics {
    private let generators: [UIImpactFeedbackGenerator]

    /// Buzzes played (tests).
    private(set) var played = 0

    init(view: UIView) {
        generators = [.light, .medium, .heavy].map { UIImpactFeedbackGenerator(style: $0, view: view) }
    }

    /// The impact for [buzz] (nil for 0, none).
    static func style(for buzz: Int32) -> UIImpactFeedbackGenerator.FeedbackStyle? {
        switch buzz {
        case 1: return .light
        case 2: return .medium
        case 3: return .heavy
        default: return nil
        }
    }

    func play(_ buzz: Int32) {
        guard GameHaptics.style(for: buzz) != nil else { return }
        let g = generators[Int(buzz) - 1]
        g.impactOccurred()
        g.prepare()
        played += 1
    }

    /// Keeps the Taptic Engine ready for the next buzz (a run is on).
    func prepare() {
        for g in generators { g.prepare() }
    }
}
