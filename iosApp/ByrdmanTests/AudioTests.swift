import XCTest
import AVFoundation
import UIKit
import ByrdmanEngine
@testable import Byrdman

/// Sound and haptics on iOS (#36): the converted files (scripts/convert-audio.sh) against the shared
/// SoundMap and against their Ogg sources, the music's loop point and crossfade, effects, and buzzes.
/// Sound is rendered offline (the engine's manual rendering), so no audio device is needed.
final class AudioTests: XCTestCase {
    private let sounds = IosSounds.shared
    /// The Ogg sources, carried by the test bundle (the app carries only the converted files).
    private var testBundle: Bundle { Bundle(for: AudioTests.self) }

    private func converted(_ dir: String, _ name: String) -> URL? {
        Bundle.main.url(forResource: name, withExtension: sounds.EXTENSION, subdirectory: dir)
    }

    private func ogg(_ dir: String, _ name: String) throws -> URL {
        try XCTUnwrap(testBundle.url(forResource: name, withExtension: "ogg", subdirectory: dir), "no \(dir)/\(name).ogg in the test bundle")
    }

    /// How many samples (per channel) an Ogg Vorbis file holds: its last page's granule position.
    private func oggFrames(_ url: URL) throws -> Int64 {
        let data = try Data(contentsOf: url)
        let magic = Data("OggS".utf8)
        let last = try XCTUnwrap(data.range(of: magic, options: .backwards), "no Ogg page in \(url.lastPathComponent)")
        let at = last.lowerBound + 6
        var granule: Int64 = 0
        for k in 0..<8 { granule |= Int64(data[at + k]) << (8 * Int64(k)) }
        return granule
    }

    private func offlineEngine(channels: AVAudioChannelCount = 2) throws -> AVAudioEngine {
        let e = AVAudioEngine()
        let format = try XCTUnwrap(AVAudioFormat(standardFormatWithSampleRate: 44_100, channels: channels))
        try e.enableManualRenderingMode(.offline, format: format, maximumFrameCount: 4096)
        return e
    }

    /// [frames] frames rendered by [e], channel by channel.
    private func render(_ e: AVAudioEngine, frames: Int, keep: Bool = true) throws -> [[Float]] {
        let buf = try XCTUnwrap(AVAudioPCMBuffer(pcmFormat: e.manualRenderingFormat, frameCapacity: e.manualRenderingMaximumFrameCount))
        let channels = Int(e.manualRenderingFormat.channelCount)
        var out = [[Float]](repeating: [], count: channels)
        var left = frames
        while left > 0 {
            let n = AVAudioFrameCount(min(left, Int(buf.frameCapacity)))
            let status = try e.renderOffline(n, to: buf)
            XCTAssertEqual(status, .success, "offline render")
            if status != .success { break }
            if keep, let data = buf.floatChannelData {
                for c in 0..<channels { out[c].append(contentsOf: UnsafeBufferPointer(start: data[c], count: Int(buf.frameLength))) }
            }
            left -= Int(buf.frameLength)
        }
        return out
    }

    private func read(_ file: AVAudioFile, from start: AVAudioFramePosition, frames: Int) throws -> AVAudioPCMBuffer {
        let b = try XCTUnwrap(AVAudioPCMBuffer(pcmFormat: file.processingFormat, frameCapacity: AVAudioFrameCount(frames)))
        file.framePosition = start
        try file.read(into: b, frameCount: AVAudioFrameCount(frames))
        XCTAssertEqual(Int(b.frameLength), frames)
        return b
    }

    // MARK: - The converted files

    func testEverySoundInSoundMapIsInTheConvertedBundle() {
        XCTAssertFalse(sounds.effects.isEmpty)
        XCTAssertFalse(sounds.tracks.isEmpty)
        var missing: [String] = []
        for id in sounds.effects where converted(sounds.EFFECTS_DIR, id) == nil { missing.append("\(sounds.EFFECTS_DIR)/\(id).caf") }
        for name in sounds.tracks where converted(sounds.MUSIC_DIR, name) == nil { missing.append("\(sounds.MUSIC_DIR)/\(name).caf") }
        XCTAssertEqual(missing, [], "sounds SoundMap plays that the app bundle doesn't carry")
        // The Ogg files are dropped from the app: iOS can't play them.
        let resources = Bundle.main.resourceURL!
        let oggs = FileManager.default.enumerator(at: resources, includingPropertiesForKeys: nil)?
            .compactMap { $0 as? URL }
            .filter { $0.pathExtension == "ogg" && !$0.path.contains(".xctest/") }.map(\.lastPathComponent) ?? []
        XCTAssertEqual(oggs, [], "Ogg files left in the app bundle")
    }

