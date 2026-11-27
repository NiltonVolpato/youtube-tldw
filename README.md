# YouTube TL;DW for Android TV

Get spoiler-forward, non-clickbait Gemini summaries of YouTube videos directly from the official YouTube TV experience on Android TV / Google TV — without watching 15 minutes of filler and sponsor reads first.

![YouTube TL;DW summary screen on Android TV](screenshots/summary.png)

## What It Does

* **Long-press any video in YouTube TV** (via patched [TizenTube Cobalt](https://github.com/reisxd/TizenTubeCobalt)) and select **"Summarize (TL;DW)"** right below **Play**.
* **Ad-free + SponsorBlock included:** Inherits all of TizenTube Cobalt's features (ad-blocking, SponsorBlock, DeArrow, playback speed, native Cobalt UI).
* **OLED-friendly two-column TV UI:** Pure `#000000` black canvas, 16:9 video thumbnail + original title & channel on the left, Gemini's non-clickbait headline and lightly weighted D-pad scrollable summary on the right.
* **Streaming + Follow-up Q&A:** Streams directly from the Gemini REST API (`gemini-flash-lite-latest` default, or `gemini-4-hydrogen` / any custom model) and supports multi-turn follow-up questions via TV remote voice input or keyboard.
* **Built-in self-updates:** Both the patched TizenTube Cobalt app and the YouTube TL;DW companion app check this repository's GitHub Releases for updates.

---

## How It Works

YouTube for Android TV (`com.google.android.youtube.tv`) is a C++ Cobalt engine running `youtube.com/tv`, so rather than maintaining an 8+ GB C++ fork, this project has three lightweight parts:

```
YouTube TV (TizenTube Cobalt)
  └─ Long-press → "Summarize (TL;DW)"  [js/tldw.js]
       └─ h5vcc.tizentube.ShowAlertDialog("__TLDW__", url)
            └─ BaseStarboardBridge.showAlertDialog  [patch/ ReVanced bytecode hook]
                 └─ Android ACTION_SEND Intent → to.volpa.youtubetldw  [app/]
                      └─ Gemini REST API (streamGenerateContent)
```

1. **`patch/`** — A small [ReVanced](https://revanced.app) patch bundle (`patches-*.rvp`) that applies to prebuilt `reisxd/TizenTubeCobalt` APKs (`arm` and `arm64`):
   * Binary-patches Cobalt's hardcoded userscript URL (and 13-byte CSP allowlist slot when using a custom host) in `libchrobalt.so`.
   * Hooks `BaseStarboardBridge.showAlertDialog(title, message)` in `classes.dex` to intercept the `"__TLDW__"` sentinel and fire an explicit `ACTION_SEND` `Intent` to `to.volpa.youtubetldw`.
2. **`js/tldw.js`** — A lightweight userscript wrapper that chains upstream `@foxreis/tizentube/dist/userScript.js`, adds **"Summarize (TL;DW)"** to video long-press menus, dispatches the sentinel call to Cobalt's bridge, and redirects TizenTube's update checker to this repo's `cobalt-v*` releases.
3. **`app/`** — Native Android TV Kotlin / Jetpack Compose companion app (`to.volpa.youtubetldw`) that fetches the video thumbnail (`hq720.jpg`) + original title (YouTube oEmbed), streams Gemini's summary over SSE, handles voice/text follow-up questions, and supports in-app APK updates.

---

## Quick Start (Install on Android TV / Chromecast)

### 1. Download & Install the Two APKs

Grab the latest releases from [GitHub Releases](https://github.com/NiltonVolpato/youtube-tldw/releases):
* **YouTube TL;DW app** (`v*` release): `youtube-tldw-vX.Y.Z.apk`
* **Patched TizenTube Cobalt** (`cobalt-v*` release):
  * `cobalt-arm.apk` for 32-bit Android TV devices (e.g., **Chromecast with Google TV 4K / HD**)
  * `cobalt-arm64.apk` for 64-bit Android TV devices (e.g., NVIDIA Shield)

*(Tip: check your device's ABI with `adb shell getprop ro.product.cpu.abi`.)*

Install both via ADB:
```bash
adb install youtube-tldw-v*.apk
adb install cobalt-arm.apk   # or cobalt-arm64.apk
```
*(If you already have upstream `io.gh.reisxd.tizentube.cobalt` installed, uninstall it first due to the different signing key.)*

### 2. Configure Your Gemini API Key via ADB

Get a Gemini API key from [Google AI Studio](https://aistudio.google.com/apikey), then push it to the TV with one ADB command (protected by `android.permission.DUMP` so third-party apps cannot call it):

```bash
adb shell am broadcast -a to.volpa.youtubetldw.CONFIGURE \
  -n to.volpa.youtubetldw/.config.ConfigReceiver \
  --es api_key "YOUR_GEMINI_API_KEY"
```

Optionally set the model at the same time (or switch models anytime in the **YouTube TL;DW** TV launcher screen):
```bash
adb shell am broadcast -a to.volpa.youtubetldw.CONFIGURE \
  -n to.volpa.youtubetldw/.config.ConfigReceiver \
  --es model "gemini-flash-lite-latest"
```

### 3. Use It!

Open **TizenTube**, navigate to any public YouTube video, **long-press Select/Enter**, and choose **"Summarize (TL;DW)"**.
* Use **D-pad Up/Down** to scroll the summary.
* Press **D-pad Down** at the bottom to ask a follow-up question by **Voice** or **Keyboard**.
* Press **Back** to return straight to YouTube TV.

---

## Building from Source

### Userscript Tests (`js/`)
```bash
node --test js/tldw.test.mjs
```

### ReVanced Patch (`patch/`)

Requires JDK 25, Android SDK (`ANDROID_HOME`), and a GitHub token with `read:packages` scope to fetch ReVanced's Gradle plugin/patcher:

```bash
cd patch
TOKEN="$(gh auth token)"
GITHUB_ACTOR="<your-github-user>" GITHUB_TOKEN="$TOKEN" \
ORG_GRADLE_PROJECT_githubPackagesUsername="<your-github-user>" \
ORG_GRADLE_PROJECT_githubPackagesPassword="$TOKEN" \
  ./gradlew test build
```

Patch a `cobalt-arm.apk` (or `cobalt-arm64.apk`) with [ReVanced CLI v6+](https://github.com/ReVanced/revanced-cli/releases):
```bash
java -jar revanced-cli-6.0.0-all.jar patch \
  -p patch/patches/build/libs/patches-1.0.0.rvp -b --purge \
  -o cobalt-arm-tldw.apk \
  cobalt-arm.apk
```

If you fork this repo and host your own `js/tldw.js`, pass `-e "YouTube TL;DW" -O "Userscript URL=https://cdn.jsdelivr.net/gh/<user>/<repo>/js/tldw.js?v="` (max 69 bytes total; custom non-jsDelivr hosts must be exactly 13 bytes to fit Cobalt's `tizentube.app` CSP allowlist slot).

### Android TV App (`app/`)
```bash
cd app
./gradlew testDebugUnitTest assembleRelease
```

Signed release builds read signing credentials from either `APP_KEYSTORE_*` environment variables or a gitignored `signing/app-keystore.properties` file.

---

## Automated Releases (GitHub Actions)

* **[`.github/workflows/release-app.yml`](.github/workflows/release-app.yml):** Triggered on `v*` tags (or manual dispatch) — tests, builds, signs, and publishes `youtube-tldw-v*.apk`.
* **[`.github/workflows/release-cobalt.yml`](.github/workflows/release-cobalt.yml):** Runs daily (and via manual dispatch) — checks `reisxd/TizenTubeCobalt` for new releases, patches and signs both `arm` and `arm64` APKs with the persistent keystore, and publishes `cobalt-v*` releases picked up automatically by TizenTube's in-app updater.

---

## Credits

* **[TizenTube](https://github.com/reisxd/TizenTube) & [TizenTube Cobalt](https://github.com/reisxd/TizenTubeCobalt)** by `reisxd` — ad-blocking, SponsorBlock, DeArrow, and Cobalt Android TV runtime.
* **[ReVanced](https://github.com/ReVanced)** — Patcher & CLI powering clean, repeatable APK patching.
