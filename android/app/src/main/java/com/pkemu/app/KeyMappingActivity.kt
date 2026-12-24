package com.pkemu.app

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.widget.*

/** Keyboard/gamepad -> touch key-mapping editor (per-game, stored as JSON). */
class KeyMappingActivity : Activity() {
    private var selectedPkg = "default"
    private lateinit var listLayout: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setBackgroundDarker()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF0B1020.toInt()); setPadding(32, 32, 32, 32)
        }
        root.addView(TextView(this).apply {
            text = "Keyboard / Gamepad Mapping"; textSize = 24f; setTextColor(Color.WHITE)
        })
        root.addView(TextView(this).apply {
            text = "Physical keys are sent as touches at the mapped screen position.\n" +
                "Edit the JSON in files/keymaps.json for pixel-perfect placement per game."
            setTextColor(0xFF9FB4FF.toInt()); textSize = 14f; setPadding(0, 8, 0, 16)
        })
        val pkgInput = EditText(this).apply {
            hint = "Game package (e.g. com.example.game) or 'default'"
            setHintTextColor(Color.GRAY); setTextColor(Color.WHITE); setText(selectedPkg)
        }
        root.addView(pkgInput)
        listLayout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(listLayout)
        root.addView(Button(this).apply {
            text = "SAVE MAPPINGS"; textSize = 16f
            setOnClickListener {
                val map = KeyMappingStore.load(this@KeyMappingActivity)
                val current = mutableListOf<KeyMapping>()
                for (i in 0 until listLayout.childCount) {
                    val row = listLayout.getChildAt(i) as LinearLayout
                    val labelView = row.getChildAt(0) as TextView
                    val xView = (row.getChildAt(1) as EditText)
                    val yView = (row.getChildAt(2) as EditText)
                    val def = KeyMappingStore.defaults.firstOrNull { it.keyLabel == labelView.tag }
                        ?: KeyMapping(labelView.tag.toString(), 0, 0.5f, 0.5f)
                    current += def.copy(
                        touchX = xView.text.toString().toFloatOrNull() ?: def.touchX,
                        touchY = yView.text.toString().toFloatOrNull() ?: def.touchY)
                }
                map[pkgInput.text.toString().ifBlank { "default" }] = current
                KeyMappingStore.save(this@KeyMappingActivity, map)
                Toast.makeText(this@KeyMappingActivity, "Saved", Toast.LENGTH_SHORT).show()
            }
        })
        root.addView(Button(this).apply {
            text = "RESET TO DEFAULTS"; 
            setOnClickListener { rebuild(KeyMappingStore.defaults) }
        })
        rebuild(KeyMappingStore.defaults)
        setContentView(ScrollView(this).apply { addView(root) })
    }

    private fun setBackgroundDarker() { /* theme handled in manifest */ }

    private fun rebuild(mappings: List<KeyMapping>) {
        listLayout.removeAllViews()
        mappings.forEach { m ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(TextView(this).apply {
                text = m.keyLabel; tag = m.keyLabel
                setTextColor(Color.WHITE); textSize = 15f
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
            })
            row.addView(EditText(this).apply {
                setText(m.touchX.toString()); setTextColor(Color.WHITE)
                hint = "X 0..1"; layoutParams = LinearLayout.LayoutParams(0, -2, 0.6f)
            })
            row.addView(EditText(this).apply {
                setText(m.touchY.toString()); setTextColor(Color.WHITE)
                hint = "Y 0..1"; layoutParams = LinearLayout.LayoutParams(0, -2, 0.6f)
            })
            listLayout.addView(row)
        }
    }
}
