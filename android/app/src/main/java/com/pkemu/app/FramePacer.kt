package com.pkemu.app

import android.view.Choreographer

/**
 * High-precision frame pacer.
 * - Driven by Choreographer (vsync-aligned, no busy-wait loop burning battery).
 * - Optionally trimmed with the native hybrid sleep+spin pacer so draws land
 *   evenly inside the vsync window instead of bunching up (visible stutter).
 * - Keeps its own FPS counter as a fallback if native is unavailable.
 */
class FramePacer(private val config: PerfConfig) {
    var onFrame: ((frameTimeNs: Long) -> Unit)? = null
    var running = false
        private set
    var fps: Double = 0.0
        private set
    var frameMs: Double = 0.0
        private set

    private var frames = 0
    private var windowStart = 0L
    private var lastFrame = 0L
    private var posted = false

    private val callback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!running) return
            val start = System.nanoTime()
            onFrame?.invoke(frameTimeNanos)
            NativeBridge.onFrame()
            updateStats(frameTimeNanos)
            // Even out pacing inside the vsync window when an FPS cap is set.
            if (config.targetFps in 1..240) NativeBridge.pace(start, config.targetFps)
            if (running) Choreographer.getInstance().postFrameCallback(this)
        }
    }

    fun start() {
        if (running) return
        running = true
        windowStart = System.nanoTime(); lastFrame = windowStart; frames = 0
        Choreographer.getInstance().postFrameCallback(callback); posted = true
    }
    fun stop() {
        running = false
        if (posted) { Choreographer.getInstance().removeFrameCallback(callback); posted = false }
    }
    private fun updateStats(now: Long) {
        if (lastFrame != 0L) frameMs = (now - lastFrame) / 1e6
        lastFrame = now
        frames++
        if (windowStart == 0L) windowStart = now
        val elapsed = now - windowStart
        if (elapsed >= 500_000_000L) {
            fps = frames * 1e9 / elapsed
            frames = 0; windowStart = now
        }
    }
    /** Best available FPS: native if loaded, else Choreographer counter. */
    fun bestFps(): Double {
        val n = NativeBridge.fps()
        return if (n > 0.0) n else fps
    }
}
