import AVFoundation
import ByrdmanEngine

/// The music's crossfade (#36), as Android's AudioPlayer fades: each track playing is a voice whose level
/// (0...1) moves toward its target, linearly, by `seconds` for the whole way. A new track fades in while the
/// old one fades out; going back to a track still fading out fades that one back in; a voice faded right
/// out is let go. Pure, so the tests check it without sound.
struct Crossfade {
    /// Android's FADE_MS.
    static let seconds: Double = 0.6

    struct Voice: Equatable {
        var track: String
        var level: Float
        var target: Float
    }

    private(set) var voices: [Voice] = []

    /// The track wanted now (nil: none).
    var current: String? { voices.last(where: { $0.target > 0 })?.track }

    /// [track] is wanted now (nil: silence). True when it needs a new voice (the caller opens its file).
    mutating func want(_ track: String?) -> Bool {
        if current == track { return false }
        for i in voices.indices where voices[i].target > 0 { voices[i].target = 0 }
        guard let track else { return false }
        if let i = voices.lastIndex(where: { $0.track == track }) {
            var v = voices.remove(at: i)
            v.target = 1
            voices.append(v)
            return false
        }
        voices.append(Voice(track: track, level: 0, target: 1))
        return true
    }

    /// The levels [dt] seconds on. Returns the tracks that faded right out (the caller lets them go).
    mutating func step(_ dt: Double) -> [String] {
        let move = Float(max(0, dt) / Crossfade.seconds)
        var gone: [String] = []
        for i in voices.indices {
            let v = voices[i]
            voices[i].level = v.level < v.target ? min(v.target, v.level + move) : max(v.target, v.level - move)
        }
        voices.removeAll { v in
            if v.target == 0 && v.level == 0 { gone.append(v.track); return true }
            return false
        }
        return gone
    }

    /// Nothing can be heard: the voices fading out are let go at once (Android drops them too). Returns them.
    mutating func dropFading() -> [String] {
        let gone = voices.filter { $0.target == 0 }.map(\.track)
        voices.removeAll { $0.target == 0 }
        return gone
    }

    /// [track]'s file couldn't be opened: forget it.
    mutating func remove(_ track: String) {
        voices.removeAll { $0.track == track }
    }

    func level(_ track: String) -> Float { voices.first(where: { $0.track == track })?.level ?? 0 }
}

/// How much of a music track's queue its player node has played (#36), from three witnesses, the furthest
/// one counting: the node's buffers' callbacks (a whole chunk at a time, and late: they come on the engine's
/// own thread), the node's clock (frames since `play()`), and the time the game's frames say went by (their
/// total since the count began). Never more than was scheduled. Each witness is a running total compared as
/// it stands, never summed step by step: the clock moves in render quanta (about 1024 frames) while a frame
/// is about 735, so adding the larger of two steps every reading would count ahead of the music for good and
/// grow the queue without end. A witness that lags (callbacks held up, a clock reading missing or set back)
/// can't hold the count back while another keeps up, so the queue doesn't run dry waiting for it.
///
/// The clock and the frames' time both run on through a starved queue (a main thread stalled past
/// [GameAudio.aheadFrames]): what either runs past what was scheduled is its silence, taken off it from
/// then on, so one stall costs one top-up, not a queue grown by the stall's length. Pure, so the tests
/// check it without sound.
struct PlayCount {
    private(set) var played: Int64 = 0
    /// The frames' time since the count began.
    private var elapsedTotal: Int64 = 0
    /// Frames each of the clock and the frames' time ran past what was scheduled (the queue starved).
    private var clockSilence: Int64 = 0
    private var elapsedSilence: Int64 = 0

