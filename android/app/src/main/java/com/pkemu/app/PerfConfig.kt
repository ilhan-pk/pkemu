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
        // Android 12+ Game Mode (GAME_MODE_PERFORMANCE + max FPS). The
        // android.view.GameMode/GameState classes are not in the public SDK
        // stub, so use reflection: compiles everywhere, no-ops safely on
        // devices/OEMs without Game Mode support. Never crash a game over this.
        if (!gameMode || Build.VERSION.SDK_INT < 31) return
        try {
            val gameModeCls = Class.forName("android.view.GameMode")
            val perfMode = gameModeCls.getField("GAME_MODE_PERFORMANCE").getInt(null)
            val stateBuilderCls = Class.forName("android.view.GameState\u0024Builder")
            val builder = stateBuilderCls.getConstructor().newInstance()
            stateBuilderCls.getMethod("setMode", Int::class.javaPrimitiveType).invoke(builder, perfMode)
            stateBuilderCls.getMethod("setMaxFps", Float::class.javaPrimitiveType)
                .invoke(builder, targetFps.toFloat())
            val state = stateBuilderCls.getMethod("build").invoke(builder)
            activity.javaClass.getMethod("setGameState", Class.forName("android.view.GameState"))
                .invoke(activity, state)
        } catch (e: Throwable) {
            runCatching { ErrorLog.log("GAMEMODE", "Game Mode hints unavailable on this device", e) }
        }
    }
    companion object {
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
