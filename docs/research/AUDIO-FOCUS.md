# Audio focus, silent mode and gapless loops (Launch 09, 2026-12-02)

Research behind Launch batch 09 (#212, #186, #178, #158). Decisions are also in `DESIGN.md` (Settings).

## Silent mode vs media volume (#212)
- Android routes game audio (`USAGE_GAME`) to the media stream (`STREAM_MUSIC`); the ringer mode
  controls the ring and notification streams, not media. Most Android games ignore the ringer and
  follow the media volume [S1][S2].
- Do Not Disturb with priority-only changes the ringer the app sees, so a ringer-based mute also
  silenced the game under DND / Bedtime (seen on the device in #212).
- **Decision (owner, 2026-12-01):** sound follows the media volume. QUIET ON SILENT stays as an
  opt-in switch, off by default; saves from before settings v3 get the new default (their line
  always said `quietOnSilent=1`, chosen or not). When on, the Audio tab says "(PHONE ON SILENT)".

## Audio focus (#186, #178)
- Apps should request focus before playing and abandon it when they stop; on `AUDIOFOCUS_LOSS`
  (another app started playback for good) an app should stop and not take focus back by itself [S3].
- `AudioFocusRequest.Builder.setAcceptsDelayedFocusGain(true)` lets a request made while focus is
  locked (a phone call) return `AUDIOFOCUS_REQUEST_DELAYED`; the listener receives
  `AUDIOFOCUS_GAIN` when the call ends [S3][S4].
- **Decision:** `FocusKeeper` holds focus only while the app is in front and the game can be heard;
  a permanent loss is answered by abandoning, and only resume or turning a sound on asks again; a
  delayed request waits for its gain, and a refused one is retried on the next screen.

## Gapless loops (#158)
- Android's Ogg extractor reads the Vorbis comment `ANDROID_LOOP=true` and marks the stream to
  loop inside the decoder (no end-of-stream, seek and restart); `MediaPlayer.setLooping` on an
  untagged file restarts the stream at each loop [S5].
- **Decision (Launch 09, superseded):** tag all 17 music files (`ANDROID_LOOP=true`, written with mutagen 1.48; the audio
  pages are untouched and the lengths unchanged), keep `isLooping = true`, and test the tag in
  `AudioAssetsTest`. The ear check on a real phone is left to the owner (the emulators have no audio out).
- Launch 18 (owner decision on #158, 2026-12-03: gapless in code, with a device test). Findings:
  - `MediaPlayer.setNextMediaPlayer(next)` hands playback to a prepared player when the current one
    ends, with no gap; the current one must not loop [S6].
  - AOSP's `NuPlayerDriver` handles the end of playback by seeking the same player to 0 when it is
    looping **or** its file is auto-looped (the `ANDROID_LOOP` tag's `kKeyAutoLoop`), and then sends
    no completion; the next player is only started on a completion [S7]. So a tagged file's loop is
    the same seek to 0 as `isLooping`, and it blocks the chain.
  - Measured on `byrdman_render` (API 36): with the tagged files, `MusicLoopE2ETest` seeked the
    title track 0.4 s before its end and the chain's hand-over never came in 10 s (the track went on
    playing); with the tags removed it comes every time, through pause and resume and focus changes.
- **Decision (Launch 18):** chain two players per track in `AudioPlayer.Voice` (the finished one is
  released and a fresh one chained behind the new one; with no second player it falls back to
  `isLooping`), remove the `ANDROID_LOOP` comment from all 17 files (mutagen 1.47; lengths
  unchanged), and make `AudioAssetsTest` fail if any file has it again. The owner gives it the final
  listen on a real phone.

## Sources
- [S1] Android developers, "Audio output: volume controls" (`setVolumeControlStream`), developer.android.com/guide/topics/media-apps/volume-and-earphones
- [S2] Android developers, `AudioAttributes.USAGE_GAME`, developer.android.com/reference/android/media/AudioAttributes
- [S3] Android developers, "Manage audio focus", developer.android.com/media/optimize/audio-focus
- [S4] Android developers, `AudioFocusRequest.Builder#setAcceptsDelayedFocusGain`, developer.android.com/reference/android/media/AudioFocusRequest.Builder
- [S5] AOSP `frameworks/av/media/extractors/ogg/OggExtractor.cpp` (`ANDROID_LOOP` comment, `kKeyAutoLoop`), cs.android.com
- [S6] Android developers, `MediaPlayer#setNextMediaPlayer`, developer.android.com/reference/android/media/MediaPlayer#setNextMediaPlayer(android.media.MediaPlayer)
- [S7] AOSP `frameworks/av/media/libmediaplayerservice/nuplayer/NuPlayerDriver.cpp` (`MEDIA_PLAYBACK_COMPLETE`: `if (mLooping || mAutoLoop)` it calls `seekToAsync(0)`, restarts the sink and returns: "don't send completion event when looping") and `MediaPlayerService.cpp` (`Client::notify` starts `mNextClient` on `MEDIA_PLAYBACK_COMPLETE`), cs.android.com
