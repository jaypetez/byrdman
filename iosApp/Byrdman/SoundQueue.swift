import Foundation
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

    /// Called on the main thread when an interruption begins (a call): the game pauses its run.
    var onInterrupted: (() -> Void)?

    /// [make] makes the sound, on [queue].
    init(queue: DispatchQueue = SoundQueue.shared,
         make: @escaping (DispatchQueue) -> GameAudio = { GameAudio(home: $0) }) {
        self.queue = queue
        let player = self.player
        queue.async { [weak self] in
            let a = make(queue)
            a.onInterrupted = { DispatchQueue.main.async { self?.onInterrupted?() } }
            player.audio = a
        }
    }

    deinit {
        // Let go where it was used, whichever thread lets go of this.
        let player = self.player
        queue.async { player.audio = nil }
    }

    /// The frame's wishes, [dt] seconds after the last: the track (nil: none), the volumes (0...1), the effects.
    func frame(dt: Double, track: String?, musicVolume: Float, sfxVolume: Float, effects: [String]) {
        lock.lock()
        let send = waiting == nil
        var r = waiting ?? SoundRequest()
        r.add(dt: dt, track: track, musicVolume: musicVolume, sfxVolume: sfxVolume, effects: effects, now: SoundQueue.now())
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
        for id in r.fresh(SoundQueue.now()) { audio.play(id) }
    }

    /// The app went to the background, or its scene closed.
    func suspend() {
        let player = self.player
        queue.async { player.audio?.suspend() }
    }

    /// The app is back in front.
    func resume() {
        let player = self.player
        queue.async { player.audio?.resume() }
    }

    private static func now() -> Double { CACurrentMediaTime() }
}
