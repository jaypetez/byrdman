import XCTest
import GameController
import ByrdmanEngine
@testable import Byrdman

/// A scene can be disconnected while the app lives on, and connect again later with a new game (#92):
/// the old one must be let go, and stop listening to the store and the pads.
final class TeardownTests: XCTestCase {
    /// A store that only counts. It never answers.
    private final class CountingStore: NSObject, ByrdmanEngine.Store {
        var connects = 0
        var ends = 0
        var unlocksEverything: Bool { false }
        func connect(listener: StoreListener) { connects += 1 }
        func queryPrice(productId: String, done: @escaping (String?) -> Void) {}
        func launchPurchase(productId: String) -> Bool { false }
        func queryPurchases(done: @escaping ([StorePurchase]?) -> Void) {}
        func syncPurchases(done: @escaping (KotlinBoolean) -> Void) {}
        func acknowledge(token: String, done: @escaping (KotlinBoolean) -> Void) {}
        func end() { ends += 1 }
    }

    private func runMainLoop(_ seconds: TimeInterval) {
        RunLoop.main.run(until: Date().addingTimeInterval(seconds))
    }

    func testADisconnectedScenesGameIsLetGo() {
        let store = CountingStore()
        weak var old: GameViewController?
        var game: IosGame?
        autoreleasepool {
            let vc = GameViewController(store: store)
            game = vc.game
            vc.loadViewIfNeeded() // makes the display link, which the run loop holds
            old = vc
        }
        autoreleasepool { runMainLoop(0.2) }
        XCTAssertNotNil(old, "the running display link keeps the game's controller: what this test is about")
        XCTAssertEqual(store.connects, 1)
        XCTAssertEqual(store.ends, 0)
        XCTAssertEqual(game?.holdsDrawPlatform, true)

        autoreleasepool {
            XCTAssertNotNil(old?.audio)
            old?.disconnected()
            if let old { XCTAssertNil(old.audio, "its sound stops at once, not when the controller goes") }
        }
        let deadline = Date().addingTimeInterval(5)
        while old != nil && Date() < deadline {
            autoreleasepool { runMainLoop(0.05) }
        }
        XCTAssertNil(old, "the controller is released")
        XCTAssertEqual(store.ends, 1, "its store stops listening")
        XCTAssertEqual(game?.holdsDrawPlatform, false, "the shared code's global no longer holds its game")
    }

    /// The new scene can connect before the old one goes: the old game's teardown must not touch the new game's hook.
    func testTearingDownAnOldGameLeavesANewerOnesDrawHook() {
        let old = IosGame(clock: MachClock(), store: nil)
        XCTAssertTrue(old.holdsDrawPlatform)
        let new = IosGame(clock: MachClock(), store: nil)
        XCTAssertFalse(old.holdsDrawPlatform)
        old.tearDown()
        XCTAssertTrue(new.holdsDrawPlatform, "the newer game's is left alone")
        new.tearDown()
        XCTAssertFalse(new.holdsDrawPlatform)
    }

    /// The pad outlives the scene, and keeps the handlers it was given.
    func testAPadNoLongerPlaysAGameThatWasLetGo() throws {
        let game = IosGame(clock: MachClock(), store: nil)
        let pad = GCController.withExtendedGamepad()
        let gp = try XCTUnwrap(pad.extendedGamepad)
        var controllers: Controllers? = Controllers(game: game)
        controllers?.connect(pad)
        gp.buttonA.setValue(1)
        let deadline = Date().addingTimeInterval(5)
        while !game.status().contains("padKeys=1 ") && Date() < deadline { runMainLoop(0.01) }
        XCTAssertTrue(game.status().contains("padKeys=1 "), "A reached the game: \(game.status())")

        controllers = nil
        gp.buttonA.setValue(0)
        runMainLoop(0.5)
        XCTAssertTrue(game.status().contains("padKeys=1 "), "A's release did not: \(game.status())")
    }
}
