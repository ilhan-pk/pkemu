package com.pkemu.app

/** JNI bridge to libpkemu_native.so. Falls back to pure-Kotlin timing if the
 *  native lib is absent (e.g. unsupported ABI) so the app never crashes. */
object NativeBridge {
    @Volatile var available: Boolean = false
        private set

    init {
        available = try {
            System.loadLibrary("pkemu_native"); true
        } catch (e: Throwable) {
            runCatching { ErrorLog.log("NATIVE", "libpkemu_native not loaded, using Kotlin fallback", e) }
            false
        }
    }

    @JvmStatic external fun nativeOnFrame()
    @JvmStatic external fun nativeFps(): Double
    @JvmStatic external fun nativeP99Ms(): Double
    @JvmStatic external fun nativePace(frameStartNs: Long, targetFps: Int): Long
    @JvmStatic external fun nativeCpuCores(): Int

    fun onFrame() { if (available) nativeOnFrame() }
    fun fps(): Double = if (available) nativeFps() else 0.0
    fun p99Ms(): Double = if (available) nativeP99Ms() else 0.0
    fun pace(frameStartNs: Long, targetFps: Int) {
        if (available) { nativePace(frameStartNs, targetFps); return }
        if (targetFps <= 0) return
        val deadline = frameStartNs + 1_000_000_000L / targetFps
        while (System.nanoTime() < deadline) { /* kotlin spin fallback */ }
    }
    fun cpuCores(): Int = if (available) nativeCpuCores()
        else Runtime.getRuntime().availableProcessors()
}