    /// A reading: the callbacks' total [consumed], the node's [clock] (frames since `play()`; nil: none to be
    /// had), the frames [elapsed] in the game's time since the last reading, and the frames [scheduled] so far.
    mutating func update(consumed: Int64, clock: Int64?, elapsed: Int64 = 0, scheduled: Int64) {
        elapsedTotal += max(0, elapsed)
        let byTime = PlayCount.heard(elapsedTotal, elapsedSilence, scheduled)
        elapsedSilence = byTime.silence
        var est = max(played, consumed, byTime.frames)
        if let clock {
            let byClock = PlayCount.heard(max(0, clock), clockSilence, scheduled)
            clockSilence = byClock.silence
            est = max(est, byClock.frames)
        }
        played = min(scheduled, est)
    }

    /// What a witness at [total] says was played, its [silence] so far off, and its silence now: what it ran
    /// past [scheduled] is silence too.
    private static func heard(_ total: Int64, _ silence: Int64, _ scheduled: Int64) -> (frames: Int64, silence: Int64) {
        let s = total - silence > scheduled ? total - scheduled : silence
        return (total - s, s)
    }
}

/// The game's sound on iOS (#36), playing what the shared engine chose ([IosGame]'s cues and music): effects
/// preloaded into memory and played on a small pool of player nodes (low latency), and music streamed from
/// its file, each track looping with no gap and crossfading as on Android.
///
/// Gapless: a track is read from its file in chunks, each scheduled as a buffer behind the last on the track's
/// player node, about two seconds ahead of what has been played (topped up every frame, [fill]). At the end of
/// the file the next chunk starts again at its first frame, so the node goes from the last sample to the first
/// with nothing in between: buffers scheduled back to back play back to back, to the sample. The music files
/// are AAC in CAF (scripts/convert-audio.sh). AAC's encoder priming (silence before the first sample) and
/// padding (after the last) are listed in the file's packet table, and `AVAudioFile` leaves both out when it
/// decodes: its `length` is the Ogg's, its first frame is the Ogg's first, and going back to frame 0 at the
/// loop point decodes the start again from the top. So the reading wraps from the last real sample to the
/// first, with no priming or padding between them (#158).
///
/// The audio session is `.ambient`: the silent switch mutes the game, and other apps' audio keeps playing.
/// An interruption (a call, an alarm) pauses the game and the sound; the sound comes back after it. Called
/// from one queue only, [home]: the app's is [SoundQueue]'s, off the main thread (#128); the tests' is the main one.
final class GameAudio {
    /// Replaced by [rebuild] after the media services reset (the old one is dead).
    private(set) var engine: AVAudioEngine
    private let bundle: Bundle
    /// The app: the shared audio session, its notifications, and the engine started on demand. Tests render
    /// offline instead (manual rendering), with no session.
    private let live: Bool
    /// The queue this is used from: what the system reports comes back to it.
    private let home: DispatchQueue
    /// Activates the audio session, then calls back on [home] ([activateSession]). Nil: no session.
    private let activate: ((@escaping () -> Void) -> Void)?

    private var effects: [String: AVAudioPCMBuffer] = [:]
    private var effectNodes: [AVAudioPlayerNode] = []
    private var nextEffect = 0
    private let effectFormat: AVAudioFormat

    private var fade = Crossfade()
    private var music: [String: MusicPlayer] = [:]
    private var musicVolume: Float = 0
    private var sfxVolume: Float = 0

    private var suspended = false
    /// An interruption (a call) began and hasn't ended, or the app hasn't come back to the front since.
    private(set) var interrupted = false
    private var lastStartTry: CFTimeInterval = -10
    /// Seconds before a failed start is tried again: doubled after each failure, up to [maxStartWait].
    private var startWait: CFTimeInterval = 1
    static let maxStartWait: CFTimeInterval = 30
    private var observers: [NSObjectProtocol] = []
    private var engineObserver: NSObjectProtocol?

    /// The track asked for last, and one of them whose file couldn't be opened: not tried again every
    /// frame, only once the track wanted changes and comes back.
    private var wantedTrack: String?
    private var failedTrack: String?
    /// Track files opened or tried (tests).
    private(set) var openAttempts = 0

