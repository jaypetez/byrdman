import XCTest
import StoreKit
import StoreKitTest
import ByrdmanEngine
@testable import Byrdman

/// Full Flight through StoreKit 2 (#35), on the simulator with StoreKitTest: the app's `StoreKitStore`
/// under the shared engine's `FullFlight`, against the local configuration (StoreKit/Byrdman.storekit,
/// `full_flight` at $4.99), with no App Store Connect account. Each path the issue names: buy, cancel,
/// Ask to Buy approved and declined, a refund while open and on the next launch, and RESTORE on a
/// fresh install. (The host app runs no store of its own here: GameViewController.makeStore.)
@MainActor
final class StoreKitStoreTests: XCTestCase {
    private static let id = "full_flight"
    private var session: SKTestSession!
    private var stores: [StoreKitStore] = []
    /// The last Full Flight made, for a timeout's message.
    private var latest: FullFlight?
    /// The wall clock the stores and the engine see: it stands still unless a test moves it.
    private var clock = Date(timeIntervalSince1970: 1_800_000_000)

    override func setUp() async throws {
        let url = try XCTUnwrap(Bundle(for: StoreKitStoreTests.self).url(forResource: "Byrdman", withExtension: "storekit"))
        session = try SKTestSession(contentsOf: url)
        session.resetToDefaultState()
        session.disableDialogs = true
        session.askToBuyEnabled = false
        try await clearStoreKit()
    }

    override func tearDown() async throws {
        for s in stores { s.end() }
        stores = []
        latest = nil
        if let session {
            try? await session.setSimulatedError(nil, forAPI: StoreKitPurchaseAPI())
            let start = Date()
            if let left = await leftovers() { print("** \(name) left in StoreKit: \(left) **") }
            let took = Date().timeIntervalSince(start)
            if took > 3 { print("** tearDown: reading StoreKit's leftovers took \(Int(took)) s (#104) **") }
            session.clearTransactions()
            session.resetToDefaultState()
        }
        session = nil
    }

    // MARK: - One test's purchases never reach the next (#74)

    /// What StoreKit still holds that a check, a new store's `Transaction.updates` or the test itself would
    /// see, or nil when there is nothing. Unfinished transactions are finished on the way: StoreKit hands
    /// every unfinished one to each new `Transaction.updates` listener, so the next test's store would get it.
    private func leftovers() async -> String? {
        var left: [String] = []
        let listed = session.allTransactions().count
        if listed > 0 { left.append("\(listed) in the session") }
        var unfinished: [VerificationResult<StoreKit.Transaction>] = []
        for await result in StoreKit.Transaction.unfinished { unfinished.append(result) }
        for result in unfinished { await result.unsafePayloadValue.finish() }
        if !unfinished.isEmpty { left.append("\(unfinished.count) unfinished") }
        // With their ids, to tell whose purchase it was (#207).
        var held: [String] = []
        for await result in StoreKit.Transaction.currentEntitlements {
            let t = result.unsafePayloadValue
            held.append("\(t.id)" + (t.revocationDate != nil ? " revoked" : ""))
        }
        if !held.isEmpty { left.append("\(held.count) held (id \(held.joined(separator: ", ")))") }
        // A refund's revocation is what `check()` reports from `latest(for:)`.
        if let latest = await StoreKit.Transaction.latest(for: StoreKitStoreTests.id),
           latest.unsafePayloadValue.revocationDate != nil {
            left.append("a revoked latest (id \(latest.unsafePayloadValue.id))")
        }
        return left.isEmpty ? nil : left.joined(separator: ", ")
    }

    /// Clears StoreKit and waits until this process sees it cleared (#74). `clearTransactions()` returns
    /// before storekitd has told the app: on CI's simulator the previous test's purchase was still in
    /// `currentEntitlements` (and its unfinished transaction in `Transaction.updates`) when the next test
    /// started, then vanished mid-test. Seen as: two checks answering PURCHASED and nothing, a new launch
    /// already OWNED so BUY opened no sheet, RESTORE finding nothing, a transaction never finished.
    /// [Clearing] holds the wait itself: two empty reads in a row, and 30 s for a leftover to go.
    private func clearStoreKit() async throws {
        let start = Date()
        let last = try await Clearing(read: { await self.leftovers() }, clear: { self.session.clearTransactions() }).run()
        let took = Int(Date().timeIntervalSince(start) * 1000)
        if let last { print("** StoreKit showed an earlier test's transactions (\(last)) for \(took) ms after clearTransactions() **") }
        else if took > 3000 { print("** setUp: clearing StoreKit took \(took) ms (#104) **") }
    }