    func testEachConvertedFileHoldsExactlyItsOggsSamples() throws {
        // Lossless and unpadded: the same length as the Ogg to the sample, so the loop point is where Android's is.
        for (dir, names, channels, lossless) in [(sounds.MUSIC_DIR, sounds.tracks, 2, kAudioFormatAppleLossless),
                                                (sounds.EFFECTS_DIR, sounds.effects, 1, kAudioFormatLinearPCM)] {
            for name in names {
                let url = try XCTUnwrap(converted(dir, name), "\(dir)/\(name)")
                let f = try AVAudioFile(forReading: url)
                let asbd = f.fileFormat.streamDescription.pointee
                XCTAssertEqual(asbd.mFormatID, lossless, "\(name): \(asbd.mFormatID)")
                XCTAssertEqual(f.fileFormat.sampleRate, 44_100, name)
                XCTAssertEqual(Int(f.fileFormat.channelCount), channels, name)
                XCTAssertEqual(f.length, try oggFrames(try ogg(dir, name)), "\(name): samples")
            }
        }
    }

    // MARK: - Music

    /// Plays [track] offline and checks the samples across its first loop point are its last ones, then its
    /// first ones, with nothing in between.
    private func checkLoopIsGapless(_ track: String) throws {
        let engine = try offlineEngine()
        let audio = GameAudio(engine: engine, live: false)
        // A second's step: the fade in is over, the track is at full volume.
        audio.update(dt: 1, track: track, musicVolume: 1, sfxVolume: 0)
        XCTAssertEqual(audio.level(track), 1)
        let file = try AVAudioFile(forReading: try XCTUnwrap(audio.url(track: track)))
        let total = Int(file.length)
        let half = 2048
        let ref = (try read(file, from: file.length - AVAudioFramePosition(half), frames: half),
                   try read(file, from: 0, frames: half))
        var loudest: Float = 0
        for c in 0..<2 {
            for i in 0..<half { loudest = max(loudest, abs(ref.0.floatChannelData![c][i]), abs(ref.1.floatChannelData![c][i])) }
        }
        XCTAssertGreaterThan(loudest, 0.01, "\(track): the loop point is heard")
        // Up to 8192 frames before the end, then 16384 frames round the loop point.
        _ = try render(engine, frames: total - 8192, keep: false)
        let got = try render(engine, frames: 16384)
        // The player may start a few frames into the render: find where the loop point landed.
        var best = Float.infinity
        var at = -1
        for k in 0..<4096 {
            var worst: Float = 0
            for c in 0..<2 {
                let g = got[c]
                for i in 0..<(2 * half) {
                    let want = i < half ? ref.0.floatChannelData![c][i] : ref.1.floatChannelData![c][i - half]
                    worst = max(worst, abs(g[8192 - half + k + i] - want))
                    if worst > best { break }
                }
                if worst > best { break }
            }
            if worst < best { best = worst; at = k }
        }
        XCTAssertLessThan(best, 1e-3, "\(track): no stretch of the render matches the end then the start (best \(best) at \(at))")
        XCTAssertEqual(audio.player(track)?.queued, 2, "two passes stay queued until the main queue runs")
    }

    func testTwoMusicTracksLoopWithNoGap() throws {
        try checkLoopIsGapless("title")
        try checkLoopIsGapless("moon")
    }

    func testCrossfadeTakesAndroidsTimeAndATrackFadingOutCanComeBack() {
        var f = Crossfade()
        XCTAssertTrue(f.want("meadow"))
        let none = f.step(0.3)
        XCTAssertEqual(none, [])
        XCTAssertEqual(f.level("meadow"), 0.5, accuracy: 1e-5)
        _ = f.step(0.3)
        XCTAssertEqual(f.level("meadow"), 1, accuracy: 1e-5)
        // A new track: the old fades out as it fades in, over the same 0.6 s.
        XCTAssertTrue(f.want("forest"))
        XCTAssertFalse(f.want("forest"), "asking again changes nothing")
        _ = f.step(0.3)
        XCTAssertEqual(f.level("meadow"), 0.5, accuracy: 1e-5)
        XCTAssertEqual(f.level("forest"), 0.5, accuracy: 1e-5)
        // Back to the first before it is gone: it fades back in, no new voice; the other one goes.
        XCTAssertFalse(f.want("meadow"))
        XCTAssertEqual(f.current, "meadow")
        let gone = f.step(0.6)
        XCTAssertEqual(gone, ["forest"])
        XCTAssertEqual(f.voices.map(\.track), ["meadow"])
        XCTAssertEqual(f.level("meadow"), 1, accuracy: 1e-5)
        // Silence: nothing is wanted; with the music unheard the fading voice is let go at once.
        XCTAssertFalse(f.want(nil))
        XCTAssertNil(f.current)
        let dropped = f.dropFading()
        XCTAssertEqual(dropped, ["meadow"])
        XCTAssertTrue(f.voices.isEmpty)
    }

