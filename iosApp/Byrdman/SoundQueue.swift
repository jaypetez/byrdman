import AVFoundation
import QuartzCore

/// What the game's frames asked for and the sound hasn't taken yet (#128). However long the sound is busy, it is
/// one request: the latest track and volumes, the time of all its frames, and the effects still worth hearing.
/// Pure, so the tests check it without sound.
struct SoundRequest: Equatable {
    /// An effect waiting longer than this is dropped: a jump heard late is worse than one not heard.
    static let effectLife: Double = 0.25

    struct Effect: Equatable {
        var id: String
        var at: Double
    }

    var dt: Double = 0
    var track: String?
    var musicVolume: Float = 0
    var sfxVolume: Float = 0
    var effects: [Effect] = []

    /// One more frame's wishes, at time [now] (seconds).
    mutating func add(dt more: Double, track t: String?, musicVolume mv: Float, sfxVolume sv: Float, effects ids: [String], now: Double) {
        dt += more
        track = t
        musicVolume = mv
        sfxVolume = sv
        effects.removeAll { now - $0.at > SoundRequest.effectLife }
        effects += ids.map { Effect(id: $0, at: now) }
    }

    /// The effects still worth playing at [now].
    func fresh(_ now: Double) -> [String] { effects.filter { now - $0.at <= SoundRequest.effectLife }.map(\.id) }
}

/// The game's sound, off the main thread (#128). Starting the audio hardware waits on the system's audio server,
/// for seconds when that is slow, and any other call on the engine then waits behind it. So [GameAudio] is made,
/// used and let go on one queue of its own, and the main thread only leaves it requests, never waiting. (Core
/// Audio ends the app itself when the server never answers: nothing here can stop that.)
///
/// Called from the main thread only.
final class SoundQueue {
    /// One for the app: a closed scene's sound stops before the next one's starts.
    static let shared = DispatchQueue(label: "byrdman.audio", qos: .userInitiated)

    /// The sound itself: touched on [queue] only.
    private final class Player {
        var audio: GameAudio?
    }

    private let queue: DispatchQueue
    private let player = Player()
    private let lock = NSLock()
    /// The request waiting (under [lock]). Nil: none, so the next frame's has to be sent for.
    private var waiting: SoundRequest?

    private let clock: () -> Double
    private let center: NotificationCenter
    private var observer: NSObjectProtocol?

    /// Called on the main thread when an interruption begins (a call): the game pauses its run. At once, not
    /// after whatever the sound is busy with: the game runs on meanwhile.
    var onInterrupted: (() -> Void)?

    /// [make] makes the sound, on [queue]. [clock] (seconds) and [center] are the tests' to replace.
    init(queue: DispatchQueue = SoundQueue.shared, clock: @escaping () -> Double = { CACurrentMediaTime() },
         center: NotificationCenter = .default,
         make: @escaping (DispatchQueue) -> GameAudio = { GameAudio(home: $0) }) {
        self.queue = queue
        self.clock = clock
        self.center = center
        let player = self.player
        queue.async { player.audio = make(queue) }
        observer = center.addObserver(forName: AVAudioSession.interruptionNotification, object: nil, queue: nil) { [weak self] n in
            guard GameAudio.interruptionBegins(n.userInfo ?? [:]) else { return }
            DispatchQueue.main.async { self?.onInterrupted?() }
        }
    }

    deinit {
        if let observer { center.removeObserver(observer) }
        // Let go where it was used, whichever thread lets go of this.
        let player = self.player
        queue.async { player.audio = nil }
    }

    /// The frame's wishes, [dt] seconds after the last: the track (nil: none), the volumes (0...1), the effects.
    func frame(dt: Double, track: String?, musicVolume: Float, sfxVolume: Float, effects: [String]) {
        lock.lock()
        let send = waiting == nil
        var r = waiting ?? SoundRequest()
        r.add(dt: dt, track: track, musicVolume: musicVolume, sfxVolume: sfxVolume, effects: effects, now: clock())
        waiting = r
        lock.unlock()
        if send { queue.async { [weak self] in self?.take() } }
    }

    /// On [queue]: plays what is waiting.
    private func take() {
        lock.lock()
        let r = waiting
        waiting = nil
        lock.unlock()
        guard let r, let audio = player.audio else { return }
        audio.update(dt: r.dt, track: r.track, musicVolume: r.musicVolume, sfxVolume: r.sfxVolume)
        // Asked after the update, which may have waited for the engine to start.
        for id in r.fresh(clock()) { audio.play(id) }
    }

    /// The app went to the background, or its scene closed. [done] is called on the main thread once the sound has
    /// stopped, so the app can ask iOS for the time that takes.
    func suspend(done: (@MainActor () -> Void)? = nil) {
        let player = self.player
        queue.async {
            player.audio?.suspend()
            if let done { DispatchQueue.main.async { done() } }
        }
    }

    /// The app is back in front.
    func resume() {
        let player = self.player
        queue.async { player.audio?.resume() }
    }
}