    /// Effects started (tests).
    private(set) var effectsPlayed = 0

    /// One track's player: its file, read chunk after chunk onto its node, round and round.
    final class MusicPlayer {
        let node = AVAudioPlayerNode()
        let track: String
        let file: AVAudioFile
        /// The file's next frame to read (back to 0 at its end).
        var nextFrame: AVAudioFramePosition = 0
        /// Frames scheduled on the node since it was last stopped.
        var scheduled: Int64 = 0
        /// Times the reading went round to the file's start (loop points scheduled).
        var passes = 0
        /// Bumped when the node's queue is thrown away, so callbacks from before are ignored. Written on
        /// [GameAudio.home] only (under [lock], which the callbacks read it under).
        private(set) var generation = 0
        /// Frames the node has used up since it was last stopped, as its callbacks report them (they come on
        /// the audio engine's own thread, so only this and [generation] are shared, under [lock]).
        private let lock = NSLock()
        private var consumedFrames: Int64 = 0
        /// What the node has played, as its callbacks, its clock and the frames' time tell it.
        private var count = PlayCount()
        /// The most the node has been seen to play.
        var played: Int64 { count.played }
        /// Each top-up's reading and anything odd in the reading of the file, when kept (tests: [GameAudio.keepMusicLogs]).
        var log: [String]?
        init(track: String, file: AVAudioFile) {
            self.track = track
            self.file = file
        }

        func consumed(_ n: Int64, generation g: Int) {
            lock.lock()
            if g == generation { consumedFrames += n }
            lock.unlock()
        }

        /// The queue was thrown away (the node stopped): count from nothing again.
        func reset() {
            lock.lock()
            generation += 1
            consumedFrames = 0
            lock.unlock()
            nextFrame = 0
            scheduled = 0
            count = PlayCount()
        }

        /// Frames the node has played so far ([PlayCount]), [elapsed] frames of the game's time since the last top-up.
        func updatePlayed(elapsed: Int64 = 0) {
            lock.lock()
            let c = consumedFrames
            lock.unlock()
            var clock: Int64?
            // `playerTime(forNodeTime:)` raises (an Objective-C exception, not a Swift error) on a time with neither
            // a sample nor a host time, which `lastRenderTime` gives before the engine has rendered anything (an
            // offline engine not yet pulled, a node just attached): only a valid time is asked about.
            if let nodeTime = node.lastRenderTime, nodeTime.isSampleTimeValid || nodeTime.isHostTimeValid,
               let pt = node.playerTime(forNodeTime: nodeTime), pt.isSampleTimeValid {
                clock = pt.sampleTime
            }
            count.update(consumed: c, clock: clock, elapsed: elapsed, scheduled: scheduled)
            log?.append("scheduled=\(scheduled) played=\(played) consumed=\(c) clock=\(clock.map { String($0) } ?? "-") elapsed=\(elapsed)")
        }

        /// Frames scheduled and not played yet.
        var ahead: Int64 { scheduled - played }
    }

    /// How far ahead of what has been played a track is kept scheduled, and its chunks' size (frames).
    static let aheadFrames: Int64 = 88_200
    static let chunkFrames: AVAudioFrameCount = 16_384

    static let maxEffects = 8

    /// A read of the file at [nextFrame] (of [length]) got nothing: whether that is its end, so the reading
    /// wraps to frame 0. The decoder may run out a packet or two before the length the file gives (a packet
    /// table that overstates it); nothing read further from the end is no end, but a read to try again next
    /// frame from the same place (wrapping would skip the rest of the track). At frame 0 there is nothing to
    /// wrap to.
    static func emptyReadIsTheEnd(at nextFrame: Int64, length: Int64) -> Bool {
        nextFrame > 0 && length - nextFrame <= Int64(chunkFrames)
    }