    // MARK: - Helpers

    private func makeStore(marks: ByrdmanEngine.KeyValue = IosFiles.shared.memory()) -> StoreKitStore {
        let s = StoreKitStore(productIds: [StoreKitStoreTests.id], marks: marks, now: { [weak self] in self?.clock ?? Date() })
        stores.append(s)
        return s
    }

    /// Full Flight as the app makes it at launch: from its saved file, connected to [store].
    private func fullFlight(_ store: StoreKitStore, _ saved: ByrdmanEngine.KeyValue) -> FullFlight {
        let ff = FullFlight(store: store, saved: saved,
                            now: { [weak self] in KotlinLong(value: Int64((self?.clock ?? Date()).timeIntervalSince1970 * 1000)) },
                            onChange: { _ in })
        ff.start()
        latest = ff
        return ff
    }

    /// Polls [condition] every 50 ms until it holds or [seconds] of wall time have passed, and says
    /// whether it held. Wall time, not a count of polls (#104): on a stalled CI simulator each poll ran
    /// long, and a "10 s" wait took about 140 s.
    private func poll(seconds: Int, _ condition: () async -> Bool) async throws -> Bool {
        let end = Date().addingTimeInterval(TimeInterval(seconds))
        while Date() < end {
            if await condition() { return true }
            try await Task.sleep(nanoseconds: 50_000_000)
        }
        return await condition()
    }

    private struct TimedOut: Error {}

    /// How long StoreKit has to answer (#136). No test here is about its speed: on a slow CI simulator
    /// `purchase()` hadn't answered after 30 s, though StoreKit listed the transaction, and waits of 10 s failed
    /// two tests.
    private static let answerSeconds = 60

    /// How long a wait that can check again, as a resume does, gives `purchase()` before it does (#104).
    private static let fallbackSeconds = 30

    /// For a wait that timed out: whether the answer was slow, lost or another one. Asks StoreKit nothing that
    /// waits, so a stalled one can't hold the failure up.
    private func stateNow() -> String {
        let app = latest.map { "Full Flight \($0.state.name), note \(String(describing: $0.note))" } ?? "no Full Flight"
        return "\(app); \(session.allTransactions().count) in the session"
    }

    /// Waits (up to [answerSeconds] of wall time) until [condition] holds, or fails naming [what] and ends the
    /// test. Prints how long a slow one took.
    /// Going on would start purchases from a state the test never reached, and one of those can land in the
    /// next test (seen on CI: a failed refund test, then the next one owned what it never bought).
    private func eventually(_ what: String, _ condition: () async -> Bool) async throws {
        let start = Date()
        let held = try await poll(seconds: StoreKitStoreTests.answerSeconds, condition)
        let took = Int(Date().timeIntervalSince(start))
        if took > 5 { print("** \(what): waited \(took) s (slow StoreKitTest, #136) **") }
        if held { return }
        XCTFail("timed out waiting for \(what) (\(stateNow()))")
        print("** \(what): \(await unfinishedCount()) unfinished **")
        throw TimedOut()
    }

    /// A wait for a setup step, or for a StoreKit round trip whose speed isn't what the test checks (#104).
    /// On a slow CI simulator StoreKitTest's purchase took well over 10 s, and refund tests failed in
    /// their setup. This waits [answerSeconds] and prints how long a slow step took. With [ff], when
    /// the purchase hasn't landed after [fallbackSeconds] it checks as a resume does (`refresh`, so `check()`
    /// finds the entitlement: a late `purchase()` answer is dropped once the store has ended) and waits again.
    private func setUpUntil(_ what: String, refreshing ff: FullFlight? = nil, _ condition: () async -> Bool) async throws {
        let start = Date()
        let first = ff == nil ? StoreKitStoreTests.answerSeconds : StoreKitStoreTests.fallbackSeconds
        var held = try await poll(seconds: first, condition)
        if !held, let ff {
            let unfinished = await unfinishedCount()
            print("** setup: \(what) not seen after \(first) s (\(session.allTransactions().count) in the session, \(unfinished) unfinished); checking as a resume does (#104) **")
            ff.refresh()
            held = try await poll(seconds: StoreKitStoreTests.answerSeconds, condition)
        }
        let took = Int(Date().timeIntervalSince(start))
        if took > 5 { print("** setup: \(what) took \(took) s (slow StoreKitTest, #104) **") }
        if !held {
            XCTFail("timed out waiting for \(what) in setup (\(took) s; \(stateNow()))")
            throw TimedOut()
        }
    }

