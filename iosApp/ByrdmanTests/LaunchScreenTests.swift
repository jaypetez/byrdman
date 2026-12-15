import XCTest
@testable import Byrdman

/// The launch screen's colour and picture are in the built app under the names Info.plist gives iOS (#101):
/// a wrong name shows a blank launch screen and no error. What they look like is StoreGraphicsTest's, on the JVM.
final class LaunchScreenTests: XCTestCase {
    func testTheLaunchScreensColourAndPictureAreInTheApp() throws {
        let launch = try XCTUnwrap(Bundle.main.object(forInfoDictionaryKey: "UILaunchScreen") as? [String: Any])
        let colourName = try XCTUnwrap(launch["UIColorName"] as? String)
        let sky = try XCTUnwrap(UIColor(named: colourName), colourName)
        let pictureName = try XCTUnwrap(launch["UIImageName"] as? String)
        let picture = try XCTUnwrap(UIImage(named: pictureName), pictureName)
        XCTAssertEqual(picture.size, CGSize(width: 288, height: 288))

        // The game's view carries on in the same colour until its first frame.
        let vc = GameViewController()
        vc.loadViewIfNeeded()
        XCTAssertEqual(vc.view.backgroundColor, sky)
        vc.disconnected() // its display link would keep it (#92)
    }
}
