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
    func run() async throws -> String? {
        let end = now().addingTimeInterval(Clearing.budget)
        clear()
        var last: String?
        var emptyReads = 0
        var polls = 0
        while now() < end {
            defer { polls += 1 }
            guard let left = await read() else {
                emptyReads += 1
                if emptyReads >= 2 { return last }
                try await pause()
                continue
            }
            emptyReads = 0
            last = left
            if polls % 4 == 3 { clear() }
            try await pause()
        }
        throw Leftovers(description: "StoreKit still holds an earlier test's transactions 30 s after clearTransactions(): \(last ?? "?")")
    }
}
