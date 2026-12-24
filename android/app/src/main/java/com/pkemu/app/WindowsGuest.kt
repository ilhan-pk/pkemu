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
        val dxvkFound: Boolean
    ) { val ready get() = box64 != null && wine != null }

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
        return RuntimeStatus(
            box64 = find(listOf("libbox64.so", "box64"), libDirs),
            wine = find(listOf("libwine.so", "wine"), libDirs),
            dxvkFound = find(listOf("libdxvk.so", "d3d11.dll"), libDirs) != null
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
        append("Windows game staged, but the translation runtime is not bundled yet.\n\n")
        if (s.box64 == null) append("- Box64 (x86->ARM translation): missing\n")
        if (s.wine == null) append("- Wine (Windows API layer): missing\n")
        if (!s.dxvkFound) append("- DXVK/VKD3D (DirectX->Vulkan): not found (OpenGL fallback will be used)\n")
        append("\nRun scripts/fetch-windows-runtime.sh (or .ps1), rebuild, and PKEmu will run this .exe directly. 2D Windows games also run via the built-in engine now.")
    }
}
