import UIKit
import QuartzCore
import Metal
import ByrdmanEngine

/// Time since boot, counting sleep (`mach_continuous_time`): the game's clock for the grown-up check's
/// wait, which changing the date can't skip (declared in PrivacyInfo.xcprivacy, reason 35F9.1).
final class MachClock: NSObject, BootClock {
    private let numer: UInt64
    private let denom: UInt64

    override init() {
        var info = mach_timebase_info_data_t()
        mach_timebase_info(&info)
        numer = UInt64(info.numer)
        denom = UInt64(max(info.denom, 1))
        super.init()
    }

    func nanos() -> Int64 {
        Int64(mach_continuous_time() * numer / denom)
    }
}

/// A view drawn by Metal.
final class MetalView: UIView {
    override class var layerClass: AnyClass { CAMetalLayer.self }
    var metalLayer: CAMetalLayer { layer as! CAMetalLayer }
}

/// Frame times (#33): CPU (the Kotlin frame, building its triangles, encoding), the GPU's own time when
/// the device reports it, and the time between display refreshes. Worst and 99th percentile.
final class FrameStats {
    private(set) var cpu: [Double] = []
    private(set) var gpu: [Double] = []
    private(set) var interval: [Double] = []

    func add(cpuMs: Double, gpuMs: Double, intervalMs: Double) {
        cpu.append(cpuMs)
        gpu.append(gpuMs)
        if intervalMs > 0 { interval.append(intervalMs) }
        if cpu.count > 20_000 { reset() }
    }

    func reset() {
        cpu.removeAll(keepingCapacity: true)
        gpu.removeAll(keepingCapacity: true)
        interval.removeAll(keepingCapacity: true)
    }

    static func p99(_ v: [Double]) -> Double {
        if v.isEmpty { return 0 }
        let s = v.sorted()
        return s[min(s.count - 1, Int(Double(s.count) * 0.99))]
    }

    static func worst(_ v: [Double]) -> Double { v.max() ?? 0 }
    static func mean(_ v: [Double]) -> Double { v.isEmpty ? 0 : v.reduce(0, +) / Double(v.count) }

    var line: String {
        String(format: "cpu %.1f/%.1f  gpu %.1f/%.1f  frame %.1f/%.1f ms (p99/worst)",
               FrameStats.p99(cpu), FrameStats.worst(cpu), FrameStats.p99(gpu), FrameStats.worst(gpu),
               FrameStats.p99(interval), FrameStats.worst(interval))
    }

    func json(stage: String, gc: String, extra: String = "") -> String {
        func f(_ x: Double) -> String { String(format: "%.2f", x) }
        return "{\"stage\":\"\(stage)\",\"gc\":\"\(gc)\"\(extra),\"frames\":\(cpu.count)," +
            "\"cpuP99\":\(f(FrameStats.p99(cpu))),\"cpuWorst\":\(f(FrameStats.worst(cpu))),\"cpuMean\":\(f(FrameStats.mean(cpu)))," +
            "\"gpuP99\":\(f(FrameStats.p99(gpu))),\"gpuWorst\":\(f(FrameStats.worst(gpu)))," +
            "\"frameP99\":\(f(FrameStats.p99(interval))),\"frameWorst\":\(f(FrameStats.worst(interval))),\"frameMean\":\(f(FrameStats.mean(interval)))}"
    }
}

/// The game's one screen (#33): a Metal view the size of the window (or, for a layout test, a band of
/// it), stepped once per display refresh. Touches go to the game in drawable pixels, all fingers.
final class GameViewController: UIViewController {
    let game: IosGame
    private let gameView = MetalView()
    private var renderer: Renderer?
    private var link: CADisplayLink?
    private var controllers: Controllers?
    private let store: ByrdmanEngine.Store?
    private var lastTimestamp: CFTimeInterval = 0
    private var frames = 0
    let stats = FrameStats()
    /// Sound and haptics (#36): what the engine's cues ask for, played after each step.
    private(set) var audio: SoundQueue?
    private var haptics: GameHaptics?
    private let trackNames = IosSounds.shared.tracks

    #if DEBUG || TEST_HOOKS
    private let readout = UILabel()
    #endif