    /// The wait before the engine is tried again, after a start that [started] or failed with [wait] before
    /// it: back to a second on success; doubled on failure, up to [maxStartWait] (a start can block for
    /// seconds, so a device with no audio route isn't asked every second for good).
    static func nextStartWait(after wait: CFTimeInterval, started: Bool) -> CFTimeInterval {
        started ? 1 : min(maxStartWait, wait * 2)
    }

    /// Each music player keeps its [MusicPlayer.log] (tests).
    var keepMusicLogs = false

    /// Called with each music buffer as it is scheduled and the file frame it was read from (tests).
    var onScheduled: ((AVAudioPCMBuffer, AVAudioFramePosition) -> Void)?

    /// [activate] is the tests' way to say when an activation finishes; the app's is the real one.
    init(bundle: Bundle = .main, engine: AVAudioEngine = AVAudioEngine(), live: Bool = true, home: DispatchQueue = .main,
         activate: ((@escaping () -> Void) -> Void)? = nil) {
        self.bundle = bundle
        self.engine = engine
        self.live = live
        self.home = home
        if activate == nil && live {
            self.activate = { done in GameAudio.activateOnSessionQueue(home, done) }
        } else {
            self.activate = activate
        }
        effectFormat = AVAudioFormat(standardFormatWithSampleRate: 44_100, channels: 1)!
        if live { setUpSession() }
        loadEffects()
        attachEffectNodes()
        engine.prepare()
        if live { observeEngine() }
    }

    deinit {
        for o in observers { NotificationCenter.default.removeObserver(o) }
        if let o = engineObserver { NotificationCenter.default.removeObserver(o) }
    }

    /// A fresh pool of effect players on [engine].
    private func attachEffectNodes() {
        effectNodes = []
        nextEffect = 0
        for _ in 0..<GameAudio.maxEffects {
            let n = AVAudioPlayerNode()
            engine.attach(n)
            engine.connect(n, to: engine.mainMixerNode, format: effectFormat)
            effectNodes.append(n)
        }
    }

    /// Every effect player is on the engine in use (tests).
    var effectsOnEngine: Bool { !effectNodes.isEmpty && effectNodes.allSatisfy { $0.engine === engine } }

    // MARK: - Files

    func url(effect id: String) -> URL? {
        bundle.url(forResource: id, withExtension: IosSounds.shared.EXTENSION, subdirectory: IosSounds.shared.EFFECTS_DIR)
    }

    func url(track name: String) -> URL? {
        bundle.url(forResource: name, withExtension: IosSounds.shared.EXTENSION, subdirectory: IosSounds.shared.MUSIC_DIR)
    }

    private func loadEffects() {
        for id in IosSounds.shared.effects {
            guard let url = url(effect: id) else { continue }
            do {
                let f = try AVAudioFile(forReading: url)
                guard let raw = AVAudioPCMBuffer(pcmFormat: f.processingFormat, frameCapacity: AVAudioFrameCount(f.length)) else { continue }
                try f.read(into: raw)
                if let b = conformed(raw) { effects[id] = b }
            } catch {
                // Left out: that effect is silent (the shipped app logs nothing, IosNoNetworkTest).
            }
        }
    }

    /// [b] in the effect nodes' format (mono, 44.1 kHz): as it is when it already is, else converted.
    private func conformed(_ b: AVAudioPCMBuffer) -> AVAudioPCMBuffer? {
        if b.format == effectFormat { return b }
        guard let conv = AVAudioConverter(from: b.format, to: effectFormat) else { return nil }
        let ratio = effectFormat.sampleRate / b.format.sampleRate
        guard let out = AVAudioPCMBuffer(pcmFormat: effectFormat, frameCapacity: AVAudioFrameCount(Double(b.frameLength) * ratio) + 64) else { return nil }
        var given = false
        var err: NSError?
        conv.convert(to: out, error: &err) { _, status in
            if given { status.pointee = .endOfStream; return nil }
            given = true
            status.pointee = .haveData
            return b
        }
        return err == nil ? out : nil
    }

