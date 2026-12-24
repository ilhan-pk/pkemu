package com.pkemu.app

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.widget.*

class SettingsActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val cfg = PerfConfig.load(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF0B1020.toInt()); setPadding(32, 32, 32, 32)
        }
        fun title(t: String) = root.addView(TextView(this).apply {
            text = t; textSize = 26f; setTextColor(Color.WHITE); setPadding(0, 0, 0, 16)
        })
        fun label(t: String) = root.addView(TextView(this).apply {
            text = t; textSize = 16f; setTextColor(0xFFBFD0FF.toInt()); setPadding(0, 20, 0, 4)
        })

        title("PKEmu Performance")

        label("Target FPS (0 = unlimited / display max)")
        val fpsValues = intArrayOf(30, 60, 90, 120, 144, 240, 0)
        val fpsSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(this@SettingsActivity,
                android.R.layout.simple_spinner_dropdown_item,
                fpsValues.map { if (it == 0) "Unlimited" else "$it FPS" })
            setSelection(fpsValues.indexOf(cfg.targetFps).coerceAtLeast(0))
        }
        root.addView(fpsSpinner)

        label("Render resolution scale (lower = faster, higher = sharper)")
        val resValues = floatArrayOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
        val resSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(this@SettingsActivity,
                android.R.layout.simple_spinner_dropdown_item,
                resValues.map { "×$it" })
            setSelection(resValues.indexOfFirst { it == cfg.resScale }.coerceAtLeast(2))
        }
        root.addView(resSpinner)

        label("Graphics API")
        val apiSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(this@SettingsActivity,
                android.R.layout.simple_spinner_dropdown_item,
                listOf("Vulkan", "OpenGL ES 3.x"))
            setSelection(if (cfg.graphicsApi.startsWith("OpenGL")) 1 else 0)
        }
        root.addView(apiSpinner)

        label("CPU cores for guest (0 = auto, device has ${NativeBridge.cpuCores()})")
        val coreSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(this@SettingsActivity,
                android.R.layout.simple_spinner_dropdown_item,
                listOf("Auto", "1", "2", "4", "6", "8"))
            setSelection(listOf(0, 1, 2, 4, 6, 8).indexOf(cfg.cpuCores).coerceAtLeast(0))
        }
        root.addView(coreSpinner)

        val showFps = CheckBox(this).apply {
            text = "Show FPS overlay"; textSize = 16f; setTextColor(Color.WHITE); isChecked = cfg.showFps
        }
        val vsync = CheckBox(this).apply {
            text = "VSync frame pacing (no tearing)"; textSize = 16f; setTextColor(Color.WHITE); isChecked = cfg.vsync
        }
        val gameMode = CheckBox(this).apply {
            text = "Android Game Mode performance hints"; textSize = 16f; setTextColor(Color.WHITE); isChecked = cfg.gameMode
        }
        root.addView(showFps); root.addView(vsync); root.addView(gameMode)

        root.addView(TextView(this).apply {
            text = "Errors are saved automatically to:\nDocuments/PKEmu/pkemu-errors.log"
            setTextColor(Ui.MUTED); textSize = 12f; setPadding(0, 24, 0, 4)
        })
        root.addView(Button(this).apply {
            text = "VIEW ERROR LOG"; textSize = 14f
            setOnClickListener {
                android.app.AlertDialog.Builder(this@SettingsActivity)
                    .setTitle("Documents/PKEmu/pkemu-errors.log")
                    .setMessage(ErrorLog.readTail(this@SettingsActivity))
                    .setPositiveButton("Clear log") { _, _ -> ErrorLog.clear(this@SettingsActivity) }
                    .setNegativeButton("Close", null).show()
            }
        })
        root.addView(Button(this).apply {
            text = "SAVE SETTINGS"; textSize = 18f
            setOnClickListener {
                cfg.targetFps = fpsValues[fpsSpinner.selectedItemPosition]
                cfg.resScale = resValues[resSpinner.selectedItemPosition]
                cfg.graphicsApi = if (apiSpinner.selectedItemPosition == 1) "OpenGL ES 3.x" else "Vulkan"
                cfg.cpuCores = listOf(0, 1, 2, 4, 6, 8)[coreSpinner.selectedItemPosition]
                cfg.showFps = showFps.isChecked; cfg.vsync = vsync.isChecked
                cfg.gameMode = gameMode.isChecked
                cfg.save(this@SettingsActivity); cfg.applyGameMode(this@SettingsActivity)
                Toast.makeText(this@SettingsActivity, "Saved. Applies to next launch.", Toast.LENGTH_SHORT).show()
                finish()
            }
        })
        val scroll = ScrollView(this).apply { addView(root) }
        setContentView(scroll)
    }
}
