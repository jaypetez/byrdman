import XCTest

extension XCTestCase {
    /// Launches [app] with [arguments], and with its sound off (#128): a UI test checks none, and the audio hardware
    /// can end the app on a slow simulator. The only launch in the UI tests (scripts/test-ui-run-passed.sh checks it).
    func launchSilent(_ app: XCUIApplication, _ arguments: [String]) {
        app.launchArguments = ["-silent"] + arguments
        app.launch()
    }
}