    /// How many effects are loaded and ready (tests).
    var effectsLoaded: Int { effects.count }

    // MARK: - Each frame

    /// Plays effect [id] once, at the effects volume (nothing while silent, suspended or interrupted).
    func play(_ id: String) {
        guard sfxVolume > 0, !suspended, !interrupted, let buffer = effects[id], ensureRunning() else { return }
        let node = effectNodes[nextEffect]
        nextEffect = (nextEffect + 1) % effectNodes.count
        node.stop()
        node.volume = sfxVolume
        node.scheduleBuffer(buffer, at: nil, options: [], completionHandler: nil)
        node.play()
        effectsPlayed += 1
    }

    /// The frame's state, [dt] seconds after the last: the track wanted (nil: none) and the volumes (0...1).
    /// Set the effects volume before playing the frame's effects.
    func update(dt: Double, track: String?, musicVolume mv: Float, sfxVolume sv: Float) {
        sfxVolume = sv
        if track != wantedTrack {
            wantedTrack = track
            failedTrack = nil
        }
        // A track that couldn't be opened isn't tried again each frame (nor logged): only when it is asked for anew.
        if track == nil || track != failedTrack, fade.want(track), let track {
            if let p = open(track) {
                music[track] = p
            } else {
                fade.remove(track)
                failedTrack = track
            }
        }
        musicVolume = (suspended || interrupted) ? 0 : mv
        if musicVolume > 0 {
            for t in fade.step(dt) { close(t) }
            guard ensureRunning() else { return }
            for v in fade.voices {
                guard let p = music[v.track] else { continue }
                p.node.volume = v.level * musicVolume
                fill(p, dt: dt)
                if !p.node.isPlaying { p.node.play() }
            }
        } else {
            // Silent music costs nothing: paused, and what was fading out let go.
            for t in fade.dropFading() { close(t) }
            for p in music.values where p.node.isPlaying { p.node.pause() }
        }
    }

    /// The track playing now and its level (tests).
    var currentTrack: String? { fade.current }
    func level(_ track: String) -> Float { fade.level(track) }
    func player(_ track: String) -> MusicPlayer? { music[track] }

    // MARK: - Music players

    private func open(_ track: String) -> MusicPlayer? {
        openAttempts += 1
        guard let url = url(track: track) else { return nil }
        do {
            let p = MusicPlayer(track: track, file: try AVAudioFile(forReading: url))
            if keepMusicLogs { p.log = [] }
            engine.attach(p.node)
            engine.connect(p.node, to: engine.mainMixerNode, format: p.file.processingFormat)
            p.node.volume = 0
            fill(p)
            return p
        } catch {
            return nil
        }
    }

    /// Tops [p]'s node up to [aheadFrames] past what it has played, [dt] seconds of the game's time after the
    /// last top-up, a chunk at a time, wrapping round to the file's start at its end. A chunk never spans the
    /// end, so the loop point lands between two buffers.
    func fill(_ p: MusicPlayer, dt: Double = 0) {
        let length = p.file.length
        guard length > 0 else { return }
        p.updatePlayed(elapsed: Int64((max(0, dt) * p.file.processingFormat.sampleRate).rounded()))
        while p.ahead < GameAudio.aheadFrames {
            let n = AVAudioFrameCount(min(Int64(GameAudio.chunkFrames), length - p.nextFrame))
            guard let buf = AVAudioPCMBuffer(pcmFormat: p.file.processingFormat, frameCapacity: n) else { return }
            do {
                // Reads follow on from each other: the file is only moved at the loop point (or when reopened).
                if p.file.framePosition != p.nextFrame { p.file.framePosition = p.nextFrame }
                try p.file.read(into: buf, frameCount: n)
            } catch {
                // Tried again next frame, from the same place.
                p.log?.append("read failed at \(p.nextFrame): \(error)")
                return
            }
            let got = Int64(buf.frameLength)
            guard got > 0 else {
                p.log?.append("nothing read at \(p.nextFrame) of \(length)")
                guard GameAudio.emptyReadIsTheEnd(at: p.nextFrame, length: length) else { return }
                p.nextFrame = 0
                p.passes += 1
                continue
            }
            let g = p.generation
            p.node.scheduleBuffer(buf, at: nil, options: [], completionCallbackType: .dataConsumed) { [weak p] _ in
                p?.consumed(got, generation: g)
            }
            onScheduled?(buf, p.nextFrame)
            p.scheduled += got
            p.nextFrame += got
            if p.nextFrame >= length {
                p.nextFrame = 0
                p.passes += 1
            }
        }
    }

