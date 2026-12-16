import XCTest
@testable import Byrdman

/// The StoreKit tests' wait for a clean start (#134), on a clock of its own.
@MainActor
final class ClearingTests: XCTestCase {
    private var time = Date(timeIntervalSince1970: 1_800_000_000)
    private var clears = 0
    private var reads = 0

    /// Runs the wait on [answers], each the seconds a read takes and what it shows; the last one repeats.
    private func run(_ answers: [(seconds: Double, left: String?)], pause: Double = 0.5) async throws -> String? {
        try await Clearing(
            read: {
                let a = answers[min(self.reads, answers.count - 1)]
                self.reads += 1
                self.time += a.seconds
                return a.left
            },
            clear: { self.clears += 1 },
            now: { self.time },
            pause: { self.time += pause }
        ).run()
    }

    /// Main's run 49720570977: over a minute in setUp and no leftover seen, most likely a slow first answer.
    func testASlowFirstAnswerIsNotALeftover() async throws {
        let seen = try await run([(64, nil), (0.01, nil)])
        XCTAssertNil(seen)
        XCTAssertEqual(reads, 2, "empty is still read twice")
    }

    func testASlowPauseAfterAnEmptyReadIsNotALeftover() async throws {
        let seen = try await run([(0.01, nil)], pause: 40)
        XCTAssertNil(seen)
        XCTAssertEqual(reads, 2)
    }

    func testALeftoverSeenAfterASlowFirstAnswerHasTimeToGo() async throws {
        let seen = try await run([(64, "1 held"), (0.01, "1 held"), (0.01, nil), (0.01, "1 unfinished"), (0.01, nil)])
        XCTAssertEqual(seen, "1 unfinished", "what was seen last")
        XCTAssertEqual(reads, 6, "two empty reads in a row, not two in all")
    }

    func testALeftoverFirstSeenAfterAStallHasTimeToGo() async throws {
        let seen = try await run([(0.01, nil), (40, "1 held"), (0.01, nil)])
        XCTAssertEqual(seen, "1 held")
        XCTAssertEqual(reads, 4)
    }

    /// Never two empty reads in a row: the budget isn't started again each time.
    func testALeftoverThatComesAndGoesFails() async throws {
        do {
            _ = try await run((0..<200).map { (seconds: 0.01, left: $0 % 2 == 0 ? "1 held" : nil) })
            XCTFail("a leftover that keeps coming back must fail the test")
        } catch is Leftovers {}
        XCTAssertLessThan(reads, 100)
    }

    func testALeftoverThatStaysFails() async throws {
        let start = time
        do {
            _ = try await run([(0.01, "1 held")])
            XCTFail("a real leftover must fail the test")
        } catch let e as Leftovers {
            XCTAssertTrue(e.description.hasSuffix(": 1 held"), e.description)
        }
        XCTAssertEqual(time.timeIntervalSince(start), Clearing.budget, accuracy: 1)
        XCTAssertGreaterThan(clears, 10, "cleared again on the way")
    }
}