    private func pause() async throws {
        try await Task.sleep(nanoseconds: 500_000_000)
    }

    /// Launch, the price loaded (as the paywall asks for it), then BUY.
    private func buy(_ ff: FullFlight) async throws {
        ff.refresh()
        try await setUpUntil("the price") { ff.price != nil }
        XCTAssertTrue(ff.buy(), "the purchase sheet opens")
    }

    private func bought() async throws -> (FullFlight, ByrdmanEngine.KeyValue) {
        let saved = IosFiles.shared.memory()
        let ff = fullFlight(makeStore(), saved)
        try await buy(ff)
        try await setUpUntil("owned", refreshing: ff) { ff.state.name == "OWNED" }
        return (ff, saved)
    }

    /// Refunds the purchase and waits until this process sees it, as `check()` will: `refundTransaction` can
    /// return before storekitd has told the app. A test that then checks once, as one resume does, would be
    /// told the purchase is still held, and nothing would make it look again. The refund must be this purchase's:
    /// an earlier test's could still be showing (#207).
    private func refund() async throws {
        let t = try XCTUnwrap(session.allTransactions().first { $0.productIdentifier == StoreKitStoreTests.id })
        try session.refundTransaction(identifier: t.identifier)
        try await setUpUntil("the refund in StoreKit") {
            for await result in StoreKit.Transaction.currentEntitlements {
                let held = result.unsafePayloadValue
                if held.productID == StoreKitStoreTests.id && held.revocationDate == nil { return false }
            }
            guard let latest = await StoreKit.Transaction.latest(for: StoreKitStoreTests.id) else { return false }
            return latest.unsafePayloadValue.id == UInt64(t.identifier) && latest.unsafePayloadValue.revocationDate != nil
        }
    }

    private func unfinishedCount() async -> Int {
        var n = 0
        for await _ in StoreKit.Transaction.unfinished { n += 1 }
        return n
    }

    private func askToBuyTransaction() throws -> SKTestTransaction {
        try XCTUnwrap(session.allTransactions().first { $0.pendingAskToBuyConfirmation || $0.state == .deferred },
                      "no transaction waiting for approval")
    }

    // MARK: - Tests

    func testTheAppNamesTheAppStoreNeverGooglePlay() {
        // The host app's IosGame set it at launch (App Review 2.3.10: no other platform named).
        XCTAssertTrue(StoreBrand.Companion.shared.current === StoreBrand.Companion.shared.APP_STORE)
        XCTAssertEqual(OneTimeProduct.Companion.shared.UNAVAILABLE, "The App Store isn't available right now.")
        XCTAssertEqual(FullFlight.Companion.shared.NOT_FOUND, "The extra worlds weren't found on this Apple Account.")
    }

    func testThePriceIsStoreKitsAndBuyingUnlocksSavesAndFinishes() async throws {
        let saved = IosFiles.shared.memory()
        let ff = fullFlight(makeStore(), saved)
        XCTAssertEqual(ff.state.name, "NONE")
        try await buy(ff)
        let products = try await StoreKit.Product.products(for: [StoreKitStoreTests.id])
        let product = try XCTUnwrap(products.first)
        XCTAssertEqual(ff.price, product.displayPrice, "the price shown is the one StoreKit gives")
        try await setUpUntil("owned") { ff.state.name == "OWNED" }
        XCTAssertTrue(ff.unlocked)
        XCTAssertEqual(ff.note, "Thank you! Full Flight is unlocked.")
        try await eventually("the transaction finished") { await self.unfinishedCount() == 0 }
        // The next launch reads the saved unlock before StoreKit answers, then StoreKit agrees.
        let next = fullFlight(makeStore(), saved)
        XCTAssertEqual(next.state.name, "OWNED", "saved in the unlock file")
        next.refresh()
        try await eventually("checked") { next.verified }
        XCTAssertEqual(next.state.name, "OWNED")
    }

    func testACancelledPurchaseUnlocksNothing() async throws {
        let ff = fullFlight(makeStore(), IosFiles.shared.memory())
        try await session.setSimulatedError(.generic(.userCancelled), forAPI: StoreKitPurchaseAPI())
        try await buy(ff)
        try await eventually("the cancelled note") { ff.note == OneTimeProduct.Companion.shared.CANCELLED }
        XCTAssertEqual(ff.state.name, "NONE")
        XCTAssertFalse(ff.unlocked)
        try await session.setSimulatedError(nil, forAPI: StoreKitPurchaseAPI())
    }

