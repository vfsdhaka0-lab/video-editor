# Video Editor (Android)

A video editor for Android built with Kotlin, Jetpack Compose and Media3.

**Stack:** Kotlin · Jetpack Compose (Material 3) · Media3 (ExoPlayer + Transformer) · MVVM · min SDK 26

## Roadmap (v1)

- [x] 1. Pick videos from the gallery
- [ ] 2. Timeline with trim and split
- [ ] 3. Merge multiple clips
- [ ] 4. Text overlay and background music
- [ ] 5. Speed control (0.5x to 2x)
- [ ] 6. Export to MP4 with progress (720p / 1080p)

## Project structure

```
app/src/main/java/com/example/videoeditor/
├── ui/        Compose screens, ViewModels, theme, permission helpers
├── domain/    Pure Kotlin: models, repository interfaces, use cases
├── data/      MediaStore access and repository implementations
├── editor/    Media3 editing engine (timeline, Transformer export); starts in feature 2
└── di/        Hand-written dependency container
```

Dependencies point inward: `ui -> domain <- data`. `editor` will be used by `ui` through domain interfaces.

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
Download it from the run's **Artifacts** section on GitHub.

## Before you publish

- Rename the package `com.example.videoeditor` and `applicationId` in `app/build.gradle.kts`.
- Add a launcher icon.
# video-editor
# video-editor
# video-editor
# video-editor
