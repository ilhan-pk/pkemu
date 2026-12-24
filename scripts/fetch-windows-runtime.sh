#!/usr/bin/env bash
# Downloads the optional Windows-game translation runtime into jniLibs.
# These binaries are large + separately licensed, so they are fetched, not committed.
#   Box64  : x86_64 -> ARM64/AArch64 dynamic recompiler (dynarec)
#   Wine   : Win32 API implementation (Android builds, e.g. Wine-staging / Winlator projects)
#   DXVK   : Direct3D 9/10/11 -> Vulkan   (+ VKD3D-Proton for D3D12)
set -euo pipefail
ABI="${1:-arm64-v8a}"
DEST="$(dirname "$0")/../android/app/src/main/jniLibs/$ABI"
mkdir -p "$DEST"
echo "Target: $DEST"
echo "Place these builds here (filenames PKEmu looks for):"
echo "  libbox64.so   (Box64 Android/arm64 build)"
echo "  libwine.so    (Wine Android build with builtin dlls)"
echo "  libdxvk.so    (optional, DXVK/VKD3D Vulkan layer)"
echo ""
echo "Known sources to build/download from:"
echo "  Box64 : https://github.com/ptitSeb/box64"
echo "  Wine  : https://wiki.winehq.org/Android  (or Winlator's wine builds)"
echo "  DXVK  : https://github.com/doitsujin/dxvk"
echo "After copying, rebuild:  (cd android && ./gradlew assembleDebug)"
echo "Tip: alternative without rebuilding — put runtime files in the app's"
echo "external files dir:  /sdcard/Android/data/com.pkemu.app/files/runtime/"