    /// Throws [p]'s queue away and starts it again from the top (after the engine was stopped under it).
    private func requeue(_ p: MusicPlayer) {
        p.node.stop()
        p.reset()
        fill(p)
    }

    private func close(_ track: String) {
        guard let p = music.removeValue(forKey: track) else { return }
        p.node.stop()
        p.reset()
        engine.detach(p.node)
    }

    /// Activation of the audio session, on a queue of its own: it is synchronous and can take seconds (coming
    /// back from the background, on a busy simulator). In order. The category is set when this is made, before
    /// the engine first starts. While an activation is pending the engine isn't started (that would wait on the
    /// session); the last one to finish starts it, on [home], the session up.
    private static let sessionQueue = DispatchQueue(label: "byrdman.audio-session", qos: .userInitiated)

    /// Activations queued and not finished ([home] only).
    private var activationsPending = 0

    private static func activateOnSessionQueue(_ home: DispatchQueue, _ done: @escaping () -> Void) {
        sessionQueue.async {
            try? AVAudioSession.sharedInstance().setActive(true)
            home.async(execute: done)
        }
    }

    private func activateSession() {
        guard let activate else { return }
        activationsPending += 1
        activate { [weak self] in
            guard let self else { return }
            self.activationsPending -= 1
            guard self.activationsPending == 0 else { return }
            self.lastStartTry = -10
            // Started now if the frames want sound (they play the nodes); else the next frame that does.
            if self.musicVolume > 0 || self.sfxVolume > 0, !self.suspended, !self.interrupted { self.ensureRunning() }
        }
    }

    /// Starts the engine if it isn't running. A failure (no audio route) is tried again after a wait that
    /// doubles each time, from a second up to [maxStartWait].
    @discardableResult
    private func ensureRunning() -> Bool {
        if engine.isRunning { return true }
        if activationsPending > 0 { return false }
        if live {
            let now = CACurrentMediaTime()
            if now - lastStartTry < startWait { return false }
            lastStartTry = now
        }
        do {
            try engine.start()
            startWait = GameAudio.nextStartWait(after: startWait, started: true)
            return true
        } catch {
            startWait = GameAudio.nextStartWait(after: startWait, started: false)
            return false
        }
    }

    // MARK: - The app's life

    /// The app went to the background: the engine pauses (its queues are kept).
    func suspend() {
        suspended = true
        for p in music.values where p.node.isPlaying { p.node.pause() }
        if engine.isRunning { engine.pause() }
    }

    /// The app is back in front: the next frame starts the sound again. An interruption still marked as on
    /// is over now: iOS doesn't promise its end (an alarm, Siri, or an app suspended mid-interruption may
    /// never send one), and the engine it stopped starts again from the top of the track.
    func resume() {
        suspended = false
        // Live, the activation's end starts the engine; offline (tests) nothing throttles a start.
        activateSession()
        if interrupted {
            interrupted = false
            restartAfterStop()
        }
    }

