import Foundation
import StoreKit
import ByrdmanEngine

/// Full Flight's store on iOS (#35): StoreKit 2 behind the shared engine's `Store`, as Android's
/// `PlayStore` is Play Billing behind it. The rules (what unlocks, what a check that finds nothing
/// means, when a purchase is finished) are the engine's `OneTimeProduct`; this only answers it.
///
/// - Prices: `Product.products(for:)`, the store's own formatted price (never one of ours).
/// - Buying: `Product.purchase()`. A pending answer (Ask to Buy, or a payment step still to come) maps
///   to the engine's PENDING; a grown-up's approval arrives later through `Transaction.updates`.
/// - Updates: `Transaction.updates` is listened to from `connect` (at launch), so a purchase approved
///   later, made on another device, refunded or revoked reaches the engine while the app is open.
/// - Checks (launch and every resume): `Transaction.currentEntitlements`. A product that isn't held is
///   looked up with `Transaction.latest(for:)`: a revocation date there is the App Store saying it was
///   taken back (REVOKED, which clears the unlock at once); nothing there is an ordinary empty answer.
/// - RESTORE: `AppStore.sync()` first (it may ask for the Apple Account's password, so only there),
///   then the same check.
/// - Acknowledge: `transaction.finish()`, after the engine has saved the unlock.
/// - Only transactions StoreKit verified (signed by the App Store for this app) grant anything.
///
/// StoreKit lists no pending purchases, so a pending one is remembered here ([marks], a file left out
/// of backup) for a day: Apple drops an Ask to Buy request nobody answered within 24 hours, and a
/// declined one sends the app nothing. After that the next check finds nothing and the engine says
/// the payment didn't go through. Only a purchase of the product (or the day running out) clears the
/// mark: a revocation is of an earlier purchase and says nothing about a request made since (#94).
///
/// Called on the main thread; every answer is handed back on the main thread. What it remembers
/// ([unfinished], the pending marks) is touched only on the main actor: the check, the updates
/// listener and `acknowledge` all run there, so none of them can race another.
final class StoreKitStore: NSObject, ByrdmanEngine.Store {
    /// How long a purchase waits for a grown-up's approval before it counts as not gone through.
    static let askToBuyLifetime: TimeInterval = 24 * 60 * 60

    private let productIds: [String]
    private let marks: ByrdmanEngine.KeyValue
    private let now: () -> Date
    private var listener: StoreListener?
    private var products: [String: StoreKit.Product] = [:]
    /// Verified transactions not finished yet, by token (the transaction's id), for `acknowledge`.
    @MainActor private var unfinished: [String: StoreKit.Transaction] = [:]
    private var updates: Task<Void, Never>?

    /// [productIds]: the products the app sells (Full Flight). [marks]: where pending purchases are remembered.
    init(productIds: [String], marks: ByrdmanEngine.KeyValue, now: @escaping () -> Date = { Date() }) {
        self.productIds = productIds
        self.marks = marks
        self.now = now
        super.init()
    }

    deinit {
        updates?.cancel()
    }

    // MARK: - Store

    var unlocksEverything: Bool { false }

    func connect(listener: StoreListener) {
        self.listener = listener
        guard updates == nil else { return }
        updates = Task { @MainActor [weak self] in
            for await result in StoreKit.Transaction.updates {
                guard let self else { return }
                let purchases = await self.storePurchases(from: result)
                // Nothing to say (an old revocation, #153): no update, so a check in flight isn't overtaken.
                if !purchases.isEmpty { self.deliver(.ok, purchases) }
            }
        }
    }

    func queryPrice(productId: String, done: @escaping (String?) -> Void) {
        Task { @MainActor [weak self] in
            let found = try? await StoreKit.Product.products(for: [productId])
            let product = found?.first(where: { $0.id == productId })
            // Answered (no error): what the App Store gave, or nothing if it doesn't sell it (#203).
            if found != nil { self?.products[productId] = product }
            done(product?.displayPrice ?? (found == nil ? nil : ""))
        }
    }

