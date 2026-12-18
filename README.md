# Video Editor (Android)

A video editor for Android built with Kotlin, Jetpack Compose and Media3.

**Stack:** Kotlin · Jetpack Compose (Material 3) · Media3 (ExoPlayer + Transformer) · MVVM · min SDK 26

## Highlights

- Transitions between clips (fade, slide, zoom), rotate / mirror / crop and zoom per clip
- Stickers: emoji and your own pictures, with size, opacity, rotation and a visible time range
- Captions imported from a subtitle (.srt) file; every line becomes an editable text
- Audio fade in / out for clips and for the music
- Export keeps running in the background (foreground service) and notifies you when it is done

- Home screen with saved projects (auto-saved while you edit, rename and delete from the home screen)
- CapCut-style text: multi-line, fonts, bold / italic / underline, colour, background box, alignment, opacity,
  pinch / twist / drag on the preview, in and out animations (fade, pop, slide)

- CapCut-style dark editor: fixed centre playhead, thumbnail timeline, pinch to zoom, drag trim handles
- Undo / redo, split, duplicate, reorder, per-clip speed (0.5x-2x) and volume
- Draggable text with colour, size, bold and a visible time range
- Music track with volume, filters, brightness / contrast / saturation, aspect ratios (original, 16:9, 9:16, 1:1, 4:5)
- Export to MP4 at 720p or 1080p with a progress bar

## Roadmap (v1)

- [x] 1. Pick videos from the gallery
- [x] 2. Timeline with trim and split
- [x] 3. Merge multiple clips
- [x] 4. Text overlay and background music
- [x] 5. Speed control (0.5x to 2x)
- [x] 6. Export to MP4 with progress (720p / 1080p)

## Project structure

```
app/src/main/java/com/example/videoeditor/
├── ui/        Compose screens, ViewModels, theme, permission helpers
├── domain/    Pure Kotlin: models, repository interfaces, use cases
├── data/      MediaStore access and repository implementations
├── editor/    Media3: preview player, composition builder, Transformer export
└── di/        Hand-written dependency container
```

Dependencies point inward: `ui -> domain <- data`. `domain/editing/TimelineOps` holds all
trim/split/merge/speed logic as pure functions (unit tested). `editor/` is the only place that
touches Media3 Transformer.

## How editing maps to Media3

| Feature | Implementation |
|---|---|
| Trim | `MediaItem.ClippingConfiguration` (preview and export) |
| Split | Two clips that share a source and have adjacent trim ranges |
| Merge | One `EditedMediaItemSequence` containing all clips in order |
| Speed 0.5x-2x | `SpeedChangeEffect` (video) + `SonicAudioProcessor` (audio) per clip |
| Text | Timed `TextOverlay` effects on the whole composition |
| Filters / adjust | `RgbFilter`, `RgbAdjustment`, `HslAdjustment`, `Brightness`, `Contrast` (same effects in preview and export) |
| Volume | `VolumeAudioProcessor` (16-bit PCM gain) per clip and for music |
| Aspect ratio | Output frame from the chosen ratio; each clip is letterboxed with `Presentation` |
| Music | Second, looping audio-only sequence mixed in by Transformer |
| Export | `Transformer` to H.264/AAC MP4 at 720p or 1080p, then saved to Movies/VideoEditor |

Export runs on Transformer's own threads; the main thread only starts it and polls progress.
Gallery queries, metadata reads and the final file copy run on `Dispatchers.IO`.

## Permissions

| Android version | Permission requested |
|---|---|
| 14+ (API 34) | `READ_MEDIA_VIDEO` + `READ_MEDIA_VISUAL_USER_SELECTED` (user may share only some videos) |
| 13 (API 33) | `READ_MEDIA_VIDEO` |
| 8 to 12 (API 26-32) | `READ_EXTERNAL_STORAGE` |

## Build

Requires JDK 17 and the Android SDK.

```bash
# one-time: generate the Gradle wrapper (Android Studio does this on first sync)
gradle wrapper --gradle-version 8.9

./gradlew assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

## CI

`.github/workflows/android.yml` builds a debug APK on every push and pull request.
Download the **video-editor-debug-apk** artifact from the run's **Artifacts** section on GitHub. This is a debug build, not a signed production release.

## Known limitations (v1)

- Exports continue in the background but stop if you force-stop the app.
- Not included: reverse, video-in-video (picture-in-picture clips), keyframes, automatic speech-to-text captions.
- Transitions dip through black (the clips do not overlap), so there is no true cross-dissolve yet.
- Text size and position in the export are approximate; check a test export and tune `CompositionBuilder`.
- Android 8-9 saves exports to the app's own Movies folder instead of the shared gallery.
- Projects reference your original video files; if a file is deleted, its clip is dropped when the project opens.

## Before you publish

- Rename the package `com.example.videoeditor` and `applicationId` in `app/build.gradle.kts`.
- Add a launcher icon.
