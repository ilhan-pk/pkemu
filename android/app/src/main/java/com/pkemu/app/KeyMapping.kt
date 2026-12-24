package com.pkemu.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Maps physical keys/gamepad buttons to touch points (x/y in 0..1 of screen). */
data class KeyMapping(
    val keyLabel: String,
    val keyCode: Int,
    val touchX: Float,
    val touchY: Float
)

object KeyMappingStore {
    private const val FILE = "keymaps.json"

    fun load(ctx: Context): MutableMap<String, MutableList<KeyMapping>> {
        val f = java.io.File(ctx.filesDir, FILE)
        if (!f.exists()) return mutableMapOf()
        val root = JSONObject(f.readText())
        val out = mutableMapOf<String, MutableList<KeyMapping>>()
        root.keys().forEach { pkg ->
            val arr = root.getJSONArray(pkg)
            val list = mutableListOf<KeyMapping>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list += KeyMapping(o.getString("label"), o.getInt("code"),
                    o.getDouble("x").toFloat(), o.getDouble("y").toFloat())
            }
            out[pkg] = list
        }
        return out
    }

    fun save(ctx: Context, map: Map<String, List<KeyMapping>>) {
        val root = JSONObject()
        map.forEach { (pkg, list) ->
            val arr = JSONArray()
            list.forEach { m ->
                arr.put(JSONObject().put("label", m.keyLabel).put("code", m.keyCode)
                    .put("x", m.touchX.toDouble()).put("y", m.touchY.toDouble()))
            }
            root.put(pkg, arr)
        }
        java.io.File(ctx.filesDir, FILE).writeText(root.toString(2))
    }

    val defaults = listOf(
        KeyMapping("W", 19, 0.18f, 0.72f), KeyMapping("A", 20, 0.10f, 0.80f),
        KeyMapping("S", 21, 0.18f, 0.88f), KeyMapping("D", 22, 0.26f, 0.80f),
        KeyMapping("SPACE (Jump)", 62, 0.88f, 0.82f),
        KeyMapping("BUTTON_A / Fire", 96, 0.80f, 0.74f),
        KeyMapping("BUTTON_B", 97, 0.72f, 0.82f)
    )
}
