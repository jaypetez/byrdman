import XCTest
import ByrdmanEngine
@testable import Byrdman

/// The app carries the game's string table (#17) as Localizable.xcstrings, made by the engine's AppleStrings
/// and checked against the table on the JVM (AppleStringsTest). Here: Xcode compiled it into the app, every
/// plain entry reads back as the game's English, and each counted entry picks the game's plural form.
final class StringCatalogTests: XCTestCase {
    private let missing = "\u{1}missing"
    private let table = AppleStrings.shared

    func testEveryPlainEntryIsInTheApp() {
        var checked = 0
        for (key, english) in table.entries where !table.inPlural(key: key) {
            let text = Bundle.main.localizedString(forKey: key, value: missing, table: nil)
            XCTAssertEqual(table.game(text: text), english, key)
            checked += 1
        }
        XCTAssertGreaterThan(checked, 600)
    }

    func testEachCountedEntryPicksTheGamesPluralForm() {
        let keys = table.pluralKeys
        XCTAssertGreaterThan(keys.count, 20)
        for key in keys {
            let format = Bundle.main.localizedString(forKey: key, value: missing, table: nil)
            XCTAssertNotEqual(format, missing, key)
            for n in [0, 1, 2, 5] {
                let text = String.localizedStringWithFormat(format, n, "Meadow")
                XCTAssertEqual(text, table.counted(key: key, n: Int32(n), world: "Meadow"), "\(key) \(n)")
            }
        }
    }
}