    private func setUpSession() {
        let session = AVAudioSession.sharedInstance()
        do {
            // Ambient: muted by the silent switch, mixed with other apps' audio, never taking it over.
            try session.setCategory(.ambient, mode: .default, options: [])
            try session.setActive(true)
        } catch {
            // The default session then: the game still plays, it just isn't ambient.
        }
        // Each is handed to [home] and not waited for: whoever posts one may hold what [home] is waiting on.
        let nc = NotificationCenter.default
        let home = self.home
        observers.append(nc.addObserver(forName: AVAudioSession.interruptionNotification, object: session, queue: nil) { [weak self] n in
            let info = n.userInfo ?? [:]
            home.async { self?.interruption(info) }
        })
        // The media services restarted: every audio object from before is dead. A new engine, new players.
        observers.append(nc.addObserver(forName: AVAudioSession.mediaServicesWereResetNotification, object: session, queue: nil) { [weak self] _ in
            home.async {
                guard let self else { return }
                let s = AVAudioSession.sharedInstance()
                try? s.setCategory(.ambient, mode: .default, options: [])
                try? s.setActive(true)
                self.rebuild()
            }
        })
    }

    /// The route or the hardware's format changed (headphones, a Bluetooth speaker): the engine stopped.
    private func observeEngine() {
        if let o = engineObserver { NotificationCenter.default.removeObserver(o) }
        let home = self.home
        engineObserver = NotificationCenter.default.addObserver(forName: .AVAudioEngineConfigurationChange, object: engine, queue: nil) { [weak self] _ in
            home.async { self?.restartAfterStop() }
        }
    }

    /// Whether an interruption notification's [info] says one began. A `.began` only because the app was suspended
    /// (iOS 14.5+) is no interruption of a playing game: it is ignored, and so never waits for an end that won't come.
    static func interruptionBegins(_ info: [AnyHashable: Any]) -> Bool {
        guard let raw = info[AVAudioSessionInterruptionTypeKey] as? UInt,
              AVAudioSession.InterruptionType(rawValue: raw) == .began else { return false }
        guard let r = info[AVAudioSessionInterruptionReasonKey] as? UInt else { return true }
        return AVAudioSession.InterruptionReason(rawValue: r) != .appWasSuspended
    }

    /// An interruption notification's [info], for the sound ([SoundQueue] tells the game).
    func interruption(_ info: [AnyHashable: Any]) {
        guard let raw = info[AVAudioSessionInterruptionTypeKey] as? UInt,
              let type = AVAudioSession.InterruptionType(rawValue: raw) else { return }
        switch type {
        case .began:
            if GameAudio.interruptionBegins(info) { interruptionBegan() }
        case .ended:
            interruptionEnded()
        @unknown default:
            break
        }
    }

    /// After the media services reset: everything is made again on [newEngine] (a fresh one; tests give an
    /// offline one): the effect players, and each track playing, from its top, at the level it had.
    func rebuild(with newEngine: AVAudioEngine = AVAudioEngine()) {
        for p in music.values { p.reset() }
        let old = music
        music = [:]
        if engine.isRunning { engine.stop() }
        engine = newEngine
        attachEffectNodes()
        for (track, p) in old {
            let fresh = MusicPlayer(track: track, file: (try? AVAudioFile(forReading: p.file.url)) ?? p.file)
            engine.attach(fresh.node)
            engine.connect(fresh.node, to: engine.mainMixerNode, format: fresh.file.processingFormat)
            fresh.node.volume = p.node.volume
            fill(fresh)
            music[track] = fresh
        }
        engine.prepare()
        if live { observeEngine() }
        lastStartTry = -10
    }

    func interruptionBegan() {
        interrupted = true
        for p in music.values where p.node.isPlaying { p.node.pause() }
    }

    func interruptionEnded() {
        interrupted = false
        activateSession()
        restartAfterStop()
    }

    /// The engine was stopped under us: every track starts its queue again, and the next frame plays on.
    private func restartAfterStop() {
        for p in music.values { requeue(p) }
        for n in effectNodes { n.stop() }
        lastStartTry = -10
    }
}
