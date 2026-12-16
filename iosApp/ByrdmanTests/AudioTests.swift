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
    /// The engine of the last track [checkLoopIsGapless] played, while something still holds it.
    private static weak var lastGaplessEngine: AVAudioEngine?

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
        // The same length as the Ogg to the sample, so the loop point is where Android's is. The music is AAC: its
        // encoder priming and padding must be left out by the decoder (the CAF's packet table), or the length is
        // off by a thousand frames or more and a pass ends in silence. The effects are PCM.
        for (dir, names, channels, format) in [(sounds.MUSIC_DIR, sounds.tracks, 2, kAudioFormatMPEG4AAC),
                                               (sounds.EFFECTS_DIR, sounds.effects, 1, kAudioFormatLinearPCM)] {
            for name in names {
                let url = try XCTUnwrap(converted(dir, name), "\(dir)/\(name)")
                let f = try AVAudioFile(forReading: url)
                let asbd = f.fileFormat.streamDescription.pointee
                XCTAssertEqual(asbd.mFormatID, format, "\(name): \(asbd.mFormatID)")
                XCTAssertEqual(f.fileFormat.sampleRate, 44_100, name)
                XCTAssertEqual(Int(f.fileFormat.channelCount), channels, name)
                XCTAssertEqual(f.length, try oggFrames(try ogg(dir, name)), "\(name): samples")
            }
        }
    }

    /// The longest run of frames in [s] (from [range]) where every channel is below [quiet].
    private func longestSilence(_ s: [[Float]], _ range: Range<Int>, quiet: Float = 1e-4) -> Int {
        var best = 0
        var run = 0
        for i in range {
            run = s.allSatisfy({ abs($0[i]) < quiet }) ? run + 1 : 0
            best = max(best, run)
        }
        return best
    }

    func testTheMusicHasNoEncoderSilenceAtItsLoopPointAndIsSmall() throws {
        // AAC's priming is 2112 frames of silence before the first sample, and its padding up to 1023 after the
        // last. Decoded as it should be, neither is there: no track's Ogg has a silent run longer than 148 frames
        // in its first or last 4096 (reef's opening), so a run of 1024 at either end is the encoder's, not the
        // music's, and would be heard as a gap at every loop point.
        let edge = 4096
        var bytes = 0
        for name in sounds.tracks {
            let url = try XCTUnwrap(converted(sounds.MUSIC_DIR, name), name)
            bytes += try XCTUnwrap(try url.resourceValues(forKeys: [.fileSizeKey]).fileSize)
            let f = try AVAudioFile(forReading: url)
            let total = Int(f.length)
            let b = try XCTUnwrap(AVAudioPCMBuffer(pcmFormat: f.processingFormat, frameCapacity: AVAudioFrameCount(total)))
            try f.read(into: b)
            XCTAssertEqual(Int(b.frameLength), total, "\(name): decodes to its length")
            let s = samples(b)
            XCTAssertLessThan(longestSilence(s, 0..<min(edge, total)), 1024, "\(name): silence at the start (encoder priming)")
            XCTAssertLessThan(longestSilence(s, max(0, total - edge)..<total), 1024, "\(name): silence at the end (encoder padding)")
        }
        // About 13 MB at 96 kbit/s (Apple Lossless was 124 MB): a format change that bloats the app fails here.
        XCTAssertLessThan(bytes, 24 * 1024 * 1024, "music: \(bytes) bytes")
    }

    // MARK: - Music

    /// [b]'s samples, channel by channel.
    private func samples(_ b: AVAudioPCMBuffer) -> [[Float]] {
        (0..<Int(b.format.channelCount)).map { c in Array(UnsafeBufferPointer(start: b.floatChannelData![c], count: Int(b.frameLength))) }
    }

    /// The largest difference between [got] from frame [at] and [want] (stops early past [limit]).
    private func diff(_ got: [[Float]], at: Int, _ want: [[Float]], limit: Float = .infinity) -> Float {
        var worst: Float = 0
        for c in 0..<want.count {
            let g = got[c]
            let w = want[c]
            if at < 0 || at + w.count > g.count { return .infinity }
            for i in 0..<w.count {
                worst = max(worst, abs(g[at + i] - w[i]))
                if worst > limit { return worst }
            }
        }
        return worst
    }

    /// Where in [shifts] (added to [from]) [want] lines up best with [got]: the shift and its difference.
    private func align(_ got: [[Float]], from: Int, _ want: [[Float]], shifts: Range<Int>) -> (Int, Float) {
        var best = Float.infinity
        var at = -1
        for k in shifts {
            let d = diff(got, at: from + k, want, limit: best)
            if d < best { best = d; at = k }
        }
        return (at, best)
    }

    /// Plays [track] offline past its first loop point, in slices with a game frame's top-up after each (as the
    /// app's frames do), and checks the render is the file from its first frame, round and round: all of it,
    /// across the loop point, with nothing in between.
    private func checkLoopIsGapless(_ track: String) throws {
        // The reference: the whole file, read once from its first frame, with no seeking.
        let file = try AVAudioFile(forReading: try XCTUnwrap(converted(sounds.MUSIC_DIR, track), track))
        let total = Int(file.length)
        let whole = try XCTUnwrap(AVAudioPCMBuffer(pcmFormat: file.processingFormat, frameCapacity: AVAudioFrameCount(total)))
        try file.read(into: whole)
        XCTAssertEqual(Int(whole.frameLength), total, "\(track): the whole file is read")
        let ref = samples(whole)
        let channels = ref.count
        let edge = 2048
        let seamLoudest = ref.map { max($0.suffix(edge).map(\.magnitude).max() ?? 0, $0.prefix(edge).map(\.magnitude).max() ?? 0) }.max() ?? 0
        XCTAssertGreaterThan(seamLoudest, 0.01, "\(track): the loop point is heard")

        // Rendered in the file's own format, so nothing is converted on the way.
        let engine = AVAudioEngine()
        try engine.enableManualRenderingMode(.offline, format: file.processingFormat, maximumFrameCount: 4096)
        // Whether the track checked before this one (in the same test) still had its engine: every failure so far
        // was the second track's (moon's), never the first's (#65).
        let previousEngine = AudioTests.lastGaplessEngine.map { "alive (running \($0.isRunning))" } ?? "gone"
        AudioTests.lastGaplessEngine = engine
        let audio = GameAudio(engine: engine, live: false)
        audio.keepMusicLogs = true
        // Every buffer scheduled, as read: the file frame it came from and its samples.
        var scheduled: [(from: Int, samples: [[Float]])] = []
        audio.onScheduled = { [unowned self] b, from in scheduled.append((Int(from), self.samples(b))) }
        // A second's step: the fade in is over, the track is at full volume.
        audio.update(dt: 1, track: track, musicVolume: 1, sfxVolume: 0)
        XCTAssertEqual(audio.level(track), 1)
        XCTAssertEqual(audio.player(track)?.node.volume, 1)

        // The whole first pass and a few chunks more, 4096 frames at a time, topped up after each slice.
        let slice: AVAudioFrameCount = 4096
        let buf = try XCTUnwrap(AVAudioPCMBuffer(pcmFormat: engine.manualRenderingFormat, frameCapacity: slice))
        let want = total + 4 * Int(GameAudio.chunkFrames)
        var got = [[Float]](repeating: [], count: channels)
        for c in 0..<channels { got[c].reserveCapacity(want + Int(slice)) }
        // The render's own timeline, to tell where a gap comes from (#65). Every gap so far came with the queue full
        // (here every buffer for the first two seconds is queued before the first render), so it isn't the queue
        // running dry. Kept: each slice's wall-clock time, and the first slice that comes out silent where the file
        // is loud (playback taken to start at frame 0, as it does). There the node's state is noted and the render
        // waits 100 ms of wall-clock time before going on. An offline render runs tens of times faster than real
        // time, so a few milliseconds' delay on one of the node's own threads is a whole buffer of render: a gap
        // that ends at once after the wait was the node waiting on its own threads; a gap that lasts as long
        // anyway is in the node's timeline.
        var sliceNanos: [UInt64] = []
        var gapNote: String?
        var gapOpen = false
        var gapSlices = 0
        func loudest(_ s: [[Float]], from: Int, count: Int) -> Float {
            var m: Float = 0
            for c in 0..<s.count { for i in 0..<count { m = max(m, abs(s[c][(from + i) % s[c].count])) } }
            return m
        }
        func clockNow() -> String {
            let node = audio.player(track)?.node
            guard let nt = node?.lastRenderTime, nt.isSampleTimeValid || nt.isHostTimeValid,
                  let pt = node?.playerTime(forNodeTime: nt), pt.isSampleTimeValid else { return "-" }
            return String(pt.sampleTime)
        }
        while got[0].count < want {
            let t0 = DispatchTime.now().uptimeNanoseconds
            let status = try engine.renderOffline(slice, to: buf)
            sliceNanos.append(DispatchTime.now().uptimeNanoseconds - t0)
            XCTAssertEqual(status, .success, "\(track): offline render")
            guard status == .success, buf.frameLength > 0, let data = buf.floatChannelData else { break }
            let at = got[0].count
            let n = Int(buf.frameLength)
            for c in 0..<channels { got[c].append(contentsOf: UnsafeBufferPointer(start: data[c], count: n)) }
            if gapNote == nil || gapOpen {
                let silentWhereLoud = loudest(got.map { Array($0[at..<(at + n)]) }, from: 0, count: n) < 1e-4
                    && loudest(ref, from: at % total, count: n) > 0.01
                if gapOpen {
                    if silentWhereLoud { gapSlices += 1 } else {
                        gapOpen = false
                        gapNote! += "; after the wait the gap went on \(gapSlices - 1) more slice(s), then sound at render frame \(at), " +
                            "the node's clock \(clockNow()), last top-up: \(audio.player(track)?.log?.last ?? "-")"
                    }
                } else if silentWhereLoud {
                    let p0 = audio.player(track)
                    let wallMs = Double(sliceNanos.reduce(0, +)) / 1e6
                    let recent = sliceNanos.suffix(17).dropLast().map { String(format: "%.2f", Double($0) / 1e6) }.joined(separator: ",")
                    gapNote = "first silent slice where the file is loud at render frame \(at) (\(String(format: "%.1f", wallMs)) ms of wall " +
                        "clock into the render; the 16 slices before it took \(recent) ms): node playing \(p0?.node.isPlaying ?? false), " +
                        "its clock \(clockNow()), last top-up: \(p0?.log?.last ?? "-"); waited 100 ms"
                    gapOpen = true
                    gapSlices = 1
                    Thread.sleep(forTimeInterval: 0.1)
                }
            }
            audio.update(dt: Double(slice) / 44_100, track: track, musicVolume: 1, sfxVolume: 0)
        }
        if gapOpen { gapNote! += "; the gap lasted to the render's end (\(gapSlices) slices)" }
        let renderSeconds = Double(sliceNanos.reduce(0, +)) / 1e9
        let slowest = sliceNanos.enumerated().max { $0.element < $1.element }
        let timeline = String(format: "render %.0fx real time (%.2f s of wall clock), slowest slice %.2f ms at render frame %ld; ",
                              Double(got[0].count) / 44_100 / max(renderSeconds, 1e-9), renderSeconds,
                              Double(slowest?.element ?? 0) / 1e6, (slowest?.offset ?? 0) * Int(slice)) +
            "gap: \(gapNote ?? "no silent slice where the file is loud"); the previous track's engine at the start: \(previousEngine)"
        // The wait shortens a gap and could make a late start pass: any silent slice where the file is loud fails here.
        XCTAssertNil(gapNote, "\(track): a gap in the render; \(timeline)")

        // What was scheduled: each buffer the file's frames where it was read, and each following on from the last.
        var queued = 0
        var expectFrom = 0
        var scheduleFaults: [String] = []
        for (k, b) in scheduled.enumerated() {
            let n = b.samples[0].count
            if b.from != expectFrom { scheduleFaults.append("buffer \(k) (render frame \(queued)) read from \(b.from), not \(expectFrom)") }
            let d = b.from + n <= total ? diff(b.samples, at: 0, ref.map { Array($0[b.from..<(b.from + n)]) }) : .infinity
            if d >= 1e-3 { scheduleFaults.append("buffer \(k) (render frame \(queued), \(n) frames from \(b.from)) differs from the file by \(d)") }
            queued += n
            expectFrom = (b.from + n) % total
        }
        XCTAssertEqual(scheduleFaults, [], "\(track): the buffers scheduled aren't the file in order")

        // Where playback started: the first loud stretch of the render lined up, to the sample, with the file's.
        let loud: Float = 0.01
        func firstLoud(_ s: [[Float]]) -> Int? { (0..<s[0].count).first { i in s.contains { abs($0[i]) > loud } } }
        let refFirst = try XCTUnwrap(firstLoud(ref), "\(track): the file is silent")
        let gotFirst = try XCTUnwrap(firstLoud(got), "\(track): the render is silent")
        let stretch = ref.map { Array($0[refFirst..<min(total, refFirst + 4096)]) }
        let (shift, shiftErr) = align(got, from: gotFirst - 64, stretch, shifts: 0..<129)
        XCTAssertLessThan(shiftErr, 1e-3, "\(track): the render's first loud stretch is the file's (best match \(shiftErr))")
        let start = gotFirst - 64 + shift - refFirst
        let p = try XCTUnwrap(audio.player(track))
        /// The player's top-ups whose count was near rendered frame [frame], and anything odd in its reading.
        func topUps(near frame: Int) -> String {
            let chunk = Int(GameAudio.chunkFrames)
            let lines = (p.log ?? []).filter { line in
                guard line.hasPrefix("scheduled="), let r = line.range(of: "played=") else { return true }
                let played = Int(line[r.upperBound...].prefix { $0.isNumber }) ?? -1
                return played >= frame - 3 * chunk && played <= frame + chunk
            }
            return "first loud frame \(refFirst) in the file, \(gotFirst) in the render; top-ups near frame \(frame): " +
                lines.prefix(40).joined(separator: " | ")
        }
        XCTAssertGreaterThanOrEqual(start, 0, "\(track): playback started at +\(start)")
        XCTAssertLessThan(start, Int(GameAudio.chunkFrames), "\(track): playback started late, at +\(start); \(topUps(near: start)); \(timeline)")
        guard start >= 0, start < Int(GameAudio.chunkFrames) else { return }
        XCTAssertGreaterThan(got[0].count - start, total + Int(GameAudio.chunkFrames), "\(track): the render goes well past the loop point")
        let before = got.map { $0[0..<start].map(\.magnitude).max() ?? 0 }.max() ?? 0
        XCTAssertLessThan(before, 1e-3, "\(track): silence before playback starts")

        /// What the render holds from frame [i] on: the file's frames at some offset from where they should be
        /// (a chunk skipped or played again), silence, or neither; at [i] and further on; and the buffer that
        /// should have been playing there, as scheduled, against the file.
        func jump(at i: Int) -> String {
            let chunk = Int(GameAudio.chunkFrames)
            let w = 2048
            func place(_ at: Int) -> String {
                guard at + w <= got[0].count else { return "\(at): past the render" }
                let window = got.map { Array($0[at..<(at + w)]) }
                let loudest = window.map { $0.map(\.magnitude).max() ?? 0 }.max() ?? 0
                if loudest < 1e-4 { return "\(at): silent" }
                let should = (at - start) % total
                var best = Float.infinity
                var bestShift = 0
                for shift in -8 * chunk...8 * chunk {
                    let from = should + shift
                    guard from >= 0, from + w <= total else { continue }
                    var worstHere: Float = 0
                    for c in 0..<channels {
                        for j in 0..<w {
                            worstHere = max(worstHere, abs(window[c][j] - ref[c][from + j]))
                            if worstHere >= best { break }
                        }
                        if worstHere >= best { break }
                    }
                    if worstHere < best { best = worstHere; bestShift = shift }
                }
                return best < 1e-3 ? "\(at): the file \(bestShift >= 0 ? "+" : "")\(bestShift) frames off (\(Double(bestShift) / Double(chunk)) chunks)"
                    : "\(at): not the file within 8 chunks (closest \(bestShift), off by \(best)), loudest \(loudest)"
            }
            var held = 0
            var covering = "none"
            for (k, b) in scheduled.enumerated() {
                let n = b.samples[0].count
                if i - start < held + n {
                    let o = i - start - held
                    let f = b.from + o
                    let firstLast = "first \(b.samples[0][0]) (file \(ref[0][b.from])), last \(b.samples[0][n - 1]) (file \(ref[0][min(total - 1, b.from + n - 1)]))"
                    let here = f < total ? "at the bad frame \(b.samples[0][o]) (file \(ref[0][f]))" : ""
                    covering = "buffer \(k): render frames \(held)..<\(held + n), file \(b.from)..<\(b.from + n), frameLength \(n), \(firstLast), \(here)"
                    break
                }
                held += n
            }
            return "jump: " + [place(i), place(i + 4096), place(i + chunk), place(i + 4 * chunk)].joined(separator: "; ") +
                "; " + covering + "; \(scheduled.count) buffers scheduled"
        }

        // From there on, the file and the file again: every frame, the loop point included.
        var worst: Float = 0
        var firstBad = -1
        for c in 0..<channels {
            let g = got[c]
            let w = ref[c]
            for i in start..<g.count {
                let d = abs(g[i] - w[(i - start) % total])
                if d > worst { worst = d }
                if d >= 1e-3 && (firstBad < 0 || i - start < firstBad) { firstBad = i - start }
            }
        }
        var detail = ""
        if worst >= 1e-3 { detail = jump(at: start + firstBad) + "; " + topUps(near: start + firstBad) }
        XCTAssertLessThan(worst, 1e-3, "\(track): the render differs from the file by up to \(worst); first at frame \(firstBad % total) of \(total), " +
                          "pass \(firstBad / total + 1) (playback started at +\(start)); \(timeline); \(detail)")
        XCTAssertGreaterThanOrEqual(p.passes, 1, "\(track): the reading went round the loop point")
        XCTAssertGreaterThan(p.ahead, 0, "\(track): the queue is kept topped up")
    }


    /// A main thread stalled for longer than the queue lasts (the node starves, its clock running on): once it is
    /// back, one top-up refills the queue, and the queue doesn't grow by the stall's length, decoding it all at
    /// once and keeping it queued for good.
    func testAStallLongerThanTheQueueCostsOneTopUp() throws {
        let file = try AVAudioFile(forReading: try XCTUnwrap(converted(sounds.MUSIC_DIR, "title"), "title"))
        let engine = AVAudioEngine()
        try engine.enableManualRenderingMode(.offline, format: file.processingFormat, maximumFrameCount: 4096)
        let audio = GameAudio(engine: engine, live: false)
        audio.update(dt: 1, track: "title", musicVolume: 1, sfxVolume: 0)
        let p = try XCTUnwrap(audio.player("title"))
        let slice: AVAudioFrameCount = 4096
        let buf = try XCTUnwrap(AVAudioPCMBuffer(pcmFormat: engine.manualRenderingFormat, frameCapacity: slice))
        // The stall: four seconds rendered with no frame's top-up, so the queue (two seconds, and the first
        // frame's second counted as played) runs dry.
        var stalled = 0
        while stalled < 4 * 44_100 {
            XCTAssertEqual(try engine.renderOffline(slice, to: buf), .success)
            stalled += Int(slice)
        }
        let before = p.scheduled
        // Back: ten game frames, a slice each.
        for _ in 0..<10 {
            audio.update(dt: Double(slice) / 44_100, track: "title", musicVolume: 1, sfxVolume: 0)
            XCTAssertEqual(try engine.renderOffline(slice, to: buf), .success)
        }
        let added = p.scheduled - before
        XCTAssertLessThanOrEqual(added, GameAudio.aheadFrames + Int64(GameAudio.chunkFrames) + 10 * Int64(slice),
                                 "after the stall the queue was topped up once, not by the stall's length (added \(added))")
    }

    /// The play count's arithmetic, readings given by hand (an offline render gives them in one order only): a
    /// stall is cut off at what was scheduled, and no witness that lags or is set back holds the count back
    /// while another keeps up. A count held back leaves the queue empty, heard as a gap (moon's render on CI, #65).
    func testThePlayCountTakesTheFurthestWitnessAndCutsAStallOff() {
        let chunk = Int64(GameAudio.chunkFrames)
        // The clock alone through a stall: three seconds with no top-up, the node played what it had, then nothing.
        var stall = PlayCount()
        stall.update(consumed: 0, clock: 0, scheduled: 6 * chunk)
        XCTAssertEqual(stall.played, 0)
        stall.update(consumed: 0, clock: 132_300, scheduled: 6 * chunk)
        XCTAssertEqual(stall.played, 6 * chunk, "no more than was scheduled")
        // Topped up: the new buffers play from now on, and the count goes on from what was scheduled.
        stall.update(consumed: 0, clock: 132_300 + 4096, scheduled: 12 * chunk)
        XCTAssertEqual(stall.played, 6 * chunk + 4096, "the stall's silence isn't counted as played")

        // A clock reading that jumps far ahead, then back: one top-up, and the frames' time carries the count on.
        var jump = PlayCount()
        jump.update(consumed: 0, clock: 4096, elapsed: 4096, scheduled: 6 * chunk)
        XCTAssertEqual(jump.played, 4096)
        jump.update(consumed: 0, clock: 10_000_000, elapsed: 4096, scheduled: 6 * chunk)
        XCTAssertEqual(jump.played, 6 * chunk, "a jump ahead costs one top-up")
        jump.update(consumed: 0, clock: 8192, elapsed: 4096, scheduled: 12 * chunk)
        XCTAssertEqual(jump.played, 6 * chunk, "the count never goes back")
        for _ in 0..<22 { jump.update(consumed: 0, clock: nil, elapsed: 4096, scheduled: 12 * chunk) }
        XCTAssertEqual(jump.played, 6 * chunk + 4096, "the frames' time goes on past it, the clock set back holding nothing up")
        // The callbacks count too, when they are furthest.
        jump.update(consumed: 8 * chunk, clock: nil, scheduled: 12 * chunk)
        XCTAssertEqual(jump.played, 8 * chunk)

        // The frames' time alone through a stall: cut off at what was scheduled, as the clock is.
        var frames = PlayCount()
        for _ in 0..<3 { frames.update(consumed: 0, clock: nil, elapsed: 4096, scheduled: 6 * chunk) }
        XCTAssertEqual(frames.played, 3 * 4096, "the frames' time counts")
        frames.update(consumed: 0, clock: nil, elapsed: 4 * 44_100, scheduled: 6 * chunk)
        XCTAssertEqual(frames.played, 6 * chunk)
        frames.update(consumed: 0, clock: nil, elapsed: 4096, scheduled: 12 * chunk)
        XCTAssertEqual(frames.played, 6 * chunk + 4096)
    }

    /// The clock moves in render quanta (1024 frames) while a 60 Hz frame is 735: some frames see no step, some
    /// a whole quantum. Topped up every frame as [GameAudio.fill] does, the count must stay within a quantum of
    /// the frames' time: adding the larger of the two steps each frame counted about 28% ahead, and the queue
    /// grew without end (review of #65).
    func testThePlayCountDoesntRunAheadOfTheMusicWithAQuantizedClock() {
        let quantum: Int64 = 1024
        let frame: Int64 = 735
        let clocks: [(String, (Int64) -> Int64)] = [
            ("steps of 0 and 1024 in turn", { k in quantum * (k / 2) }),
            ("the clock in whole quanta", { k in quantum * (frame * k / quantum) }),
        ]
        for (name, clock) in clocks {
            var count = PlayCount()
            var scheduled = Int64(6) * Int64(GameAudio.chunkFrames)
            var worst: Int64 = 0
            for k in Int64(1)...3600 {
                count.update(consumed: 0, clock: clock(k), elapsed: frame, scheduled: scheduled)
                while scheduled - count.played < GameAudio.aheadFrames { scheduled += Int64(GameAudio.chunkFrames) }
                worst = max(worst, abs(count.played - k * frame))
            }
            XCTAssertLessThanOrEqual(worst, quantum, "\(name): the count strayed \(worst) frames from the frames' time")
            XCTAssertLessThan(scheduled - count.played, GameAudio.aheadFrames + Int64(GameAudio.chunkFrames),
                              "\(name): the queue stays its size")
        }
    }

    func testOnlyAnEmptyReadNearTheFilesEndWrapsToItsStart() {
        let length: Int64 = 1_690_857
        let chunk = Int64(GameAudio.chunkFrames)
        XCTAssertTrue(GameAudio.emptyReadIsTheEnd(at: length - 1024, length: length), "a packet table that overstates the length")
        XCTAssertTrue(GameAudio.emptyReadIsTheEnd(at: length - chunk, length: length))
        XCTAssertFalse(GameAudio.emptyReadIsTheEnd(at: length - chunk - 1, length: length), "mid-file: tried again, not wrapped")
        XCTAssertFalse(GameAudio.emptyReadIsTheEnd(at: 81 * chunk, length: length), "mid-file: tried again, not wrapped")
        XCTAssertFalse(GameAudio.emptyReadIsTheEnd(at: 0, length: length), "at the start: nothing to wrap to")
        XCTAssertFalse(GameAudio.emptyReadIsTheEnd(at: 0, length: 1024), "a file shorter than a chunk, at its start")
    }

    func testAFailedEngineStartWaitsTwiceAsLongEachTimeUpToHalfAMinute() {
        var wait: CFTimeInterval = 1
        var waits: [CFTimeInterval] = []
        for _ in 0..<7 {
            wait = GameAudio.nextStartWait(after: wait, started: false)
            waits.append(wait)
        }
        XCTAssertEqual(waits, [2, 4, 8, 16, 30, 30, 30])
        XCTAssertEqual(GameAudio.nextStartWait(after: 30, started: true), 1, "a start that works: a second again")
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

    // MARK: - Interruptions, resets, missing files (review of #65)

    func testAnInterruptionWithNoEndIsOverWhenTheAppComesBack() throws {
        let engine = try offlineEngine()
        let audio = GameAudio(engine: engine, live: false)
        audio.update(dt: 1, track: "title", musicVolume: 1, sfxVolume: 1)
        audio.interruptionBegan()
        XCTAssertTrue(audio.interrupted)
        audio.play("jump")
        XCTAssertEqual(audio.effectsPlayed, 0, "silent during the interruption")
        // No .ended ever comes (an alarm, Siri, an app suspended mid-interruption): the app goes away and back.
        audio.suspend()
        audio.resume()
        XCTAssertFalse(audio.interrupted)
        audio.update(dt: 0.1, track: "title", musicVolume: 1, sfxVolume: 1)
        audio.play("jump")
        XCTAssertEqual(audio.effectsPlayed, 1, "effects are heard again")
        XCTAssertEqual(audio.player("title")?.node.isPlaying, true, "the music plays again")
    }

    /// Starting the engine while the session activates would wait on it, on the main thread (review of #65).
    func testTheEngineWaitsForTheLastActivationOfTheSession() throws {
        let engine = try offlineEngine()
        var finish: [() -> Void] = []
        let audio = GameAudio(engine: engine, live: false, activate: { finish.append($0) })
        func frame() {
            audio.update(dt: 0.1, track: "title", musicVolume: 1, sfxVolume: 1)
            audio.play("jump")
        }
        frame()
        XCTAssertTrue(engine.isRunning)

        // Back in front, and a call ends too: two activations.
        audio.suspend()
        audio.resume()
        audio.interruptionEnded()
        XCTAssertEqual(finish.count, 2)
        frame()
        XCTAssertFalse(engine.isRunning, "both are still going")
        finish[0]()
        frame()
        XCTAssertFalse(engine.isRunning, "one is still going")
        finish[1]()
        XCTAssertTrue(engine.isRunning, "the last one starts it")

        // Away again before the activation finishes: it starts nothing.
        audio.suspend()
        audio.resume()
        audio.suspend()
        XCTAssertEqual(finish.count, 3)
        finish[2]()
        XCTAssertFalse(engine.isRunning, "the app is in the background")
    }

    func testOnlyARealInterruptionSilencesTheGame() throws {
        let audio = GameAudio(engine: try offlineEngine(), live: false)
        let type = AVAudioSessionInterruptionTypeKey
        // iOS 14.5+: a .began only because the app was suspended. No .ended follows it: ignored.
        audio.interruption([type: AVAudioSession.InterruptionType.began.rawValue,
                            AVAudioSessionInterruptionReasonKey: AVAudioSession.InterruptionReason.appWasSuspended.rawValue])
        XCTAssertFalse(audio.interrupted)
        audio.interruption([type: AVAudioSession.InterruptionType.began.rawValue])
        XCTAssertTrue(audio.interrupted, "a call")
        audio.interruption([type: AVAudioSession.InterruptionType.ended.rawValue])
        XCTAssertFalse(audio.interrupted, "the call ended")
    }

    func testAfterAMediaServicesResetEverythingIsMadeAgainOnANewEngine() throws {
        let first = try offlineEngine()
        let audio = GameAudio(engine: first, live: false)
        audio.update(dt: 1, track: "title", musicVolume: 1, sfxVolume: 1)
        let oldNode = try XCTUnwrap(audio.player("title")?.node)
        let second = try offlineEngine()
        audio.rebuild(with: second)
        XCTAssertTrue(audio.engine === second, "a new engine")
        XCTAssertTrue(audio.effectsOnEngine, "the effect players are on the new engine")
        let p = try XCTUnwrap(audio.player("title"), "the track playing is kept")
        XCTAssertFalse(p.node === oldNode, "a new player for it")
        XCTAssertTrue(p.node.engine === second)
        XCTAssertGreaterThan(p.ahead, 0, "its queue is filled again")
        audio.update(dt: 0.1, track: "title", musicVolume: 1, sfxVolume: 1)
        XCTAssertTrue(second.isRunning)
        XCTAssertTrue(p.node.isPlaying)
        audio.play("jump")
        XCTAssertEqual(audio.effectsPlayed, 1)
        let got = try render(second, frames: 8192)
        XCTAssertGreaterThan(got[0].map { abs($0) }.max() ?? 0, 0.01, "the new engine is heard")
    }

    func testATrackThatCantBeOpenedIsNotTriedAgainEveryFrame() throws {
        let audio = GameAudio(engine: try offlineEngine(), live: false)
        for _ in 0..<3 { audio.update(dt: 1.0 / 60, track: "no_such_track", musicVolume: 1, sfxVolume: 1) }
        XCTAssertEqual(audio.openAttempts, 1, "tried once, not every frame")
        XCTAssertNil(audio.currentTrack)
        audio.update(dt: 1.0 / 60, track: "title", musicVolume: 1, sfxVolume: 1)
        XCTAssertEqual(audio.openAttempts, 2)
        XCTAssertEqual(audio.currentTrack, "title")
        // Asked for anew: tried again (once).
        for _ in 0..<3 { audio.update(dt: 1.0 / 60, track: "no_such_track", musicVolume: 1, sfxVolume: 1) }
        XCTAssertEqual(audio.openAttempts, 3)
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

    /// Only a UI test's "-silent" leaves the sound out (#128); the app, and every other launch, makes it.
    func testOnlyASilentLaunchHasNoSound() {
        XCTAssertTrue(GameViewController.wantsAudio(["Byrdman"]))
        XCTAssertTrue(GameViewController.wantsAudio(["Byrdman", "-resetSaves", "-autopilot", "-speed", "3"]))
        XCTAssertFalse(GameViewController.wantsAudio(["Byrdman", "-resetSaves", "-silent", "-autopilot"]))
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
