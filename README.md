# PKEmu Android + Windows PC Games, Smooth & Beautiful

**Play Android games and Windows PC games with a high-performance engine and a polished game-launcher GUI.**

> Honest note up front: no emulator can promise literally "zero lag for every game on every device" 
> smoothness depends on your hardware, the game, and its resolution/FPS settings. PKEmu removes the
> *emulator-caused* lag: hardware-accelerated rendering, vsync-aligned frame pacing, a native C++
> frame limiter, Game Mode hints, and sensible defaults. Lower the resolution scale in Settings for
> heavy 3D games and it stays smooth.

## Beautiful GUI
- Deep-space navy theme with violet cyan brand gradient hero header
- Live performance chips (FPS target Vulkan cores RAM native engine status)
- Glass game cards with per-type gradient icon tiles ( 2D 3D Windows Android)
- Gradient PLAY pills with ripple + press-bounce, staggered card entrance animations
- Search pill, colour-coded action row (Refresh / Import / Perf / Keys), section headers
- In-game FPS overlay: green 55 FPS, amber 30, red below with ms frame-time readout

## High performance (Android app)
| Technique | Why it's fast |
|---|---|
| Native C++ core (`cpp/native.cpp`, `-O3 -ffast-math`) | FPS ring-buffer + 99th-percentile frame time + hybrid sleep/spin frame pacer (sub-ms accuracy, no busy-wait battery drain) |
| Choreographer frame pacing | Draws land inside the vsync window no bunching, no stutter |
| Actual Android apps launched natively | Zero translation overhead for Android games runs *as* Android |
| Android 12+ Game Mode | System raises clocks / prioritises PKEmu (`GAME_MODE_PERFORMANCE`) |
| Resolution scale 0.5 2.0 , FPS cap 30 240/unlimited | Trade sharpness for speed on weak GPUs |
| Framework-only UI (no heavy UI kit) | Small APK, fast cold start, low memory |
| Built-in 2D (SurfaceView) + 3D (OpenGL ES) engines | Prove the pipeline hits your target FPS before trusting it with big games |

## Windows PC games
`.exe` files are scanned from `Download/`, `Games/`, `PKEmu/` and PKEmu's own import folder, then run
through the standard, proven translation stack (the same approach Winlator uses):
**Box64** (x86 ARM dynarec) **Wine** (Win32 API) **DXVK/VKD3D** (DirectX Vulkan).

Those binaries are large and separately licensed, so they are fetched, not committed:
```bash
scripts/fetch-windows-runtime.sh # Linux/macOS
scripts/fetch-windows-runtime.ps1 # Windows
# copy libbox64.so / libwine.so / libdxvk.so into android/app/src/main/jniLibs/<abi>/
# or into /sdcard/Android/data/com.pkemu.app/files/runtime/ (no rebuild needed)
```
Until a runtime is present PKEmu stages your `.exe`, builds the full guest environment
(`WINEPREFIX`, `BOX64_DYNAREC=1`, `DXVK_HUD`, ) and tells you exactly what is missing 
it never silently fails. Lightweight 2D Windows games also run via the built-in engine path.

## PKEmu for PC (desktop launcher)
`desktop/` a beautiful dark-gradient Swing app (zero dependencies, one fat jar):
- **Android games on PC**: launches the official Android Emulator with `-accel on -gpu host`,
 your chosen cores/RAM/FPS, installs APKs via `adb`, lists AVDs.
- **Windows games**: one-click `.exe` launch (native on Windows, Wine on Linux/macOS).
- **Performance panel**: FPS / cores / RAM sliders wired straight into the emulator command.

## Key mapping
Keyboard/gamepad touch editor (`KeyMappingActivity`, stored per-game as JSON in
`files/keymaps.json`): WASD sticks, Space jump, gamepad buttons positions in screen fractions.

## Build

**Android APK (GitHub Actions `pkemu.apk` artifact on every push, Release on `v*` tags):**
```bash
cd android && ./gradlew assembleDebug assembleRelease # needs JDK 17 + Android SDK 34 + NDK 26 + CMake 3.22
```
CI (`.github/workflows/build.yml`) builds arm64-v8a + x86_64 debug & release APKs and the desktop jar.

**Desktop jar:**
```bash
cd desktop && ../android/gradlew shadowJar # -> desktop/build/libs/*fat*.jar (java -jar )
```

## Layout
```
android/ PKEmu Android app (Kotlin + native C++ frame-pacer) -> APK
desktop/ PKEmu for PC launcher (Java/Swing, fat jar)
scripts/ Windows-runtime fetchers (Box64/Wine/DXVK placement)
.github/ GitHub Actions: APK + desktop builds, releases on tags
```

## Permissions
Storage (scan/import games), install-packages (install imported APKs), overlay (FPS HUD),
manage-external-storage (find `.exe`/`.apk` folders on Android 11+).

## Error reporting (automatic, Documents folder)
Any error or crash in PKEmu is saved automatically - with timestamp, device info and full stack trace - to:
- Android: `Documents/PKEmu/pkemu-errors.log` (public Documents folder; fallbacks in app files)
- PC desktop: `~/Documents/PKEmu/pkemu-errors.log`

On Android the logger is installed at process start (`PKEmuApp` + uncaught-exception handler), catches
launch / install / import / scan / native-load failures, and can be viewed or cleared from
Settings > VIEW ERROR LOG (or by tapping the bottom bar on the home screen).
