# Third-party runtime bundled by CI (not committed to git)

The GitHub Actions workflow (`Bundle Windows-game runtime` step) downloads the
official Winlator 11.3 release APK and unpacks its runtime archives into
`android/app/src/main/assets/runtime.zip` inside the PKEmu APK:

- **Wine** (winehq.org) - LGPL-2.1 - Windows API layer
- **Box64** (github.com/ptitSeb/box64) - MIT - x86_64 -> ARM64 dynarec translator
- **DXVK / VKD3D-Proton, Mesa (Turnip/Zink/VirGL)** - MIT / MIT-expat - DirectX->Vulkan and GL stacks
- **Winlator** (github.com/brunodev85/winlator) - LGPL-2.1 - packaging, container, XServer

All components are redistributed under their respective open-source licences;
full licence texts ship inside the Wine/Winlator payloads. PKEmu itself does
not include any game files - you supply your own Windows games (e.g. your
copy of Lincity-NG).

Builds without network access to that release still succeed: the step is
`continue-on-error`, and the app then falls back to reporting the missing
runtime (and saving the reason to Documents/PKEmu/pkemu-errors.log).
