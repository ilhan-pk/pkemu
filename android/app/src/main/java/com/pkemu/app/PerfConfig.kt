package com.pkemu.app

import android.content.Context
import android.os.Build

/** All PKEmu performance settings, persisted locally. Defaults favour smoothness. */
data class PerfConfig(
    var targetFps: Int = 120,          // 30 / 60 / 90 / 120 / 240 / 0=unlimited
    var resScale: Float = 1.0f,        // 0.5 .. 2.0 render resolution scale
    var graphicsApi: String = "Vulkan", // Vulkan (preferred) or OpenGL ES 3.x
    var showFps: Boolean = true,
    var vsync: Boolean = true,
    var gameMode: Boolean = true,      // Android 12+ Game Mode performance hints
    var cpuCores: Int = 0,             // 0 = auto (all cores)
    var ramMb: Int = 8192
) {
    fun save(ctx: Context) {
        ctx.getSharedPreferences("pkemu", Context.MODE_PRIVATE).edit()
            .putInt("fps", targetFps).putFloat("res", resScale)
            .putString("api", graphicsApi).putBoolean("showFps", showFps)
            .putBoolean("vsync", vsync).putBoolean("gameMode", gameMode)
            .putInt("cores", cpuCores).putInt("ram", ramMb).apply()
    }
    fun applyGameMode(activity: android.app.Activity) {
        // Android 12+ Game Mode hints via reflection (android.view.GameMode is a
        // hidden/system API - not visible to apps, hence ClassNotFound in logs).
        // Try once per process; log a single short line, never a stacktrace.
        if (!gameMode || Build.VERSION.SDK_INT < 31 || gameModeTried) return
        gameModeTried = true
        val ok = runCatching {
            val cls = listOf("android.view.GameMode", "android.app.GameMode")
                .firstNotNullOfOrNull { runCatching { Class.forName(it) }.getOrNull() }
                ?: return false
            val perf = cls.getField("GAME_MODE_PERFORMANCE").getInt(null)
            val builderCls = Class.forName(cls.name + "\u0024Builder")
            val builder = builderCls.getConstructor().newInstance()
            builderCls.getMethod("setMode", Int::class.javaPrimitiveType).invoke(builder, perf)
            builderCls.getMethod("setMaxFps", Float::class.javaPrimitiveType)
                .invoke(builder, targetFps.toFloat())
            val state = builderCls.getMethod("build").invoke(builder)
            activity.javaClass.getMethod("setGameState", Class.forName("android.view.GameState"))
                .invoke(activity, state)
            true
        }.getOrDefault(false)
        ErrorLog.log("INFO", "GameMode performance hints: " +
            if (ok) "applied" else "unavailable on this device (hidden API) - skipped")
    }
    companion object {
        @Volatile private var gameModeTried = false
        fun load(ctx: Context): PerfConfig {
            val p = ctx.getSharedPreferences("pkemu", Context.MODE_PRIVATE)
            return PerfConfig(
                targetFps = p.getInt("fps", 120),
                resScale = p.getFloat("res", 1.0f),
                graphicsApi = p.getString("api", "Vulkan") ?: "Vulkan",
                showFps = p.getBoolean("showFps", true),
                vsync = p.getBoolean("vsync", true),
                gameMode = p.getBoolean("gameMode", true),
                cpuCores = p.getInt("cores", 0),
                ramMb = p.getInt("ram", 8192)
            )
        }
    }
}