    #if TEST_HOOKS
    private var aspect: CGFloat = 0
    private let aspectButton = UIButton(type: .custom)
    private var timingStage: String?
    private var timingFrames = 0
    private var timingStart: CFTimeInterval = 0
    private var timingSeconds: Double = 20
    private var timingReplay = false
    private var timingGcStart: Int64 = -1
    #endif

    convenience init() {
        self.init(store: GameViewController.makeStore())
    }

    init(store: ByrdmanEngine.Store?) {
        self.store = store
        #if TEST_HOOKS
        if ProcessInfo.processInfo.arguments.contains("-resetSaves") { Testing.shared.resetRequested = true }
        #endif
        game = IosGame(clock: MachClock(), store: store)
        super.init(nibName: nil, bundle: nil)
        // Reduce Motion turned on or off while the game is open (#99), from Control Centre for one.
        NotificationCenter.default.addObserver(self, selector: #selector(readReduceMotion),
                                               name: UIAccessibility.reduceMotionStatusDidChangeNotification, object: nil)
    }

    @objc private func readReduceMotion() {
        game.phoneNoAnimations = UIAccessibility.isReduceMotionEnabled
    }

    /// Full Flight's store (#35): StoreKit 2, with its Ask to Buy marks in a file left out of backup.
    /// None in the unit tests' host app: its tests run StoreKit test sessions with stores of their own,
    /// and a second store listening there would finish their transactions.
    static func makeStore() -> ByrdmanEngine.Store? {
        #if TEST_HOOKS
        if ProcessInfo.processInfo.environment["XCTestConfigurationFilePath"] != nil { return nil }
        #endif
        return StoreKitStore(productIds: [FullFlight.Companion.shared.PRODUCT_ID],
                             marks: IosFiles.shared.open(name: IosFiles.shared.STORE_PENDING))
    }

    /// Whether the game makes its sound: always, but for a UI test's "-silent" (#128). On a slow simulator the
    /// audio server may not answer in time, and Core Audio then ends the app; AudioTests check the sound.
    static func wantsAudio(_ arguments: [String]) -> Bool {
        #if TEST_HOOKS
        return !arguments.contains("-silent")
        #else
        return true
        #endif
    }

    required init?(coder: NSCoder) { fatalError("not from a storyboard") }

    override var prefersStatusBarHidden: Bool { true }
    override var prefersHomeIndicatorAutoHidden: Bool { true }
    override var preferredScreenEdgesDeferringSystemGestures: UIRectEdge { .all }