    func testTheMusicSwitchesTracksWithACrossfadeAndStopsAtVolumeZero() throws {
        let engine = try offlineEngine()
        let audio = GameAudio(engine: engine, live: false)
        audio.update(dt: 1, track: "title", musicVolume: 1, sfxVolume: 0)
        audio.update(dt: 0.3, track: "meadow", musicVolume: 1, sfxVolume: 0)
        XCTAssertEqual(audio.currentTrack, "meadow")
        XCTAssertEqual(audio.level("title"), 0.5, accuracy: 1e-5)
        XCTAssertEqual(audio.level("meadow"), 0.5, accuracy: 1e-5)
        XCTAssertNotNil(audio.player("title"))
        audio.update(dt: 0.3, track: "meadow", musicVolume: 1, sfxVolume: 0)
        XCTAssertNil(audio.player("title"), "a track faded out is let go")
        XCTAssertEqual(audio.player("meadow")?.node.volume ?? -1, 1, accuracy: 1e-5)
        // Music off: paused, and the volume setting comes back as it was.
        audio.update(dt: 0.1, track: "meadow", musicVolume: 0, sfxVolume: 0)
        XCTAssertEqual(audio.player("meadow")?.node.isPlaying, false)
        audio.update(dt: 0.1, track: "meadow", musicVolume: 0.4, sfxVolume: 0)
        XCTAssertEqual(audio.player("meadow")?.node.isPlaying, true)
        XCTAssertEqual(audio.player("meadow")?.node.volume ?? -1, 0.4, accuracy: 1e-5)
        // The app in the background: silent, kept.
        audio.suspend()
        audio.update(dt: 0.1, track: "meadow", musicVolume: 0.4, sfxVolume: 1)
        XCTAssertEqual(audio.player("meadow")?.node.isPlaying, false)
        audio.play("jump")
        XCTAssertEqual(audio.effectsPlayed, 0, "no effect in the background")
    }

    // MARK: - Effects

    func testEveryEffectLoadsAndPlaysOnlyWhenItCanBeHeard() throws {
        let engine = try offlineEngine()
        let audio = GameAudio(engine: engine, live: false)
        XCTAssertEqual(audio.effectsLoaded, sounds.effects.count, "every effect preloaded")
        audio.update(dt: 0, track: nil, musicVolume: 0, sfxVolume: 0)
        audio.play("jump")
        XCTAssertEqual(audio.effectsPlayed, 0, "effects off: silent")
        audio.update(dt: 0, track: nil, musicVolume: 0, sfxVolume: 1)
        audio.play("jump")
        audio.play("no_such_effect")
        XCTAssertEqual(audio.effectsPlayed, 1)
        let got = try render(engine, frames: 8192)
        XCTAssertGreaterThan(got[0].map { abs($0) }.max() ?? 0, 0.01, "the jump is heard")
        // More at once than there are players: each takes the next, none fails.
        for id in sounds.effects { audio.play(id) }
        XCTAssertEqual(audio.effectsPlayed, 1 + sounds.effects.count)
    }

    // MARK: - Haptics

    func testBuzzesAreImpactsOfTheirStrength() {
        XCTAssertNil(GameHaptics.style(for: 0))
        XCTAssertEqual(GameHaptics.style(for: 1), .light)
        XCTAssertEqual(GameHaptics.style(for: 2), .medium)
        XCTAssertEqual(GameHaptics.style(for: 3), .heavy)
        XCTAssertNil(GameHaptics.style(for: 4))
        let h = GameHaptics(view: UIView())
        h.prepare()
        h.play(0)
        XCTAssertEqual(h.played, 0, "no buzz")
        h.play(3)
        XCTAssertEqual(h.played, 1, "a buzz plays, haptic engine or not (simulators and some iPads have none)")
    }
}
