import Foundation

/// Thrown when StoreKit still holds an earlier test's transactions: the test would run on them.
struct Leftovers: Error, CustomStringConvertible { let description: String }

/// The wait in StoreKitStoreTests' setUp for StoreKit to show an earlier test's transactions cleared (#74),
/// apart from StoreKit so ClearingTests can check it with a clock of its own (#134).
@MainActor
struct Clearing {
    /// How long a leftover may go on showing, in seconds of wall time, not a count of polls (#104): on a stalled
    /// simulator each poll ran long.
    static let budget: TimeInterval = 30

    /// What StoreKit still holds, or nil for nothing.
    let read: () async -> String?
    let clear: () -> Void
    var now: () -> Date = { Date() }
    var pause: () async throws -> Void = { try await Task.sleep(nanoseconds: 500_000_000) }

    /// Clears, then waits for two empty reads in a row: one can be a moment before a late purchase (or the rest
    /// of a half-applied clear) shows up. Returns the last leftovers seen, nil if there were none.
    ///
    /// The budget starts when a leftover is first seen, and only a leftover can fail the wait. It used to start
    /// before the first read: on a fresh simulator it ran out, most likely on a slow first answer, and the first
    /// test failed for leftovers nobody had seen (#134).
    func run() async throws -> String? {
        clear()
        var last: String?
        var emptyReads = 0
        var end: Date?
        var polls = 0
        while true {
            if let left = await read() {
                // Kept through empty reads, so a leftover that comes and goes can't hold the wait for good.
                let deadline = end ?? now().addingTimeInterval(Clearing.budget)
                end = deadline
                emptyReads = 0
                last = left
                if now() >= deadline {
                    throw Leftovers(description: "StoreKit still holds an earlier test's transactions \(Int(Clearing.budget)) s after they were first seen: \(left)")
                }
                // A purchase that lands after the clear (an Ask to Buy approved late) is cleared again.
                if polls % 4 == 3 { clear() }
            } else {
                emptyReads += 1
                if emptyReads >= 2 { return last }
            }
            polls += 1
            try await pause()
        }
    }
}
