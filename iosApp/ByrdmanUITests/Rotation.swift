import XCTest

/// What both UI-test classes need to turn the device.
extension XCTestCase {
    /// Turns the device to [o] only if it isn't already. The setter itself records a failure when the simulator
    /// doesn't confirm the turn in time (#63), even when the turn then happens; that one is expected (non-strict),
    /// so the caller must then wait for the window's shape in the status line, which is the real check (on iPad:
    /// the iPhone app is landscape whichever way the device is held, so there the turn doesn't matter).
    /// The only expected failure in the suite: CI counts a test that has one as passed (#127).
    func turnDevice(_ o: UIDeviceOrientation) {
        if XCUIDevice.shared.orientation == o { return }
        let stop = continueAfterFailure
        continueAfterFailure = true
        XCTExpectFailure("the simulator may not confirm a turn in time (#63)", strict: false) {
            XCUIDevice.shared.orientation = o
        }
        continueAfterFailure = stop
    }

    /// The game's window (`window=WxH` in the status), or nil.
    func window(_ s: String) -> (w: Int, h: Int)? {
        guard let r = s.range(of: "window=") else { return nil }
        let parts = s[r.upperBound...].prefix { $0.isNumber || $0 == "x" }.split(separator: "x")
        guard parts.count == 2, let w = Int(parts[0]), let h = Int(parts[1]), w > 0, h > 0 else { return nil }
        return (w, h)
    }
}
