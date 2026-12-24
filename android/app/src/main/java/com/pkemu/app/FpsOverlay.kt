package com.pkemu.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View

/** Lightweight FPS / frame-time HUD. Redraws ~2x/sec, negligible cost. */
class FpsOverlay(ctx: Context, private val pacer: FramePacer) : View(ctx) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; textSize = 42f; isFakeBoldText = true
        setShadowLayer(6f, 2f, 2f, Color.BLACK)
    }
    private val bg = Paint().apply { color = 0xCC101736.toInt() }
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 3f
    }
    private var lastDraw = 0L

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val now = System.currentTimeMillis()
        if (now - lastDraw < 250) { invalidate(); return }
        lastDraw = now
        val fps = pacer.bestFps()
        val ms = if (pacer.frameMs > 0) pacer.frameMs else NativeBridge.p99Ms()
        paint.color = when { fps >= 55 -> Ui.GREEN; fps >= 30 -> Ui.AMBER; else -> Color.RED }
        val text = "%.0f FPS  %.1f ms".format(fps, ms)
        val w = paint.measureText(text) + 36f
        canvas.drawRoundRect(16f, 16f, 16f + w, 84f, 20f, 20f, bg)
        edge.color = paint.color
        canvas.drawRoundRect(16f, 16f, 16f + w, 84f, 20f, 20f, edge)
        canvas.drawText(text, 34f, 66f, paint)
        invalidate()
    }
}
