<p align="center"><img src="app/src/main/res/drawable/oculus_wordmark.png" width="350" alt="Oculus Logo"></p>
<p align="center">An Android sheet music scanner that converts staff, jianpu (123), and letter notation with AI recognition and audio playback</p>

## Deliverables

| Item | Link |
| --- | --- |
| Installer (APK) | [oculus.apk](oculus.apk) (v0.0.0.26) |
| Demo video | [Watch the demo](add link) |
| Product poster | [View the poster](add link) |
| Repository | [https://github.com/chrysan95/Oculus](https://github.com/chrysan95/Oculus) |

## Overview

Oculus is a Kotlin + Jetpack Compose app built for three common problems:

| Problem | Oculus solution |
| --- | --- |
| Finding loose sheet music and wanting a usable copy | Scan a page (or share an image from another app) and Gemini transcribes it into an editable score, keeping the title and composer if they are printed on it |
| Reading only staff notation, or only number notation (*not angka*) | Switch any score between staff, `123` (jianpu/number), and `ABC` (letter) views, plus explanations for musical terms |
| Not knowing how the piece sounds | Built-in `abcjs` player, with each note highlighted as it plays |

The app has three swipeable pages:

| Page | Gesture | Purpose |
| --- | --- | --- |
| **History** | Swipe right from Scan | Saved scores -> search, open, edit, delete |
| **Scan** | Home page | Camera with a resizable scan frame |
| **Type notes** | Swipe left from Scan | Enter your own music by hand (single or two hands) |

## Features

### Scan
- CameraX preview with a draggable crop frame mapped onto the 4:3 photo.
- Also accepts images shared directly from other apps (`ACTION_SEND` for `image/*`).
- Downscales images up to 2400 px and runs an optional blur check before sending.
- Tall pages are split into up to 2 strips (`PageSplitter.split(page, maxStrips = 2)`) and analyzed in parallel for better accuracy.
- Responses stream from Gemini through Firebase AI Logic as structured JSON (`Score`: piece info, key, time signature, tempo, staves, measures, notes, chord tones, and musical terms).
- Waits up to `150s` for the first chunk (for thinking time) and `30s` between streaming chunks (`90s` on fallback models), with a Cancel button on the scanning screen that aborts immediately and refunds the scan.
- Caches `GenerativeModel` instances and tries `gemini-3.8-flash` → `gemini-3.6-flash` → `gemini-3.1-flash-lite` (`GeminiClient.MODELS`) if a model is overloaded (`503`), rate-limited (`429`), or stalls.
- `ScanQuota` is configured for 3 scans per device per day in DataStore (`quota`), refunding failed or canceled scans. *(Ensure `quota.tryConsume()` is uncommented in `MainViewModel.kt` for enforcement.)*

### Result
- Switch between staff, `123` (number), and `ABC` (letter) notation for both hands (treble and bass staves).
- Audio preview via `abcjs` in an AndroidX WebView (`assets/abc/player.html`), highlighting each note as it plays.
- Optional metronome, auto-scroll, auto-hide pill, blur check, and default notation view (`STAFF`) stored in DataStore (`settings`).
- Export as **PNG**, **PDF** (A4, multi-page for long scores), **MusicXML** (`.musicxml`), or **MIDI** (`.mid`).

### Type notes
- A 4-step "add your own music" flow, also used to edit saved scores.
- Tap **`+ Add left hand`** when creating a new score (or editing a 1-staff score) to switch between **Right hand** (treble) and **Left hand** (bass), or tap **`Remove left hand`** to go back to a single staff.
- Accepts number notation (`1 2 3 4 | 5 6 - -`) and `ABC` letters, converting both hands automatically when switching modes.
- Custom keypad: `♭ # ↑ ↓ ♪ ♬` modify the selected note or queue for the next one.
- Copy and paste as plain text through Android's system `ClipboardManager`.

### History
- Every scanned and typed score is saved locally in DataStore and can be searched, reopened, or edited.

## How It Works

```text
Camera / Share Intent     App (Kotlin)                            Firebase                    Gemini
─────────────────────     ────────────                            ────────                    ──────
photo + crop frame ─────▶ downscale (≤2400px) & blur check
                          crop → PageSplitter (up to 2 strips)
                          ScanQuota (3/day, refunded on error/cancel)
                          GeminiClient (cached models, parallel) ▶ App Check (Play Integrity)
                                                                   Firebase AI Logic ───────▶ image → Score JSON
                          ◀────────────────────────────────────────────────────────────────── streamed response
                          parse Score (extractJson) → NotationConverter (staff / 123 / ABC)
                          AbcConverter → abcjs player (WebView)
                          HistoryRepository (save locally)
```

## Tech Stack

| Layer | Technology |
| --- | --- |
| Language | Kotlin 2.4.10 (AGP 9.4.1, Java 11 bytecode) |
| UI | Jetpack Compose (BOM `2026.02.01`), Material 3, custom neumorphic theme (purple palette) |
| Camera | CameraX 1.4.2 |
| AI | Gemini via Firebase AI Logic (`firebase-ai`, Firebase BOM `35.3.0`, `ThinkingLevel.LOW`) |
| Security | Firebase App Check (Play Integrity / debug provider) |
| Audio | `abcjs` (`abcjs-basic-min.js` in `assets/abc/`) in an AndroidX WebView (`androidx.webkit` 1.18.0) |
| Storage | DataStore Preferences 1.3.0 (`history`, `settings`, `quota`) |
| Serialization | `kotlinx.serialization` JSON 1.13.0 |
| Font | Barlow Semi Condensed |
| Min / compile / target SDK | 29 (Android 10) / 37 / 37 |

## Project Structure

```text
Oculus/
├── app/
│   ├── release/
│   │   ├── app-release.apk              
│   │   └── output-metadata.json
│   ├── build.gradle.kts
│   └── src/main/
│       ├── assets/abc/                  # abcjs-basic-min.js + player.html
│       └── java/com/example/oculus/
│           ├── MainActivity.kt          # edge-to-edge UI + ACTION_SEND image share
│           ├── MainViewModel.kt         # app state, blur check, quota, Gemini flow
│           ├── OculusApplication.kt     # Firebase + App Check setup
│           ├── data/                    # ExportUtils, GeminiClient, HistoryRepository, ImageUtils,
│           │                            # PageSplitter, ScanQuota, SettingsRepository
│           ├── model/                   # Score (PieceInfo, Staff, Measure, Note, ChordTone, Term)
│           ├── music/                   # AbcConverter, MusicXmlConverter, NotationConverter,
│           │                            # NoteTokens, PitchUtils, PlayTimeline, TypedNotesParser/Writer
│           ├── player/                  # AbcPlayer + WebView JS bridge
│           └── ui/
│               ├── components/          # Glow, GuideDialog, NotationView, NoteGrid, NoteKeypad,
│               │                        # OculusDialog, OculusTopBar, SettingsDialog, WheelPicker
│               ├── screens/             # Camera, History, Home, OculusApp, Result,
│               │                        # Scanning, Splash, TypeNotes
│               └── theme/               # Color, Neu, Theme, Type
├── gradle/libs.versions.toml
├── build.gradle.kts
├── gradle.properties
├── oculus.apk                           # release installer (v0.0.0.26)
├── README.md
└── settings.gradle.kts
```

## Installing the App

1. Download [oculus.apk](oculus.apk) to an Android phone (Android 10 or newer).
2. Open the file and allow **Install unknown apps** when prompted.
3. Open Oculus and allow camera access.
4. An internet connection is needed for scanning. Typing notes, history, and playback work offline.

## Building from Source

**Requirements:** Android Studio (latest stable), JDK 17+, and an Android 10+ device or emulator.

```bash
git clone [https://github.com/chrysan95/Oculus.git](https://github.com/chrysan95/Oculus.git)
```

1. Open the project in Android Studio and let Gradle sync.
2. Create a Firebase project, register an Android app with package `com.example.oculus`, and place its `google-services.json` inside `app/` (excluded from this repo).
3. Enable **Firebase AI Logic** (Gemini Developer API) and **App Check** in the Firebase console.
4. In **Google Cloud Console → APIs & Services → Credentials**, ensure your Android API key allows `Firebase AI Logic API`, `Firebase App Check API`, and `Firebase Installations API`, and add **both** your debug and release SHA-1 fingerprints (`./gradlew signingReport`) under **Android restrictions**.
5. For debug builds, run the app once, copy the `DebugAppCheckProvider` token from Logcat, and register it under **Firebase console → App Check → Manage debug tokens**.
6. Run the `app` configuration, or build a signed release APK via **Build → Generate Signed App Bundle / APK…**.

## Limitations

- Recognition depends on lighting and sharpness which means handwritten sheets, dense orchestral scores, or complex jianpu rhythms/octave dots can be misread (which may cause left-hand and right-hand beat counts to drift until edited).
- Title, composer, and key only appear accurately if printed on the page. If no key is printed, Gemini estimates one.
- Tall pages are split into at most 2 strips (`maxStrips = 2`) and downscaled to 2400 px max before sending.
- Typing notes uses `123`/ABC tokens and a custom keypad rather than a visual staff or piano-roll editor, and clipboard copy/paste is plain text only.
- Playback uses `abcjs` in an AndroidX WebView rather than a native sound engine.
- History, settings, and quota are stored locally in DataStore (no accounts or cloud sync), and PDF export renders notation images across A4 pages rather than vector engraving.
- Android 10+ (API 29+) only, distributed as a sideloaded APK rather than via Google Play.
- Scanning requires an internet connection and is subject to free Gemini tier limits (designed for 3 scans/day).
- This is a class project for Mobile App Development, not a commercial product.