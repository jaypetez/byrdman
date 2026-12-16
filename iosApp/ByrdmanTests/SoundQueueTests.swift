import XCTest
import AVFoundation
@testable import Byrdman

/// The game's sound has a queue of its own (#128): however long the audio server takes, the main thread waits
/// for nothing. The sound is rendered offline here, as in AudioTests.
final class SoundQueueTests: XCTestCase {
    private let queue = DispatchQueue(label: "byrdman.audio-test")

    private func offlineEngine() throws -> AVAudioEngine {
        let e = AVAudioEngine()
        let format = try XCTUnwrap(AVAudioFormat(standardFormatWithSampleRate: 44_100, channels: 2))
        try e.enableManualRenderingMode(.offline, format: format, maximumFrameCount: 4096)
        return e
    }

    /// What [SoundQueue] made: read on its queue.
    private final class Made {
        weak var audio: GameAudio?
        var onMain: Bool?
    }

    private func frame(_ s: SoundQueue, _ track: String? = "title", effects: [String] = []) {
        s.frame(dt: 1.0 / 60, track: track, musicVolume: 1, sfxVolume: 1, effects: effects)
    }

    func testAStuckAudioServerNeverHoldsTheGameUp() throws {
        let engine = try offlineEngine()
        let answer = DispatchSemaphore(value: 0)
        let made = Made()
        var now: Double = 100
        let start = Date()
        let sound = SoundQueue(queue: queue, clock: { now }, make: { home in
            made.onMain = Thread.isMainThread
            _ = answer.wait(timeout: .now() + 60) // the server, not answering
            let a = GameAudio(engine: engine, live: false, home: home)
            made.audio = a
            return a
        })
        // Ten seconds of a game, a jump in each second and one at the end. (No more is read of [now] until the
        // semaphore lets the sound go on.)
        for i in 0..<600 {
            now += 1.0 / 60
            frame(sound, i < 599 ? "title" : "meadow", effects: i % 60 == 0 || i == 599 ? ["jump"] : [])
        }
        XCTAssertLessThan(Date().timeIntervalSince(start), 20, "the main thread waited for the sound")
        answer.signal()
        queue.sync {
            XCTAssertEqual(made.onMain, false, "the sound is made off the main thread")
            XCTAssertEqual(made.audio?.currentTrack, "meadow", "the sound takes up what is wanted now")
            XCTAssertEqual(made.audio?.openAttempts, 1, "600 frames waited as one request")
            XCTAssertEqual(made.audio?.player("meadow")?.node.isPlaying, true)
            XCTAssertEqual(made.audio?.effectsPlayed, 1, "only the last jump isn't too late")
        }
    }

    func testAnEffectTooLateOnceTheSoundIsFreeIsDropped() throws {
        let engine = try offlineEngine()
        let answer = DispatchSemaphore(value: 0)
        let made = Made()
        var now: Double = 100
        let sound = SoundQueue(queue: queue, clock: { now }, make: { home in
            _ = answer.wait(timeout: .now() + 60)
            let a = GameAudio(engine: engine, live: false, home: home)
            made.audio = a
            return a
        })
        frame(sound, effects: ["jump"])
        now += 1 // no frame since
        answer.signal()
        queue.sync { XCTAssertEqual(made.audio?.effectsPlayed, 0) }
        frame(sound, effects: ["jump"])
        queue.sync { XCTAssertEqual(made.audio?.effectsPlayed, 1) }
    }

    func testACallPausesTheGameWithoutWaitingForTheSound() throws {
        let engine = try offlineEngine()
        let answer = DispatchSemaphore(value: 0)
        let center = NotificationCenter()
        let sound = SoundQueue(queue: queue, center: center, make: { home in
            _ = answer.wait(timeout: .now() + 120)
            return GameAudio(engine: engine, live: false, home: home)
        })
        let told = expectation(description: "the game is told, once")
        sound.onInterrupted = {
            XCTAssertTrue(Thread.isMainThread)
            told.fulfill()
        }
        func post(_ type: AVAudioSession.InterruptionType, _ reason: AVAudioSession.InterruptionReason? = nil) {
            var info: [AnyHashable: Any] = [AVAudioSessionInterruptionTypeKey: type.rawValue]
            if let reason { info[AVAudioSessionInterruptionReasonKey] = reason.rawValue }
            center.post(name: AVAudioSession.interruptionNotification, object: nil, userInfo: info)
        }
        // Neither of these is a call beginning; a second fulfill would fail the test.
        post(.began, .appWasSuspended)
        post(.ended)
        post(.began)
        wait(for: [told], timeout: 30) // the sound is still stuck
        answer.signal()
        queue.sync {}
    }

    func testTheSoundStopsAndIsLetGoWithItsGame() throws {
        let engine = try offlineEngine()
        let made = Made()
        var sound: SoundQueue? = SoundQueue(queue: queue, make: { home in
            let a = GameAudio(engine: engine, live: false, home: home)
            made.audio = a
            return a
        })
        if let sound { frame(sound) }
        queue.sync {
            XCTAssertNotNil(made.audio)
            XCTAssertTrue(engine.isRunning)
        }
        let stopped = expectation(description: "it says when the sound has stopped")
        sound?.suspend {
            XCTAssertFalse(engine.isRunning, "stopped")
            stopped.fulfill()
        }
        wait(for: [stopped], timeout: 30)
        sound = nil
        queue.sync { XCTAssertNil(made.audio, "let go") }
    }

    func testWaitingFramesAreOneRequestAndLateEffectsAreDropped() {
        var r = SoundRequest()
        r.add(dt: 0.5, track: "title", musicVolume: 1, sfxVolume: 1, effects: ["jump"], now: 10)
        r.add(dt: 0.25, track: "title", musicVolume: 1, sfxVolume: 1, effects: ["coin", "slide"], now: 10.125)
        XCTAssertEqual(r.fresh(10.125), ["jump", "coin", "slide"], "in order, none lost")
        XCTAssertEqual(r.fresh(10.3), ["coin", "slide"], "the first is too late")
        r.add(dt: 0.25, track: nil, musicVolume: 0.5, sfxVolume: 0, effects: [], now: 20)
        XCTAssertEqual(r, SoundRequest(dt: 1, track: nil, musicVolume: 0.5, sfxVolume: 0, effects: []),
                       "the latest wishes, all the frames' time, and nothing kept piling up")
    }
}
