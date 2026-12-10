# CarTube — YouTube on Android Auto (personal use)

A sideloaded Android Auto app that plays YouTube on your car's head unit.
It registers as a **media app** (that's the only category Android Auto shows
in its launcher), and when you tap one of its entries it opens a full-screen
WebView running YouTube in a **tablet-style layout** with a tablet user agent —
touch-first (scroll, tap, swipe) and with a built-in **Brave-style ad shield**.

> ⚠️ **Important**
> - This app **cannot be published to the Play Store** — Google prohibits video
>   and browser apps on Android Auto. It is for **personal, sideloaded use only**.
> - **Only use it while parked.** Video on the car screen while driving is
>   illegal in most places and dangerous. You are responsible for using it safely.

---

## How it works

```
Android Auto ──connects──▶ CarMediaService (MediaBrowserService)
                              │  lists: Home / Subscriptions / Trending / Music / Search
                              ▼
                          PlayerActivity (full-screen WebView, tablet UA)
                              │  loads https://m.youtube.com
                              ▼
                          YouTube tablet layout (touch) → video plays fullscreen
                          + AdBlocker (network) + adshield.js (page-level)
```

## Prerequisites

1. **Android Studio** (Hedgehog or newer) — install from https://developer.android.com/studio
2. An **Android phone** running Android 6.0+ with the Android Auto app installed
3. A USB cable / wireless AA connection to your car

## Download the APK (no build needed)

The latest debug APK is committed to this repo:

**https://github.com/ranpariyabhargav/Cartube/raw/main/app/build/outputs/apk/debug/app-debug.apk**

Download it on your phone and open it (allow "install unknown apps" when prompted).

## App updates

The app checks for updates on launch: it fetches `version.json` from this repo
and, if a newer `versionCode` exists, shows an **Update available** dialog with
a button that opens the new APK download.

To release an update:
1. Bump `versionCode` / `versionName` in `app/build.gradle.kts`
2. Rebuild and commit the new APK
3. Update `version.json` in the repo root (versionCode, versionName, notes)

## Build the APK

**Option A — Android Studio:**
1. Open Android Studio → *Open* → select the `car` folder
2. Let Gradle sync finish (it will download dependencies on first sync)
3. *Build → Build Bundle(s)/APK(s) → Build APK(s)*
4. The APK lands in `app/build/outputs/apk/debug/app-debug.apk`

**Option B — Command line:**
```bash
cd car
./gradlew assembleDebug        # Windows: gradlew.bat assembleDebug
# Output: app/build/outputs/apk/debug/app-debug.apk
```

## Install on your phone

```bash
adb install app/build/outputs/apk/debug/app-debug.apk
```
(or copy the APK to the phone and open it, allowing "install unknown apps")

## Enable Android Auto developer mode (required for sideloaded apps)

1. Open the **Android Auto** app on your phone
2. Tap the **settings gear icon ~10 times** until developer mode is enabled
3. In the now-visible **⋮ (three-dot) menu → Developer settings**:
   - Enable **Unknown sources** ← this is what allows non-Play-Store apps
   - (Optional) Enable **Video while driving** if your unit supports it —
     otherwise video only plays while parked
4. Connect to your car; **CarTube** should now appear in the AA app launcher
5. Tap any entry (Home, Subscriptions, Trending…) — YouTube opens in the
   tablet-style layout with touch support and ad blocking enabled

## First-run tips

- Sign in to YouTube inside the WebView once (tap the account icon —
  signing in on the tablet layout works like in a normal browser)
- The UI is touch-first: scroll, tap and swipe like on a tablet
- If playback is choppy, lower the stream quality in the video settings

## Troubleshooting

| Problem | Fix |
|---|---|
| CarTube doesn't appear in AA launcher | Re-check "Unknown sources" in AA developer settings, then force-stop the Android Auto app |
| "App not installed" | Enable "Install unknown apps" for your browser/file manager |
| Black screen in car | Some head units block video while driving — test while parked |
| Sign-in loop | Clear the app from Recents, reopen, and sign in again via the account icon |
| Video doesn't play | Confirm internet in the car (phone hotspot) and try lowering quality |

## Project structure

```
car/
├── app/src/main/
│   ├── java/com/cartube/app/
│   │   ├── CarMediaService.kt   ← media service: makes the app visible in AA
│   │   ├── PlayerActivity.kt    ← full-screen WebView + YouTube (tablet layout, ad shield)
│   │   └── MainActivity.kt      ← phone launcher (opens the player)
│   ├── res/xml/automotive_app_desc.xml  ← declares "media" app to AA
│   └── AndroidManifest.xml
├── build.gradle.kts / settings.gradle.kts
└── README.md
```

## Legal note

This project embeds YouTube's own web interface. It does not download,
scrape, or modify YouTube content. Use of YouTube remains subject to
YouTube's Terms of Service. This app is not affiliated with Google or YouTube.
