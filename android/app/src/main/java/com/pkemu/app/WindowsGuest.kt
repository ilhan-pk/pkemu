package com.pkemu.app

import android.content.Context
import android.os.Build
import java.io.File

/**
 * Windows-game support on Android/PC-emulators, Winlator-style:
 *   .exe  ->  Box64 (x86_64 Linux binary translation on ARM)
 *         ->  Wine (Win32 API)  ->  DXVK/VKD3D (DirectX -> Vulkan)
 *
 * The translation binaries are large + separately licensed, so they are NOT
 * bundled in this repo. Drop them in and PKEmu uses them automatically:
 *   app/src/main/jniLibs/<abi>/libbox64.so, libwine.so  (see scripts/fetch-windows-runtime.sh)
 * or place a runtime folder at  <app files>/runtime/{box64,wine}
 * Until then this class is honest: it stages the .exe into the PKEmu sandbox,
 * builds the exact launch environment, and reports precisely what is missing.
 */
object WindowsGuest {

    data class RuntimeStatus(
        val box64: File?, val wine: File?,
        val dxvkFound: Boolean,
        val bundled: Boolean = false,
        val extracted: Boolean = false
    ) {
        val ready: Boolean get() {
            val x86 = Build.SUPPORTED_ABIS.firstOrNull()?.contains("x86") == true
            return wine != null && (box64 != null || x86)
        }
    }

    fun detect(ctx: Context): RuntimeStatus {
        fun find(names: List<String>, dirs: List<File>): File? {
            for (d in dirs) for (n in names) {
                val f = File(d, n); if (f.exists()) return f
            }
            return null
        }
        val abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a"
        val libDirs = listOf(
            File(ctx.applicationInfo.nativeLibraryDir),
            File(ctx.filesDir, "runtime/box64"),
            File(ctx.filesDir, "runtime/wine"),
            File(ctx.getExternalFilesDir(null), "runtime")
        )
        val exBox = WindowsRuntime.findBox64(ctx)
        val exWine = WindowsRuntime.findWine(ctx)
        return RuntimeStatus(
            box64 = exBox ?: find(listOf("libbox64.so", "box64"), libDirs),
            wine = exWine ?: find(listOf("libwine.so", "wine"), libDirs),
            dxvkFound = find(listOf("libdxvk.so", "d3d11.dll"), libDirs) != null ||
                File(ctx.filesDir, "runtime").walkTopDown().maxDepth(4)
                    .any { it.isFile && (it.name.contains("dxvk", true) || it.name == "d3d11.dll") },
            bundled = WindowsRuntime.bundledZip(ctx),
            extracted = WindowsRuntime.isExtracted(ctx)
        )
    }

    /** Environment PKEmu exports to the guest (Box64 + Wine + DXVK). */
    fun buildEnv(ctx: Context, cfg: PerfConfig, exe: File): Map<String, String> {
        val prefix = File(ctx.filesDir, "wineprefix").apply { mkdirs() }
        val sandboxExe = stageExe(ctx, exe)
        return mapOf(
            "WINEPREFIX" to prefix.absolutePath,
            "WINEARCH" to "win64",
            "BOX64_LOG" to "0",
            "BOX64_DYNAREC" to "1",            // dynamic recompiler = big speed win
            "BOX64_DYNAREC_MANYPROT" to "1",
            "DXVK_HUD" to if (cfg.showFps) "fps" else "0",
            "VKD3D_DISABLE_EXTENSIONS" to "",
            "MESA_GL_VERSION_OVERRIDE" to "4.5",
            "PKEMU_RES_SCALE" to cfg.resScale.toString(),
            "PKEMU_TARGET_FPS" to cfg.targetFps.toString(),
            "PKEMU_EXE" to sandboxExe.absolutePath
        )
    }

    fun stageExe(ctx: Context, exe: File): File {
        val dir = File(ctx.filesDir, "win-games").apply { mkdirs() }
        val dest = File(dir, exe.name)
        if (exe.absolutePath != dest.absolutePath && (!dest.exists() || dest.length() != exe.length())) {
            exe.inputStream().use { input -> dest.outputStream().use { input.copyTo(it, 64 * 1024) } }
        }
        return dest
    }

    fun missingMessage(s: RuntimeStatus): String = buildString {
        if (s.bundled) {
            append("The Wine/Box64 runtime IS bundled in this APK (GitHub Actions build).\n")
            append("Tap PLAY again - first launch extracts the runtime (takes a minute), ")
            append("then the game starts. If it still fails, the exact reason and full")
            append(" output were saved to Documents/PKEmu/pkemu-errors.log\n")
        } else {
            append("Windows game staged, but this APK build has no bundled runtime.\n\n")
            append("Use the latest GitHub Actions build (it bundles Wine/Box64/DXVK automatically), or run scripts/fetch-windows-runtime.sh and rebuild.\n")
        }
        if (s.box64 == null) append("- Box64 (x86->ARM translation): not extracted/installed yet\n")
        if (s.wine == null) append("- Wine (Windows API layer): not extracted/installed yet\n")
        if (!s.dxvkFound) append("- DXVK/VKD3D (DirectX->Vulkan): not found (OpenGL/WineD3D fallback will be used)\n")
    }
}
