package com.pkemu.app

import android.app.Activity
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Bundle
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.widget.FrameLayout
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Built-in 2D engine demo: SurfaceView + Choreographer frame pacing.
 * Proves the exact pipeline real games use: vsync-locked draw loop,
 * native FPS counting, input latency kept to one frame.
 * Dodge the red blocks, collect the gold ones. Drag to move.
 */
class Demo2DActivity : Activity() {
    private lateinit var pacer: FramePacer
    private lateinit var surface: SurfaceView
    private var playerX = 0.5f; private var playerY = 0.85f
    private var touchX: Float? = null; private var touchY: Float? = null
    private var score = 0; private var lives = 3
    private data class Block(var x: Float, var y: Float, var vy: Float, val gold: Boolean)
    private val blocks = mutableListOf<Block>()
    private var lastSpawn = 0L
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val cfg = PerfConfig.load(this); cfg.applyGameMode(this)
        pacer = FramePacer(cfg)
        surface = SurfaceView(this).apply {
            holder.addCallback(object : SurfaceHolder.Callback {
                override fun surfaceCreated(h: SurfaceHolder) { pacer.start() }
                override fun surfaceChanged(h: SurfaceHolder, f: Int, w: Int, ht: Int) {}
                override fun surfaceDestroyed(h: SurfaceHolder) { pacer.stop() }
            })
        }
        val root = FrameLayout(this)
        root.addView(surface)
        if (cfg.showFps) root.addView(FpsOverlay(this, pacer))
        setContentView(root)

        pacer.onFrame = { drawFrame() }
        surface.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                    touchX = e.x / surface.width.coerceAtLeast(1)
                    touchY = e.y / surface.height.coerceAtLeast(1)
                }
                MotionEvent.ACTION_UP -> { touchX = null; touchY = null }
            }
            true
        }
    }

    override fun onResume() { super.onResume(); pacer.start() }
    override fun onPause() { pacer.stop(); super.onPause() }

    private fun drawFrame() {
        val w = surface.width; val h = surface.height
        if (w == 0 || h == 0) return
        val now = System.currentTimeMillis()
        if (now - lastSpawn > 450) {
            lastSpawn = now
            blocks += Block(Random.nextFloat(), -0.05f, 0.004f + Random.nextFloat() * 0.003f,
                gold = Random.nextFloat() < 0.3f)
        }
        if (touchX != null) { playerX += ((touchX!! - playerX) * 0.35f); playerY += ((touchY!! + 0.12f - playerY) * 0.35f) }
        playerX = playerX.coerceIn(0.03f, 0.97f); playerY = playerY.coerceIn(0.05f, 0.97f)

        val canvas: Canvas = surface.holder.lockCanvas() ?: return
        try {
            canvas.drawColor(0xFF0B1020.toInt())
            // starfield-ish grid for motion reference
            paint.color = 0xFF1B2A4D.toInt()
            for (gx in 0..maxOf(1, w / 120)) canvas.drawLine(gx * 120f, 0f, gx * 120f, h.toFloat(), paint)
            for (gy in 0..maxOf(1, h / 120)) canvas.drawLine(0f, gy * 120f, w.toFloat(), gy * 120f, paint)

            val it = blocks.iterator()
            while (it.hasNext()) {
                val b = it.next(); b.y += b.vy
                val bx = b.x * w; val by = b.y * h; val s = 46f
                paint.color = if (b.gold) Color.YELLOW else Color.RED
                canvas.drawRoundRect(bx - s / 2, by - s / 2, bx + s / 2, by + s / 2, 10f, 10f, paint)
                val dx = bx - playerX * w; val dy = by - playerY * h
                if (sqrt((dx * dx + dy * dy).toDouble()) < 60) {
                    if (b.gold) score += 10 else lives--
                    it.remove()
                } else if (b.y > 1.05f) it.remove()
            }
            paint.color = Color.CYAN
            canvas.drawCircle(playerX * w, playerY * h, 34f, paint)
            paint.color = Color.WHITE; paint.textSize = 44f; paint.isFakeBoldText = true
            canvas.drawText("Score $score   Lives $lives", 28f, 70f, paint)
            if (lives <= 0) {
                paint.textSize = 64f
                canvas.drawText("GAME OVER — tap Back", 28f, h / 2f, paint)
            }
        } finally { surface.holder.unlockCanvasAndPost(canvas) }
    }
}