    func testEverySheetAnswerMapsToTheSharedRules() async throws {
        let store = makeStore()
        let ff = fullFlight(store, IosFiles.shared.memory())
        store.purchased(StoreKitStoreTests.id, .success(.userCancelled))
        XCTAssertEqual(ff.note, OneTimeProduct.Companion.shared.CANCELLED)
        store.purchased(StoreKitStoreTests.id, .failure(StoreKitError.userCancelled))
        XCTAssertEqual(ff.note, OneTimeProduct.Companion.shared.CANCELLED)
        store.purchased(StoreKitStoreTests.id, .failure(StoreKitError.networkError(URLError(.notConnectedToInternet))))
        XCTAssertEqual(ff.note, OneTimeProduct.Companion.shared.CONFIRMING, "an error: checked again")
        store.purchased(StoreKitStoreTests.id, .success(.pending))
        XCTAssertEqual(ff.state.name, "PENDING")
        XCTAssertFalse(ff.unlocked, "pending unlocks nothing")
        XCTAssertTrue(store.waitingForApproval(StoreKitStoreTests.id))
        // Remembered a day, then forgotten.
        clock = clock.addingTimeInterval(StoreKitStore.askToBuyLifetime + 60)
        XCTAssertFalse(store.waitingForApproval(StoreKitStoreTests.id))
    }

    /// Two checks at once, started off the main actor (as the engine's callbacks may be): each runs on
    /// the main actor, so neither races the other, the updates listener or `acknowledge` over what the
    /// store remembers. Off it, `check()`'s main-queue precondition stops the test.
    func testChecksRunOnTheMainActorWhoeverStartsThem() async throws {
        let store = makeStore()
        store.purchased(StoreKitStoreTests.id, .success(.pending))
        // Each answer as its states' names (a Kotlin object can't leave a child task).
        let answers = await withTaskGroup(of: [String].self) { group -> [[String]] in
            for _ in 0..<2 { group.addTask { await store.check().map { $0.state.name } } }
            var all: [[String]] = []
            for await answer in group { all.append(answer) }
            return all
        }
        XCTAssertEqual(answers, [["PENDING"], ["PENDING"]], "both run, and both see the pending mark")
    }

    func testAskToBuyWaitsAsPendingThenTheApprovalUnlocks() async throws {
        session.askToBuyEnabled = true
        let marks = IosFiles.shared.memory()
        let ff = fullFlight(makeStore(marks: marks), IosFiles.shared.memory())
        try await buy(ff)
        try await eventually("pending") { ff.state.name == "PENDING" }
        XCTAssertFalse(ff.unlocked)
        XCTAssertEqual(ff.note, "Payment pending. Full Flight unlocks when it goes through.")
        // A resume while it waits: StoreKit lists no pending purchase, the remembered one keeps it pending.
        ff.refresh()
        try await eventually("checked") { ff.verified }
        XCTAssertEqual(ff.state.name, "PENDING")
        // The approval reaches the app through `Transaction.updates`. The test watches them too, so it tells
        // an approval the app missed (a bug: fails) from one StoreKitTest never sent (#74: on CI's iOS 26.2
        // simulator the pending mark was still there 10 s after the approval, and the purchase only showed in
        // the next test's check): then the check that coming back to the app makes must unlock it.
        let seen = Seen()
        let watcher = Task { @MainActor in
            for await result in StoreKit.Transaction.updates {
                if case .verified(let t) = result, t.productID == StoreKitStoreTests.id, t.revocationDate == nil {
                    seen.approval = true
                }
            }
        }
        defer { watcher.cancel() }
        try await pause()
        let t = try askToBuyTransaction()
        try session.approveAskToBuyTransaction(identifier: t.identifier)
        _ = try await poll(seconds: 10) { ff.state.name == "OWNED" }
        if ff.state.name != "OWNED" {
            if seen.approval {
                // StoreKit sent it: the app gets there by itself, with no resume to help.
                try await eventually("Full Flight to take the approval StoreKit sent") { ff.state.name == "OWNED" }
            } else {
                print("** StoreKitTest sent no Transaction.updates for the approval; checking as a resume does **")
                ff.refresh()
                try await eventually("owned once approved, on resume") { ff.state.name == "OWNED" }
            }
        }
        XCTAssertTrue(ff.unlocked)
        XCTAssertNil(marks.getString(key: "pendingSince:" + StoreKitStoreTests.id), "the pending mark is gone")
        try await eventually("the transaction finished") { await self.unfinishedCount() == 0 }
    }