    func launchPurchase(productId: String) -> Bool {
        guard let product = products[productId] else { return false }
        Task { @MainActor [weak self] in
            let result: Result<StoreKit.Product.PurchaseResult, Error>
            do {
                result = .success(try await product.purchase(options: []))
            } catch {
                result = .failure(error)
            }
            self?.purchased(productId, result)
        }
        return true
    }

    func queryPurchases(done: @escaping ([StorePurchase]?) -> Void) {
        Task { @MainActor [weak self] in
            guard let self else { return }
            done(await self.check())
        }
    }

    /// RESTORE only: `AppStore.sync()`. A sync that failed (offline, the sign-in cancelled) is reported,
    /// and the engine then takes a check that finds nothing as no answer ("couldn't reach").
    func syncPurchases(done: @escaping (KotlinBoolean) -> Void) {
        Task { @MainActor in
            var synced = true
            do {
                try await AppStore.sync()
            } catch {
                synced = false
            }
            done(KotlinBoolean(value: synced))
        }
    }

    func acknowledge(token: String, done: @escaping (KotlinBoolean) -> Void) {
        Task { @MainActor [weak self] in
            guard let self else { return }
            var transaction = self.unfinished[token]
            if transaction == nil {
                for await result in StoreKit.Transaction.unfinished {
                    if case .verified(let t) = result, String(t.id) == token { transaction = t }
                }
            }
            guard let transaction else {
                done(KotlinBoolean(value: false))
                return
            }
            await transaction.finish()
            self.unfinished[token] = nil
            done(KotlinBoolean(value: true))
        }
    }

    func end() {
        listener = nil
        updates?.cancel()
        updates = nil
    }

    // MARK: - What StoreKit said, for the engine

    /// The purchase sheet's answer, for the engine (the tests hand it answers directly too).
    @MainActor func purchased(_ productId: String, _ result: Result<StoreKit.Product.PurchaseResult, Error>) {
        switch result {
        case .success(.success(let verification)):
            // The sheet's own purchase: never a revocation, so [purchases] needs no look at what else is held.
            deliver(.ok, purchases(from: verification))
        case .success(.pending):
            // Ask to Buy, or a payment step still to come: nothing unlocks until it is approved.
            setMark(productId)
            deliver(.ok, [pendingPurchase(productId)])
        case .success(.userCancelled):
            deliver(.cancelled, [])
        case .success:
            deliver(.failed, [])
        case .failure(let error):
            if let e = error as? StoreKitError, case .userCancelled = e {
                deliver(.cancelled, [])
            } else {
                // The engine checks the purchases again: an error can still come after a payment.
                deliver(.failed, [])
            }
        }
    }

    /// One update from `Transaction.updates` as the engine sees it, or nothing.
    /// A revocation of an older purchase while a newer one still holds the product (refunded, then bought
    /// again; the old refund reaches this device late) says nothing (#153): reported, it would lock what the
    /// player owns, and the engine clears an owned product on a revocation at once. It is still finished.
    /// Not private: the tests call it directly, since StoreKitTest's `Transaction.updates` delivery is
    /// unreliable on CI (#66, #74).
    @MainActor func storePurchases(from result: VerificationResult<StoreKit.Transaction>) async -> [StorePurchase] {
        if case .verified(let t) = result, t.revocationDate != nil, await heldByAnother(t) {
            Task { await t.finish() }
            return []
        }
        return purchases(from: result)
    }

    /// Whether a verified, unrevoked transaction other than [old] holds [old]'s product now.
    @MainActor private func heldByAnother(_ old: StoreKit.Transaction) async -> Bool {
        for await result in StoreKit.Transaction.currentEntitlements {
            if case .verified(let t) = result, t.productID == old.productID, t.id != old.id, t.revocationDate == nil { return true }
        }
        return false
    }

