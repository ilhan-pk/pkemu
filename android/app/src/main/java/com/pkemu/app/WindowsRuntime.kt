package com.pkemu.app

import android.content.Context
import android.os.Build
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

/**
 * Bundled Windows-game runtime (Wine + Box64 + DXVK), packed by GitHub
 * Actions into assets/runtime.zip and extracted on first Windows launch.
 * Launch path:  box64 (x86->ARM dynarec, ARM only)  ->  wine  ->  game.exe
 * All output is saved to Documents/PKEmu/pkemu-errors.log via ErrorLog.
 */
object WindowsRuntime {
    private const val ZIP = "runtime.zip"
    private const val MARKER = ".extracted_v1"

    fun runtimeDir(ctx: Context) = File(ctx.filesDir, "runtime")

    fun bundledZip(ctx: Context): Boolean = try {
        ctx.assets.open(ZIP).close(); true
    } catch (_: Throwable) { false }

    fun isExtracted(ctx: Context): Boolean =
        File(runtimeDir(ctx), MARKER).exists()

    /** Extract assets/runtime.zip -> files/runtime (once). Returns dir or null. */
    fun ensureExtracted(ctx: Context, onProgress: (String) -> Unit = {}): File? {
        val dir = runtimeDir(ctx)
        if (isExtracted(ctx)) return dir
        if (!bundledZip(ctx)) {
            ErrorLog.log("WINRUNTIME", "runtime.zip not bundled in this APK build")
            return null
        }
        return try {
            dir.mkdirs()
            onProgress("Extracting Wine/Box64 runtime (first launch only)...")
            var entries = 0
            ctx.assets.open(ZIP).buffered().use { input ->
                ZipInputStream(input).use { zip ->
                    var e = zip.nextEntry
                    val rootCanon = dir.canonicalPath
                    while (e != null) {
                        val out = File(dir, e.name)
                        check(out.canonicalPath.startsWith(rootCanon)) { "zip slip: ${e.name}" }
                        if (e.isDirectory) out.mkdirs()
                        else {
                            out.parentFile?.mkdirs()
                            out.outputStream().use { zip.copyTo(it, 128 * 1024) }
                            out.setExecutable(true, false)
                        }
                        if (++entries % 200 == 0) onProgress("Extracting runtime... $entries files")
                        e = zip.nextEntry
                    }
                }
            }
            File(dir, MARKER).writeText("entries=$entries abi=${Build.SUPPORTED_ABIS.firstOrNull()}")
            ErrorLog.log("WINRUNTIME", "Runtime extracted: $entries entries to ${dir.absolutePath}")
            dir
        } catch (e: Throwable) {
            ErrorLog.log("WINRUNTIME", "Runtime extraction failed", e)
            null
        }
    }

    /** Find an executable by name anywhere under [root] (depth-limited, shortest path first). */
    fun findExecutable(root: File, vararg names: String): File? {
        if (!root.exists()) return null
        val wanted = names.toSet()
        return root.walkTopDown()
            .maxDepth(5)
            .filter { it.isFile && it.name in wanted }
            .minByOrNull { it.absolutePath.length }
            ?: if (root.isDirectory) null else null
    }

    fun findBox64(ctx: Context): File? =
        findExecutable(runtimeDir(ctx), "box64", "libbox64.so")
            ?: File(ctx.applicationInfo.nativeLibraryDir, "libbox64.so").takeIf { it.exists() }

    fun findWine(ctx: Context): File? =
        findExecutable(runtimeDir(ctx), "wine", "wine64", "libwine.so")
            ?: File(ctx.applicationInfo.nativeLibraryDir, "libwine.so").takeIf { it.exists() }

    data class GuestResult(
        val started: Boolean,
        val exitCode: Int?,
        val outputTail: String,
        val command: String
    )

