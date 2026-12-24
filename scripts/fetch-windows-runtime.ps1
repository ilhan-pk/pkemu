# Downloads the optional Windows-game translation runtime into jniLibs (Windows).
# Box64 (x86->ARM dynarec) + Wine (Win32) + DXVK (DirectX->Vulkan) are large and
# separately licensed, so they are fetched by you, not committed to this repo.
param([string]$Abi = "arm64-v8a")
$Dest = Join-Path $PSScriptRoot "..\android\app\src\main\jniLibs\$Abi"
New-Item -ItemType Directory -Force -Path $Dest | Out-Null
Write-Host "Target: $Dest"
Write-Host "Place: libbox64.so, libwine.so, libdxvk.so (optional) — see fetch-windows-runtime.sh for sources."
Write-Host "Then rebuild: cd android; .\gradlew.bat assembleDebug"
Write-Host "Or drop them at runtime\ in the app files dir without rebuilding."