    /// One transaction as the engine sees it. Unverified ones grant nothing (Android: a bad signature).
    /// A revocation is of an earlier purchase, so it doesn't end a request still waiting for a grown-up
    /// (#94): that one is reported with it, and the engine ranks PENDING above REVOKED.
    @MainActor private func purchases(from result: VerificationResult<StoreKit.Transaction>) -> [StorePurchase] {
        switch result {
        case .verified(let t):
            let token = String(t.id)
            if t.revocationDate != nil {
                // Taken back: finished here, so it isn't handed over again at every launch.
                Task { await t.finish() }
                let revoked = StorePurchase(productId: t.productID, token: token, state: PurchaseState.revoked, acknowledged: true)
                if waitingForApproval(t.productID) { return [revoked, pendingPurchase(t.productID)] }
                return [revoked]
            }
            clearMark(t.productID)
            unfinished[token] = t
            return [StorePurchase(productId: t.productID, token: token, state: PurchaseState.purchased, acknowledged: false)]
        case .unverified(let t, _):
            return [StorePurchase(productId: t.productID, token: String(t.id), state: PurchaseState.other, acknowledged: false)]
        }
    }

    /// The check: what the Apple Account holds now, what was taken back, and what still waits for approval.
    /// On the main actor, whoever calls it (#35 review: off it, two checks raced [unfinished] and the marks).
    @MainActor func check() async -> [StorePurchase] {
        dispatchPrecondition(condition: .onQueue(.main))
        var notFinished = Set<UInt64>()
        for await result in StoreKit.Transaction.unfinished {
            if case .verified(let t) = result {
                notFinished.insert(t.id)
                unfinished[String(t.id)] = t
            }
        }
        var found: [StorePurchase] = []
        var held = Set<String>()
        for await result in StoreKit.Transaction.currentEntitlements {
            switch result {
            case .verified(let t):
                if t.revocationDate != nil { continue }
                held.insert(t.productID)
                clearMark(t.productID)
                found.append(StorePurchase(productId: t.productID, token: String(t.id), state: PurchaseState.purchased,
                                           acknowledged: !notFinished.contains(t.id)))
            case .unverified(let t, _):
                found.append(StorePurchase(productId: t.productID, token: String(t.id), state: PurchaseState.other, acknowledged: false))
            }
        }
        for id in productIds where !held.contains(id) {
            if let latest = await StoreKit.Transaction.latest(for: id), case .verified(let t) = latest, t.revocationDate != nil {
                found.append(StorePurchase(productId: id, token: String(t.id), state: PurchaseState.revoked, acknowledged: true))
            }
            // Not `else`: an Ask to Buy request makes no transaction until it is answered, so after a refund
            // `latest(for:)` is still the refunded one while a new request waits (#94). Both are reported.
            if waitingForApproval(id) {
                found.append(pendingPurchase(id))
            }
        }
        return found
    }

    /// A purchase still waiting (for a grown-up, or a payment step): StoreKit has no transaction for it yet.
    private func pendingPurchase(_ id: String) -> StorePurchase {
        StorePurchase(productId: id, token: "", state: PurchaseState.pending, acknowledged: false)
    }

    @MainActor private func deliver(_ answer: StoreAnswer, _ purchases: [StorePurchase]) {
        listener?.onPurchasesUpdated(answer: answer, purchases: purchases)
    }

    // MARK: - Pending purchases (StoreKit lists none)

    private func markKey(_ id: String) -> String { "pendingSince:" + id }

    @MainActor private func setMark(_ id: String) {
        marks.putString(key: markKey(id), value: String(Int64(now().timeIntervalSince1970 * 1000)))
    }

    @MainActor private func clearMark(_ id: String) {
        if marks.getString(key: markKey(id)) != nil { marks.putString(key: markKey(id), value: nil) }
    }

    /// Pending since less than a day (either way: a clock set back doesn't keep it forever).
    @MainActor func waitingForApproval(_ id: String) -> Bool {
        guard let text = marks.getString(key: markKey(id)), let ms = Int64(text) else { return false }
        let age = now().timeIntervalSince(Date(timeIntervalSince1970: Double(ms) / 1000))
        if abs(age) < Self.askToBuyLifetime { return true }
        clearMark(id)
        return false
    }
}