    /**
     * Launch [exe] through Box64/Wine. Blocking - call from a background thread.
     * Returns quickly (started=true) if the guest is still running after a grace
     * period; if it dies immediately, returns its exit code + captured output.
     */
    fun launch(
        ctx: Context, exe: File, cfg: PerfConfig,
        onProgress: (String) -> Unit = {}
    ): GuestResult {
        val staged = WindowsGuest.stageExe(ctx, exe)
        val dir = ensureExtracted(ctx, onProgress)
            ?: return GuestResult(false, null,
                "Bundled runtime extraction failed - see Documents/PKEmu/pkemu-errors.log", "")
        val wine = findWine(ctx)
            ?: return GuestResult(false, null,
                "Wine binary not found inside bundled runtime (see log)", "")
        val isX86 = Build.SUPPORTED_ABIS.firstOrNull()?.contains("x86") == true
        val box64 = if (isX86) null else findBox64(ctx)

        val cmd = mutableListOf<String>()
        if (box64 != null) cmd += box64.absolutePath
        cmd += wine.absolutePath
        cmd += staged.absolutePath
        val cmdStr = cmd.joinToString(" ")

        // Env: guest paths first, then PKEmu perf env, then runtime lib dirs.
        val libDirs = mutableListOf<String>()
        dir.walkTopDown().maxDepth(4).forEach {
            if (it.isDirectory && (it.name == "lib" || it.name == "lib64" || it.name == "wine")) {
                libDirs += it.absolutePath
            }
        }
        val env = HashMap(WindowsGuest.buildEnv(ctx, cfg, staged))
        env["LD_LIBRARY_PATH"] = (libDirs + env["LD_LIBRARY_PATH"].orEmpty())
            .filter { it.isNotBlank() }.joinToString(":")
        env["PATH"] = listOfNotNull(
            wine.parentFile?.absolutePath, box64?.parentFile?.absolutePath,
            "/system/bin", "/system/xbin").joinToString(":") + ":" + (System.getenv("PATH") ?: "")
        env["DISPLAY"] = ":0"
        env["WINEDEBUG"] = "-all,+loaddll"
        // ---- High-performance preset (Winlator-style tuning) ----
        env["BOX64_DYNAREC"] = "1"              // dynamic recompiler on
        env["BOX64_DYNAREC_BIGBLOCK"] = "1"     // bigger basic blocks = fewer exits
        env["BOX64_DYNAREC_PAUSE"] = "0"        // no pause emulation cost
        env["BOX64_DYNAREC_FASTNAN"] = "1"      // fast NaN handling
        env["BOX64_DYNAREC_FASTROUND"] = "1"    // fast rounding modes
        env["BOX64_DYNAREC_SAFEFLAGS"] = "0"    // skip expensive flag computation
        env["BOX64_DYNAREC_MANYPROT"] = "1"     // many protections (compatibility)
        env["BOX64_PREFER_MMAP32"] = "1"        // WoW64-friendly low memory map
        env["WINEESYNC"] = "1"                  // esync eventfd sync (less CPU/latency)
        env["WINESYNC"] = "1"
        env["DXVK_ASYNC"] = "1"                 // async shader compilation (no stutter hitches)
        env["DXVK_HUD"] = if (cfg.showFps) "fps" else "0"
        env["MESA_NO_ERROR"] = "1"               // skip expensive GL error checks
        env["vblank_mode"] = "0"                 // uncapped presentation in guest
        env["__GL_SYNC_TO_VBLANK"] = "0"
        env["WINE_LARGE_ADDRESS_AWARE"] = "1"    // >2GB address space for 32-bit games

        onProgress("Starting Windows game via ${wine.name}...")
        ErrorLog.log("WINE", "Launch: $cmdStr")
        val tail = ArrayDeque<String>()
        return try {
            fun startProcess(c: List<String>): Process {
                val pb = ProcessBuilder(c).redirectErrorStream(true)
                pb.directory(staged.parentFile)
                pb.environment().putAll(env)
                return pb.start()
            }
            val proc = try {
                startProcess(cmd)
            } catch (e: java.io.IOException) {
                // EACCES fallback: run via the system linker (some OEM SELinux
                // policies block direct exec of app-storage binaries even for
                // legacy-target apps). Only possible with an ARM box64 binary.
                val linker = File("/system/bin/linker64")
                if (box64 != null && linker.exists() && e.message?.contains("error=13") == true) {
                    ErrorLog.log("WINE", "Direct exec denied (EACCES), retrying via linker64")
                    startProcess(listOf(linker.absolutePath, box64.absolutePath,
                        wine.absolutePath, staged.absolutePath))
                } else throw e
            }
            val reader = Thread {
                try {
                    proc.inputStream.bufferedReader().forEachLine { line ->
                        synchronized(tail) {
                            tail.addLast(line); while (tail.size > 60) tail.removeFirst()
                        }
                        ErrorLog.log("WINE", line)
                    }
                } catch (_: Throwable) { /* stream closed on exit */ }
            }.apply { isDaemon = true; start() }
            val finished = proc.waitFor(6, TimeUnit.SECONDS)
            if (!finished) {
                reader.join(500)
                ErrorLog.log("WINE", "Guest still running after grace period (background process)")
                GuestResult(true, null, tail.joinToString("\n"), cmdStr)
            } else {
                val code = proc.exitValue()
                reader.join(1000)
                ErrorLog.log("WINE", "Guest exited early with code $code")
                GuestResult(false, code, tail.joinToString("\n"), cmdStr)
            }
        } catch (e: Throwable) {
            ErrorLog.log("WINE", "Failed to start guest process", e)
            GuestResult(false, null, "${e.javaClass.simpleName}: ${e.message}", cmdStr)
        }
    }
}