    func testAskToBuyDeclinedUnlocksNothingAndEndsAfterADay() async throws {
        session.askToBuyEnabled = true
        let ff = fullFlight(makeStore(), IosFiles.shared.memory())
        try await buy(ff)
        try await eventually("pending") { ff.state.name == "PENDING" }
        let t = try askToBuyTransaction()
        try session.declineAskToBuyTransaction(identifier: t.identifier)
        try await pause()
        XCTAssertFalse(ff.unlocked, "declined: nothing unlocks")
        // StoreKit tells the app nothing about a decline: a day later the wait is over.
        clock = clock.addingTimeInterval(StoreKitStore.askToBuyLifetime + 60)
        ff.refresh()
        try await eventually("not pending any more") { ff.state.name == "NONE" }
        XCTAssertFalse(ff.unlocked)
        XCTAssertEqual(ff.note, OneTimeProduct.Companion.shared.DROPPED)
        XCTAssertFalse(ff.lapsed, "never owned, so nothing lapsed")
    }

    /// What StoreKit itself sent through `Transaction.updates` (a box: the watching task sets it).
    private final class Seen { var revocation = false; var approval = false }

    /// A refund while the app is open. StoreKit's one in-app signal is `Transaction.updates`; the app
    /// also checks on every resume. The test watches the updates itself, so it tells a revocation the
    /// app missed (a bug: fails) from one StoreKitTest never sent (seen on CI's iOS 26.2 simulator, PR
    /// #66): then the check that coming back to the app makes must relock it.
    func testARefundWhileTheAppIsOpenRelocks() async throws {
        let (ff, _) = try await bought()
        let seen = Seen()
        let watcher = Task { @MainActor in
            for await result in StoreKit.Transaction.updates {
                if case .verified(let t) = result, t.productID == StoreKitStoreTests.id, t.revocationDate != nil {
                    seen.revocation = true
                }
            }
        }
        defer { watcher.cancel() }
        try await pause()
        let t = try XCTUnwrap(session.allTransactions().first { $0.productIdentifier == StoreKitStoreTests.id })
        try session.refundTransaction(identifier: t.identifier)
        _ = try await poll(seconds: 10) { ff.state.name == "NONE" }
        if ff.state.name != "NONE" {
            if seen.revocation {
                // StoreKit sent it: the app gets there by itself, with no resume to help.
                try await eventually("Full Flight to take the revocation StoreKit sent") { ff.state.name == "NONE" }
            } else {
                print("** StoreKitTest sent no Transaction.updates for the refund; checking as a resume does **")
                ff.refresh()
                try await eventually("locked again on resume") { ff.state.name == "NONE" }
            }
        }
        XCTAssertFalse(ff.unlocked)
        XCTAssertTrue(ff.lapsed, "RESTORE is pointed to")
        XCTAssertEqual(ff.misses, 0, "cleared by the revocation itself, not by misses")
    }

    func testARefundRelocksOnTheNextLaunchWithNoDaysOfMisses() async throws {
        let (_, saved) = try await bought()
        // The app is closed, then the purchase is refunded.
        for s in stores { s.end() }
        try await refund()
        let next = fullFlight(makeStore(), saved)
        XCTAssertEqual(next.state.name, "OWNED", "the saved unlock, until StoreKit answers")
        next.refresh()
        try await eventually("locked on this launch") { next.state.name == "NONE" }
        XCTAssertFalse(next.unlocked)
        XCTAssertEqual(next.misses, 0, "cleared by the revocation itself, not by misses")
    }

    func testRestoreOnAFreshInstallUnlocks() async throws {
        _ = try await bought()
        for s in stores { s.end() }
        // Deleted and installed again: the unlock file is gone; the Apple Account still has the purchase.
        let fresh = fullFlight(makeStore(), IosFiles.shared.memory())
        XCTAssertEqual(fresh.state.name, "NONE")
        fresh.restore()
        try await eventually("restored") { fresh.state.name == "OWNED" }
        XCTAssertTrue(fresh.unlocked)
        XCTAssertEqual(fresh.note, "Full Flight restored.")
    }

