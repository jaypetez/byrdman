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
        let start = Date()
        let sound = SoundQueue(queue: queue) { home in
            made.onMain = Thread.isMainThread
            _ = answer.wait(timeout: .now() + 60) // the server, not answering
            let a = GameAudio(engine: engine, live: false, home: home)
            made.audio = a
            return a
        }
        // Ten seconds of a game, the app away and back in the middle.
        for i in 0..<600 {
            if i == 300 { sound.suspend(); sound.resume() }
            frame(sound, i < 599 ? "title" : "map", effects: ["jump"])
        }
        XCTAssertLessThan(Date().timeIntervalSince(start), 20, "the main thread waited for the sound")
        answer.signal()
        queue.sync {
            XCTAssertEqual(made.onMain, false, "the sound is made off the main thread")
            XCTAssertEqual(made.audio?.currentTrack, "map", "the sound takes up what is wanted now")
            XCTAssertEqual(made.audio?.openAttempts, 1, "600 frames waited as one request")
        }
        // The app came back after them: the next frame plays.
        frame(sound, "map")
        queue.sync { XCTAssertEqual(made.audio?.player("map")?.node.isPlaying, true) }
    }

    func testAnInterruptionPausesTheGameOnTheMainThread() throws {
        let engine = try offlineEngine()
        let made = Made()
        let sound = SoundQueue(queue: queue) { home in
            let a = GameAudio(engine: engine, live: false, home: home)
            made.audio = a
            return a
        }
        let told = expectation(description: "the game is told")
        sound.onInterrupted = {
            XCTAssertTrue(Thread.isMainThread)
            told.fulfill()
        }
        queue.sync { made.audio?.interruptionBegan() }
        wait(for: [told], timeout: 30)
    }

    func testTheSoundStopsAndIsLetGoWithItsGame() throws {
        let engine = try offlineEngine()
        let made = Made()
        var sound: SoundQueue? = SoundQueue(queue: queue) { home in
            let a = GameAudio(engine: engine, live: false, home: home)
            made.audio = a
            return a
        }
        if let sound { frame(sound) }
        queue.sync {
            XCTAssertNotNil(made.audio)
            XCTAssertTrue(engine.isRunning)
        }
        sound?.suspend()
        queue.sync { XCTAssertFalse(engine.isRunning, "stopped") }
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
