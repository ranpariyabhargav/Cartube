# CarTube — YouTube on Android Auto (personal use)

A sideloaded Android Auto app that plays YouTube on your car's head unit.
It registers as a **media app** (that's the only category Android Auto shows
in its launcher), and when you tap one of its entries it opens a full-screen
WebView running YouTube's **TV interface** (`youtube.com/tv`), which is built
for D-pad / rotary / touch navigation — ideal for car screens.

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
                          PlayerActivity (full-screen WebView)
                              │  loads https://www.youtube.com/tv
                              ▼
                          YouTube TV UI (D-pad friendly) → video plays fullscreen
```

## Prerequisites

1. **Android Studio** (Hedgehog or newer) — install from https://developer.android.com/studio
2. An **Android phone** running Android 6.0+ with the Android Auto app installed
3. A USB cable / wireless AA connection to your car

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
5. Tap any entry (Home, Subscriptions, Trending…) — the YouTube TV UI opens

## First-run tips

- Sign in to YouTube inside the WebView once (use the TV code flow at
  `youtube.com/activate` shown by the TV UI — easier than typing a password)
- Use the head unit's rotary knob / touch to navigate; the TV UI is designed for it
- If playback is choppy, lower the stream quality in the video settings

## Troubleshooting

| Problem | Fix |
|---|---|
| CarTube doesn't appear in AA launcher | Re-check "Unknown sources" in AA developer settings, then force-stop the Android Auto app |
| "App not installed" | Enable "Install unknown apps" for your browser/file manager |
| Black screen in car | Some head units block video while driving — test while parked |
| Sign-in loop | Use the TV code (`youtube.com/activate`) instead of typing credentials |
| Video doesn't play | Confirm internet in the car (phone hotspot) and try lowering quality |

## Project structure

```
car/
├── app/src/main/
│   ├── java/com/cartube/app/
│   │   ├── CarMediaService.kt   ← media service: makes the app visible in AA
│   │   ├── PlayerActivity.kt    ← full-screen WebView + YouTube TV UI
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