    override func viewDidLoad() {
        super.viewDidLoad()
        // The launch screen's sky until the game's first frame (#101), not a flash of black.
        view.backgroundColor = UIColor(named: "LaunchSky")
        gameView.backgroundColor = view.backgroundColor
        gameView.isMultipleTouchEnabled = true
        gameView.isExclusiveTouch = false
        view.addSubview(gameView)
        // Pads and keyboards (#37): handlers set as each connects.
        controllers = Controllers(game: game)
        guard let device = MTLCreateSystemDefaultDevice(), let r = Renderer(device: device) else { return }
        renderer = r
        let layer = gameView.metalLayer
        layer.device = device
        layer.pixelFormat = r.colorFormat
        layer.framebufferOnly = true
        layer.isOpaque = true

        if GameViewController.wantsAudio(ProcessInfo.processInfo.arguments) {
            let a = SoundQueue()
            // A call or an alarm: the run waits on its pause menu, as when the app loses focus.
            a.onInterrupted = { [weak self] in self?.game.resignedActive() }
            audio = a
        }
        haptics = GameHaptics(view: gameView)

        #if DEBUG || TEST_HOOKS
        readout.font = .monospacedSystemFont(ofSize: 10, weight: .regular)
        readout.textColor = .white
        readout.backgroundColor = UIColor(white: 0, alpha: 0.45)
        readout.isUserInteractionEnabled = false
        readout.accessibilityIdentifier = "frameTimes"
        view.addSubview(readout)
        #endif

        #if TEST_HOOKS
        applyLaunchArguments()
        // A real resize of the game's view mid-run (the UI tests): fill, 21:9, 3:1, then fill again.
        aspectButton.backgroundColor = UIColor(white: 1, alpha: 0.02)
        aspectButton.accessibilityIdentifier = "hook:aspect"
        aspectButton.addTarget(self, action: #selector(nextAspect), for: .touchUpInside)
        view.addSubview(aspectButton)
        #endif

        let l = CADisplayLink(target: self, selector: #selector(step(_:)))
        l.preferredFrameRateRange = CAFrameRateRange(minimum: 60, maximum: 120, preferred: 120)
        l.add(to: .main, forMode: .common)
        link = l
    }

    override func viewDidLayoutSubviews() {
        super.viewDidLayoutSubviews()
        var frame = view.bounds
        #if TEST_HOOKS
        if aspect > 0 {
            // A band of the window at the asked shape, centred (the rest stays the launch screen's sky).
            let w = min(frame.width, frame.height * aspect)
            let h = min(frame.height, w / aspect)
            frame = CGRect(x: (frame.width - w) / 2, y: (frame.height - h) / 2, width: w, height: h)
        }
        aspectButton.frame = CGRect(x: view.bounds.width - 44, y: view.bounds.height - 44, width: 44, height: 44)
        #endif
        gameView.frame = frame
        let scale = view.window?.windowScene?.screen.nativeScale ?? traitCollection.displayScale
        gameView.contentScaleFactor = scale
        gameView.metalLayer.contentsScale = scale
        #if DEBUG || TEST_HOOKS
        readout.frame = CGRect(x: view.bounds.midX - 190, y: view.safeAreaInsets.top + 2, width: 380, height: 14)
        #endif
    }

    // MARK: - The frame

    @objc private func step(_ link: CADisplayLink) {
        guard let renderer = renderer else { return }
        let scale = gameView.contentScaleFactor
        let w = Int((gameView.bounds.width * scale).rounded())
        let h = Int((gameView.bounds.height * scale).rounded())
        guard w > 0, h > 0 else { return }
        let size = CGSize(width: w, height: h)
        if gameView.metalLayer.drawableSize != size { gameView.metalLayer.drawableSize = size }
        // The safe area inside the game's view, in pixels, and the window's own controls (iPadOS 26, #157).
        let insets = gameView.safeAreaInsets
        let controls = WindowControlsArea.rect(in: gameView)
        game.windowControls(left: Float(controls.minX * scale), top: Float(controls.minY * scale),
                            right: Float(controls.maxX * scale), bottom: Float(controls.maxY * scale))
        let t0 = CACurrentMediaTime()
        game.step(nanos: Int64(link.timestamp * 1_000_000_000), width: Int32(w), height: Int32(h), scale: Float(scale),
                  safeLeft: Float(insets.left * scale), safeTop: Float(insets.top * scale),
                  safeRight: Float(insets.right * scale), safeBottom: Float(insets.bottom * scale))
        playCues(dt: lastTimestamp > 0 ? link.timestamp - lastTimestamp : 0)
        // The screen stays on through hands-free moments, and may sleep after 5 idle minutes (#98).
        // Only on a change. UIKit heeds it only for the app in front.
        let app = UIApplication.shared
        if app.isIdleTimerDisabled != game.keepAwake { app.isIdleTimerDisabled = game.keepAwake }
        renderer.present(game.gpu, layer: gameView.metalLayer)
        let cpuMs = (CACurrentMediaTime() - t0) * 1000
        let intervalMs = lastTimestamp > 0 ? (link.timestamp - lastTimestamp) * 1000 : 0
        lastTimestamp = link.timestamp
        frames += 1
        // The first second (warming up: the atlas, the first layouts) isn't counted.
        if frames > 60 { stats.add(cpuMs: cpuMs, gpuMs: renderer.lastGpuMs, intervalMs: intervalMs) }

        #if DEBUG || TEST_HOOKS
        if frames % 30 == 0 { readout.text = " " + stats.line }
        #endif
        #if TEST_HOOKS
        // Not in a frame-time run: the accessibility tree is test work, not the game's.
        if frames % 6 == 0 && timingStage == nil { updateAccessibility(scale: scale) }
        timingTick()
        #endif
    }

    /// The frame's music, effects and buzz, as the engine chose them (#36); then they are cleared.
    private func playCues(dt: Double) {
        if let audio {
            let t = Int(game.musicTrack)
            audio.frame(dt: dt, track: t >= 0 && t < trackNames.count ? trackNames[t] : nil,
                        musicVolume: game.musicVolume, sfxVolume: game.sfxVolume,
                        effects: (0..<Int(game.soundCount)).map { game.sound(i: Int32($0)) })
        }
        let buzz = game.buzz
        if buzz != 0 { haptics?.play(buzz) }
        game.clearCues()
        // Ready for the next buzz while a run is on (a prepared generator stays ready for a few seconds).
        if frames % 90 == 0 && game.playing { haptics?.prepare() }
    }

    // MARK: - Touches

    private func id(_ t: UITouch) -> Int64 { Int64(ObjectIdentifier(t).hashValue) }

    private func point(_ t: UITouch) -> (Float, Float) {
        let p = t.location(in: gameView)
        let s = gameView.contentScaleFactor
        return (Float(p.x * s), Float(p.y * s))
    }

    override func touchesBegan(_ touches: Set<UITouch>, with event: UIEvent?) {
        for t in touches {
            let (x, y) = point(t)
            game.touchDown(id: id(t), x: x, y: y, timeMs: Int64(t.timestamp * 1000))
        }
    }

    override func touchesMoved(_ touches: Set<UITouch>, with event: UIEvent?) {
        for t in touches {
            let (x, y) = point(t)
            game.touchMove(id: id(t), x: x, y: y, timeMs: Int64(t.timestamp * 1000))
        }
    }

    override func touchesEnded(_ touches: Set<UITouch>, with event: UIEvent?) {
        for t in touches {
            let (x, y) = point(t)
            game.touchUp(id: id(t), x: x, y: y)
        }
    }

    override func touchesCancelled(_ touches: Set<UITouch>, with event: UIEvent?) {
        for t in touches { game.touchCancel(id: id(t)) }
    }

    // MARK: - Keys (#37)

    // A hardware keyboard's keys also come through UIKit. GCKeyboard (Controllers) reports them too, and is the
    // one used while it is connected; these are then only kept from the chain. Keys the game doesn't use go on up it.
    override var canBecomeFirstResponder: Bool { true }

    override func viewDidAppear(_ animated: Bool) {
        super.viewDidAppear(animated)
        becomeFirstResponder()
    }

    private func keys(_ presses: Set<UIPress>, down: Bool) -> Set<UIPress> {
        var rest = Set<UIPress>()
        for p in presses {
            let usage = Int32(truncatingIfNeeded: p.key?.keyCode.rawValue ?? 0)
            guard p.key != nil, game.isGameKey(usage: usage) else {
                if p.key != nil { game.noteInput() } // it still keeps the screen on (#98)
                rest.insert(p)
                continue
            }
            if usage == Self.escape {
                game.noteEscape(byCommand: false)
                // The key command had this press already (it can come first): keep it from the chain only.
                if now() - lastEscapeCommand < 0.5 { continue }
                if down { lastEscapePress = now() }
            }
            _ = game.keyboardKey(usage: usage, down: down, fromUIKit: true)
        }
        return rest
    }

    private static let escape = Int32(UIKeyboardHIDUsage.keyboardEscape.rawValue)
    private var lastEscapePress: CFTimeInterval = -10
    private var lastEscapeCommand: CFTimeInterval = -10

    /// The clock the Esc dedupe reads (tests set their own).
    var now: () -> CFTimeInterval = { CACurrentMediaTime() }

    // Esc also as a key command, ahead of the system's own use of it, in case UIKit keeps it from
    // pressesBegan. When pressesBegan had it (just now), the command does nothing: one press is one back.
    // A key command has no release: it is one press, down and up. It doesn't repeat while Esc is held, and a
    // command within 0.5 s of the last one is dropped too: each would be a fresh back (pause, unpause, ...).
    override var keyCommands: [UIKeyCommand]? {
        let esc = UIKeyCommand(input: UIKeyCommand.inputEscape, modifierFlags: [], action: #selector(escapeCommand))
        esc.wantsPriorityOverSystemBehavior = true
        esc.repeatBehavior = .nonRepeatable
        return [esc]
    }

    @objc func escapeCommand() {
        game.noteEscape(byCommand: true)
        let t = now()
        if t - lastEscapePress < 0.5 || t - lastEscapeCommand < 0.5 { return }
        lastEscapeCommand = t
        _ = game.keyboardKey(usage: Self.escape, down: true, fromUIKit: true)
        _ = game.keyboardKey(usage: Self.escape, down: false, fromUIKit: true)
    }

    override func pressesBegan(_ presses: Set<UIPress>, with event: UIPressesEvent?) {
        let rest = keys(presses, down: true)
        if !rest.isEmpty { super.pressesBegan(rest, with: event) }
    }

    override func pressesEnded(_ presses: Set<UIPress>, with event: UIPressesEvent?) {
        let rest = keys(presses, down: false)
        if !rest.isEmpty { super.pressesEnded(rest, with: event) }
    }

    override func pressesCancelled(_ presses: Set<UIPress>, with event: UIPressesEvent?) {
        let rest = keys(presses, down: false)
        if !rest.isEmpty { super.pressesCancelled(rest, with: event) }
    }

    // MARK: - Lifecycle

    func resignedActive() {
        game.resignedActive()
    }

    /// The scene is gone: saves once more, then lets the whole game go (#92).
    func disconnected() {
        game.disconnected()
        tearDown()
    }

    /// Stops everything that calls into this game or keeps it alive. The run loop holds the display link, and
    /// the link holds this controller, so no deinit runs (the pads' observers, the store's) until it is invalidated.
    private func tearDown() {
        link?.invalidate()
        link = nil
        controllers = nil
        audio?.suspend()
        audio = nil
        store?.end()
        game.tearDown()
        // Nobody is playing: the screen may sleep (#98). A new scene's first frame sets its own.
        UIApplication.shared.isIdleTimerDisabled = false
    }

    func becameActive() {
        game.becameActive()
        link?.isPaused = false
        lastTimestamp = 0
        audio?.resume()
    }

    func enteredBackground() {
        game.enteredBackground()
        link?.isPaused = true
        if let audio {
            // Not waited for (#128): iOS gives the app the time until the sound has stopped.
            let time = BackgroundTime("sound")
            audio.suspend { time.end() }
        }
    }

    /// Back from the background: Full Flight is checked with the App Store again (#35), as Android checks on resume.
    /// The game draws again now, not only once the scene is active (#156): a scene can be in the foreground without
    /// focus (an iPad window beside another app's, Control Centre over it), and it must not stay frozen on its last
    /// frame. The run stays paused, and sound waits for `becameActive`.
    func enteredForeground() {
        readReduceMotion()
        game.enteredForeground()
        link?.isPaused = false
        lastTimestamp = 0
    }

    // MARK: - Test hooks

    #if TEST_HOOKS
    private func argument(_ name: String) -> String? {
        let args = ProcessInfo.processInfo.arguments
        guard let i = args.firstIndex(of: name), i + 1 < args.count else { return nil }
        return args[i + 1]
    }

    private func applyLaunchArguments() {
        let args = ProcessInfo.processInfo.arguments
        if args.contains("-autopilot") { game.autopilot = true }
        if let s = argument("-speed"), let n = Int32(s) { game.speed = n }
        if let a = argument("-aspect"), let v = Double(a) { aspect = CGFloat(v) }
        // A frame-time run: "-timing 10-5:boss" plays stage 10-5 from its boss fight with the autopilot,
        // prints the frame times as one JSON line and exits. With "-replay" the autopilot's inputs are
        // worked out before the run and played back, so the frames measure the host, sim and renderer alone.
        if let t = argument("-timing") {
            let parts = t.split(separator: ":")
            let stage = String(parts[0])
            let boss = parts.count > 1 && parts[1] == "boss"
            if let s = argument("-seconds"), let v = Double(s) { timingSeconds = v }
            game.autopilot = true
            timingReplay = args.contains("-replay")
            // The last run's result goes first: the script must never read a stale one.
            if let docs = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask).first {
                try? FileManager.default.removeItem(at: docs.appendingPathComponent("frametimes.json"))
            }
            if timingReplay {
                game.startStageReplayed(id: stage, toBoss: boss, ticks: Int32((timingSeconds + 10) * 60 * Double(game.speed)))
            } else {
                game.startStage(id: stage, toBoss: boss)
            }
            timingStage = t
        } else if let s = argument("-stage") {
            game.startStage(id: s, toBoss: false)
        }
    }

    private func timingTick() {
        guard let stage = timingStage else { return }
        timingFrames += 1
        if timingFrames == 61 {
            timingStart = CACurrentMediaTime()
            timingGcStart = game.gcEpoch
        }
        if timingFrames > 61 && CACurrentMediaTime() - timingStart >= timingSeconds {
            let gc = argument("-gc") ?? "default"
            let gcs = max(0, game.gcEpoch - max(0, timingGcStart))
            let extra = ",\"mode\":\"\(timingReplay ? "replay" : "live")\",\"collections\":\(gcs)"
            let json = stats.json(stage: stage, gc: gc, extra: extra)
            print("FRAMETIMES " + json + " status=\"" + game.status() + "\"")
            fflush(stdout)
            // Also in a file (the script reads it if the console lost the line), then exit a moment later.
            if let docs = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask).first {
                try? (json + "\n").write(to: docs.appendingPathComponent("frametimes.json"), atomically: true, encoding: .utf8)
            }
            timingStage = nil
            DispatchQueue.main.asyncAfter(deadline: .now() + 1) { exit(0) }
        }
    }

    @objc private func nextAspect() {
        let order: [CGFloat] = [0, 21.0 / 9.0, 3.0, 0]
        let i = order.firstIndex(of: aspect) ?? 0
        aspect = order[(i + 1) % (order.count - 1)]
        view.setNeedsLayout()
    }

    private var lastElements = "-" // never a real key, so the first update builds the list

    /// The status element: one, kept, its label updated (#37). Rebuilt every few frames, as it was, a UI test's
    /// read could miss it for seconds at a time on the iPhone while a run ticked (the #63 flake class).
    private var statusElement: UIAccessibilityElement?

    /// The game's buttons as accessibility elements (the UI tests tap them by id), and its status.
    private func updateAccessibility(scale: CGFloat) {
        let now = game.status()
        let status: UIAccessibilityElement
        if let e = statusElement {
            status = e
        } else {
            status = UIAccessibilityElement(accessibilityContainer: gameView)
            status.accessibilityIdentifier = "status"
            status.accessibilityFrameInContainerSpace = CGRect(x: 0, y: 0, width: 2, height: 2)
            statusElement = status
        }
        if status.accessibilityLabel != now { status.accessibilityLabel = now }
        var key = ""
        let n = Int(game.buttonCount())
        var specs: [(String, CGRect)] = []
        for i in 0..<n {
            let k = Int32(i)
            let r = CGRect(x: CGFloat(game.buttonLeft(i: k)) / scale, y: CGFloat(game.buttonTop(i: k)) / scale,
                           width: CGFloat(game.buttonRight(i: k) - game.buttonLeft(i: k)) / scale,
                           height: CGFloat(game.buttonBottom(i: k) - game.buttonTop(i: k)) / scale)
            let id = game.buttonId(i: k)
            specs.append((id, r))
            key += "|\(id)@\(Int(r.minX)),\(Int(r.minY)),\(Int(r.width)),\(Int(r.height))"
        }
        if key == lastElements { return }
        lastElements = key
        var elements: [Any] = [status]
        for (id, r) in specs {
            let e = UIAccessibilityElement(accessibilityContainer: gameView)
            e.accessibilityIdentifier = id
            e.accessibilityLabel = id
            e.accessibilityTraits = .button
            e.accessibilityFrameInContainerSpace = r
            elements.append(e)
        }
        gameView.accessibilityElements = elements
    }
    #endif
}

/// Time to finish something after the app went to the background, until [end] or iOS says it is up.
@MainActor
private final class BackgroundTime {
    private var task = UIBackgroundTaskIdentifier.invalid

    init(_ name: String) {
        task = UIApplication.shared.beginBackgroundTask(withName: name) { self.end() }
    }

    func end() {
        if task == .invalid { return }
        UIApplication.shared.endBackgroundTask(task)
        task = .invalid
    }
}
