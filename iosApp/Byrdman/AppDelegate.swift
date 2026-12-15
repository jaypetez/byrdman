import UIKit
import ByrdmanEngine

@main
final class AppDelegate: UIResponder, UIApplicationDelegate {
    func application(_ application: UIApplication, didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]?) -> Bool {
        true
    }

    func application(_ application: UIApplication, configurationForConnecting connectingSceneSession: UISceneSession,
                     options: UIScene.ConnectionOptions) -> UISceneConfiguration {
        UISceneConfiguration(name: "Default", sessionRole: connectingSceneSession.role)
    }
}

/// The one window (#33). Its size can change at any time on iPad (resizable windows, rotation): the game
/// lays itself out from the drawable's size every frame. Focus loss pauses a run; the background saves.
final class SceneDelegate: UIResponder, UIWindowSceneDelegate {
    var window: UIWindow?
    private var controller: GameViewController?

    func scene(_ scene: UIScene, willConnectTo session: UISceneSession, options connectionOptions: UIScene.ConnectionOptions) {
        guard let windowScene = scene as? UIWindowScene else { return }
        let vc = GameViewController()
        // A narrower window would squeeze the HUD's columns together (Viewport.MIN_WIDTH_PT, issue #33's R4 finding).
        windowScene.sizeRestrictions?.minimumSize = CGSize(width: CGFloat(vc.game.minWidthPoints), height: CGFloat(vc.game.minHeightPoints))
        let w = UIWindow(windowScene: windowScene)
        w.rootViewController = vc
        w.makeKeyAndVisible()
        window = w
        controller = vc
    }

    func sceneWillResignActive(_ scene: UIScene) {
        controller?.resignedActive()
    }

    func sceneDidBecomeActive(_ scene: UIScene) {
        controller?.becameActive()
    }

    func sceneDidEnterBackground(_ scene: UIScene) {
        controller?.enteredBackground()
    }

    /// The scene is going away (discarded, or its window closed): save once more (#91).
    func sceneDidDisconnect(_ scene: UIScene) {
        controller?.disconnected()
        // The process can live on and connect a new scene, with a new game: this one must not stay beside it (#92).
        controller = nil
        window = nil
    }

    func sceneWillEnterForeground(_ scene: UIScene) {
        controller?.enteredForeground()
    }
}
