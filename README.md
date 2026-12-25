<p align="center">
  <img src="./icon.png" width="96" height="96" alt="DeepStudy logo" />
</p>

<h1 align="center">DeepStudy</h1>

<p align="center">
  <strong>Lock in. Recall actively. Track everything.</strong><br/>
  A fast, 100% offline study companion with a pure OLED black glass UI, native Android app blocking, active-recall flashcards, ambient focus audio, and zero tracking.
</p>

---

## Features

- **Drift-Free Focus Timer:** `25/5`, `50/10`, `90/20`, `Flowtime`, and `Custom` (Hours + Minutes) presets with **Strict Lock Mode**, full-screen **Focus Lock Screen** (hold 3s to unlock), and a floating mini-player dock that jumps right back to the timer orb.
- **App & Site Shield (Play Protect-safe):** 32 global & India distraction presets, searchable installed-app picker on Android, violation check-in, and exportable blocklists for browser extensions (`StayFocusd` / `LeechBlock` / `Cold Turkey`) and desktop `hosts` files.
- **Tasks & Session Queue:** Pin a target task to your active focus session and track progress by subject.
- **SM-2 Active Recall Flashcards:** Spaced-repetition decks with optional "Type answer first" recall mode and cram mode.
- **Stats & Distraction Insights:** 7-day SVG chart, subject breakdown, streak chip, top distraction leaks, manual offline session logging, and JSON backup import/export.
- **Warm Ambient Focus Audio:** Offline synthesized `Warm Brown`, `Soft Rain`, `Gentle Hush`, `Warm Pad`, and gentle felt chime via Web Audio API with soft limiter and perceptual volume curve.
- **OLED Black Glass UI:** Pure `#000000` background, pinned top glass header with streak/goal chip, bottom dock matching the header glass, hold-and-slide tab scrubbing, and tactile hold-and-slide iOS-style toggle switches with haptics.

---

## Project Structure

```text
.
├── .github/workflows/
│   └── build-apk.yml          # Automated APK build via GitHub Actions
├── android/
│   ├── AndroidManifest.xml    # Play Protect-safe manifest (no INTERNET, no AccessibilityService)
│   ├── assets/
│   │   ├── index.html         # Pre-bundled 100% offline WebView app
│   │   └── tailwindcss.min.js # Offline Tailwind runtime
│   ├── res/                   # Launcher icons, adaptive XML, strings, colors, styles
│   └── src/com/deepstudy/app/
│       ├── FocusBlockerService.java
│       └── MainActivity.java
├── scripts/
│   ├── prepare_assets.py      # Bundles web/deepstudy.html → android/assets/index.html
│   └── build_apk.sh           # Compiles, aligns, and signs DeepStudy.apk (aapt2 + d8 + apksigner)
├── web/
│   └── deepstudy.html         # Standalone browser preview version
├── icon.png
├── .gitignore
├── LICENSE
└── README.md
```

---

## Android Permissions (Privacy & Play Protect-safe)

DeepStudy has **zero `INTERNET` permission** and **no `AccessibilityService`**. All data stays strictly on your device.

| Permission | Purpose |
| --- | --- |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_SPECIAL_USE` | Keeps active study focus guard running during a session |
| `POST_NOTIFICATIONS` | Shows ongoing focus session notification |
| `PACKAGE_USAGE_STATS` | Detects foreground distraction apps during Focus mode |
| `SYSTEM_ALERT_WINDOW` | Displays the focus blocker prompt over blocked apps |
| `VIBRATE` | Subtle haptic ticks on hold-and-slide controls & timer finish |

---

## Running & Building

### 1. Browser Preview
Open `web/deepstudy.html` directly in any modern browser.

### 2. Build the Android APK Locally
Requires **JDK 11+**, **Python 3**, and **Android SDK 35** (`build-tools;35.0.0`, `platforms;android-35`).

```bash
chmod +x scripts/build_apk.sh
export ANDROID_HOME=/path/to/android-sdk
bash scripts/build_apk.sh
```

> By default `scripts/build_apk.sh` generates a local `debug.jks` keystore (gitignored) to sign `DeepStudy.apk`.
> To sign with your own release keystore so updates install in-place without losing data:
> ```bash
> KEYSTORE_PATH=/path/to/your.jks KEY_ALIAS=your-alias KEYSTORE_PASS='...' bash scripts/build_apk.sh
> ```

### 3. Build Automatically on GitHub
Push this repository to GitHub — the included [`.github/workflows/build-apk.yml`](.github/workflows/build-apk.yml) workflow automatically builds and uploads `DeepStudy.apk` as a downloadable Actions artifact.

---

## Quick Upload to GitHub

1. Create a new empty repository on [github.com/new](https://github.com/new).
2. Either drag & drop the extracted contents of `DeepStudy-GitHub-v1.5.6.zip` via **Add file → Upload files**, **or** push with Git:
   ```bash
   git init
   git add .
   git commit -m "Initial commit: DeepStudy v1.5.6"
   git branch -M main
   git remote add origin https://github.com/<your-username>/<your-repo>.git
   git push -u origin main
   ```

---

## Developer

**Karttik Mishra**
- Instagram: [@karttik_mishraa](https://www.instagram.com/karttik_mishraa)
- GitHub: [@karttikmishraa](https://github.com/karttikmishraa)

---

## License

MIT — see [LICENSE](LICENSE).