    /// #94 (BH-2026-12-14-4): refunded, then asked for again with Ask to Buy. The request makes no transaction
    /// until it is answered, so `latest(for:)` is still the refunded one; a resume must still say pending.
    func testAskToBuyAfterARefundStaysPendingOnTheNextCheck() async throws {
        let (ff, _) = try await bought()
        try await refund()
        ff.refresh()
        try await eventually("locked after the refund") { ff.state.name == "NONE" }
        session.askToBuyEnabled = true
        try await buy(ff)
        try await eventually("pending") { ff.state.name == "PENDING" }
        // A resume while the grown-up hasn't answered yet.
        ff.refresh()
        try await eventually("checked") { ff.verified }
        XCTAssertEqual(ff.state.name, "PENDING", "the request is still waiting")
        XCTAssertNotEqual(ff.note, OneTimeProduct.Companion.shared.DROPPED)
        guard ff.state.name == "PENDING" else { return } // failed above: BUY would open a real purchase
        XCTAssertFalse(ff.buy(), "BUY stays off: no second request")
    }

    /// #94's sibling in the updates path: the refund's revocation reaches `Transaction.updates` only after a
    /// new Ask to Buy request was made. It must not end that request. The revoked transaction is handed to
    /// `storePurchases(from:)` directly instead of waiting on `Transaction.updates`, which StoreKitTest
    /// doesn't always deliver on CI (#66, #74).
    func testALateRevocationUpdateKeepsANewerAskToBuyPending() async throws {
        _ = try await bought()
        // The app is closed, so no store's updates listener takes the refund.
        for s in stores { s.end() }
        // Waits until StoreKit also stops listing the purchase as held: one still held makes a revocation say
        // nothing (#153), which isn't what this test is about (#207).
        try await refund()
        let latest = await StoreKit.Transaction.latest(for: StoreKitStoreTests.id)
        let update = try XCTUnwrap(latest, "StoreKit never showed the refund")
        let marks = IosFiles.shared.memory()
        let store = makeStore(marks: marks)
        // The new request: the sheet answers pending, which sets the mark.
        store.purchased(StoreKitStoreTests.id, .success(.pending))
        XCTAssertTrue(store.waitingForApproval(StoreKitStoreTests.id))
        // Then the late revocation update.
        let answer = await store.storePurchases(from: update)
        XCTAssertEqual(answer.map { $0.state.name }, ["REVOKED", "PENDING"], "the revocation, and the request still waiting")
        XCTAssertTrue(store.waitingForApproval(StoreKitStoreTests.id), "the revocation left the pending mark alone")
        XCTAssertNotNil(marks.getString(key: "pendingSince:" + StoreKitStoreTests.id))
    }

    /// Which Full Flight transactions `Transaction.updates` sent, in order, for a test's log.
    @MainActor private final class Order { var seen: [String] = [] }

    /// #153: refunded, then bought again. If the old purchase's revocation reaches the app after the new
    /// purchase (the app was closed through both, as on a second device that catches up), it must not take
    /// Full Flight away: the new purchase still holds it. As in the test above, the revoked transaction is
    /// also handed to `storePurchases(from:)` directly, since StoreKitTest's `Transaction.updates` delivery is
    /// unreliable on CI. The test logs the order StoreKitTest sent the updates in.
    func testALateRevocationOfAnOlderPurchaseLeavesTheNewerOneOwned() async throws {
        _ = try await bought()
        // The app is closed, then the purchase is refunded.
        for s in stores { s.end() }
        try await refund()
        guard let refunded = await StoreKit.Transaction.latest(for: StoreKitStoreTests.id),
              case .verified(let old) = refunded, old.revocationDate != nil else {
            return XCTFail("StoreKit never showed the refund")
        }
        let order = Order()
        let watcher = Task { @MainActor in
            for await result in StoreKit.Transaction.updates {
                guard case .verified(let t) = result, t.productID == StoreKitStoreTests.id else { continue }
                order.seen.append((t.id == old.id ? "old" : "new") + (t.revocationDate != nil ? " revoked" : ""))
            }
        }
        defer { watcher.cancel() }
        // Bought again, on a launch whose store hears every update from here on.
        let (ff, _) = try await bought()
        try await Task.sleep(nanoseconds: 3_000_000_000)
        print("** #153: Transaction.updates sent, in order: \(order.seen) **")
        XCTAssertEqual(ff.state.name, "OWNED", "after the updates StoreKitTest sent: \(order.seen)")
        let store = try XCTUnwrap(stores.last)
        // The late revocation itself.
        let answer = await store.storePurchases(from: refunded)
        XCTAssertEqual(answer.map { $0.state.name }, [], "the newer purchase still holds Full Flight: nothing to say")
    }
}
