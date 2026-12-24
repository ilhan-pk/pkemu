package com.pkemu.app

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.*
import java.io.File

/**
 * PKEmu home: game library + one-tap launchers.
 * Android games  -> launched natively (best possible perf: real Android app).
 * Windows games  -> staged into the Box64/Wine guest (WindowsGuest).
 * Built-in demos -> prove the 2D/3D engines hit the configured FPS target.
 */
class MainActivity : androidx.activity.ComponentActivity() {
    private lateinit var cfg: PerfConfig
    private lateinit var listLayout: LinearLayout
    private lateinit var statusText: TextView
    private var filter = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        cfg = PerfConfig.load(this)
        cfg.applyGameMode(this)
        setContentView(buildUi())
        requestStorageIfNeeded()
        refresh()
    }

    override fun onResume() { super.onResume(); cfg = PerfConfig.load(this); refresh() }

    private fun buildUi(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.verticalGradient(this@MainActivity)
        }
        // ---- Hero header: brand gradient, tagline, live perf chips ----
        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.gradientBg(this@MainActivity,
                intArrayOf(Ui.VIOLET, 0xFF2979FF.toInt(), Ui.CYAN), 0f)
            setPadding(dp(24f), dp(28f), dp(24f), dp(20f))
        }
        val titleRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        titleRow.addView(Ui.icon(this, R.drawable.ic_gamepad, Color.WHITE, 42f).apply {
            layoutParams = LinearLayout.LayoutParams(dp(42f), dp(42f)).apply { setMargins(0,0,dp(12f),0) }
        })
        titleRow.addView(TextView(this).apply {
            text = "PKEmu"; textSize = 36f; setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
        })
        hero.addView(titleRow)
        hero.addView(TextView(this).apply {
            text = "Android + Windows PC games - high-FPS engine"
            setTextColor(0xE6FFFFFF.toInt()); textSize = 14f
            setPadding(0, dp(4f), 0, dp(14f))
        })
        hero.addView(TextView(this).apply {
            text = "Play mobile & PC games smoothly - tuned frame pacing, " +
                "Vulkan/OpenGL, zero-bloat native core."
            setTextColor(0xCCFFFFFF.toInt()); textSize = 13f
            setPadding(0, 0, 0, dp(14f))
        })
        statusText = TextView(this).apply {
            setTextColor(Color.WHITE); textSize = 13f; typeface = Typeface.DEFAULT_BOLD
            text = statusLine()
        }
        hero.addView(statusText)
        root.addView(hero)

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16f), dp(6f), dp(16f), dp(8f))
        }
        // ---- Search pill ----
        val search = EditText(this).apply {
            hint = "Search games..."; setHintTextColor(Ui.MUTED)
            setTextColor(Color.WHITE); textSize = 15f
            setPadding(dp(18f), dp(12f), dp(18f), dp(12f))
            background = Ui.cardBg(this@MainActivity)
            setOnEditorActionListener { _, _, _ -> filter = text.toString(); refresh(); true }
        }
        Ui.tintedIcon(this, R.drawable.ic_search, Ui.MUTED, dp(20f))?.let {
            search.setCompoundDrawables(it, null, null, null); search.compoundDrawablePadding = dp(10f)
        }
        content.addView(search)
        // ---- Action row ----
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun act(label: String, colors: IntArray, iconRes: Int, block: () -> Unit) {
            val b = Ui.pillButton(this@MainActivity, label, colors, size = 12f, iconRes = iconRes)
            b.layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(4f), dp(10f), dp(4f), 0) }
            b.setOnClickListener { block() }
            row.addView(b)
        }
        act("Refresh", intArrayOf(Ui.VIOLET, 0xFF651FFF.toInt()), R.drawable.ic_refresh) { refresh() }
        act("Import", intArrayOf(0xFF2979FF.toInt(), Ui.CYAN), R.drawable.ic_download) { importFile() }
        act("Perf", intArrayOf(0xFFFF9100.toInt(), 0xFFFF4081.toInt()), R.drawable.ic_settings) {
            startActivity(Intent(this, SettingsActivity::class.java)) }
        act("Keys", intArrayOf(0xFF00C853.toInt(), 0xFF00BFA5.toInt()), R.drawable.ic_keyboard) {
            startActivity(Intent(this, KeyMappingActivity::class.java)) }
        content.addView(row)

        listLayout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this).apply { addView(listLayout) }
        content.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(content, LinearLayout.LayoutParams(-1, 0, 1f))
        // ---- Bottom status bar ----
        root.addView(TextView(this).apply {
            text = "PKEmu engine - native frame-pacer - tap for error log (Documents/PKEmu)"
            setTextColor(Ui.MUTED); textSize = 11f; gravity = Gravity.CENTER
            setPadding(0, dp(8f), 0, dp(12f))
            setOnClickListener { showErrorLog() }
        })
        return root
    }

    private fun dp(v: Float): Int = (v * resources.displayMetrics.density).toInt()

    private fun statusLine(): String {
        val cores = if (cfg.cpuCores > 0) cfg.cpuCores else NativeBridge.cpuCores()
        val rt = WindowsGuest.detect(this)
        return "Target ${cfg.targetFps} FPS • ${cfg.graphicsApi} • Res ×${cfg.resScale} • " +
            "${cfg.ramMb} MB • $cores cores • Native ${if (NativeBridge.available) "OK" else "fallback"} • " +
            "Windows runtime: ${if (rt.ready) "ready" else "not bundled"}"
    }

    private fun refresh() {
        if (!::statusText.isInitialized) return
        statusText.text = statusLine()
        listLayout.removeAllViews()
        Thread {
          try {
            val games = mutableListOf<GameEntry>()
            games += GameLibrary.builtIns()
            games += GameLibrary.scanInstalledApps(this)
                .filter { isLikelyGame(it.title) || GameLibrary.isGameApp(this, it.packageName ?: "") }
            games += GameLibrary.scanFiles(this)
            val q = filter.lowercase()
            val shown = if (q.isBlank()) games else games.filter { it.title.lowercase().contains(q) }
            runOnUiThread {
                listLayout.removeAllViews()
                val rows = shown.distinctBy { it.title + it.type }
                var idx = 0
                val builtins = rows.filter { it.type == GameType.BUILTIN_2D || it.type == GameType.BUILTIN_3D }
                val rest = rows - builtins.toSet()
                if (builtins.isNotEmpty()) {
                    listLayout.addView(Ui.sectionTitle(this, "SMOOTHNESS DEMOS - BUILT-IN ENGINES"))
                    builtins.forEach { g -> val r = gameRow(g); listLayout.addView(r); Ui.animateIn(r, idx++) }
                }
                if (rest.isNotEmpty()) {
                    listLayout.addView(Ui.sectionTitle(this, "YOUR GAME LIBRARY"))
                    rest.forEach { g -> val r = gameRow(g); listLayout.addView(r); Ui.animateIn(r, idx++) }
                }
                if (shown.isEmpty()) listLayout.addView(TextView(this).apply {
                    text = "No games found yet. Tap Import .exe/.apk or install an Android game.\n" +
                        "Windows .exe files go to Download/ or the PKEmu/games folder."
                    setTextColor(Color.WHITE); setPadding(8, 32, 8, 32)
                })
            }
          } catch (e: Throwable) { ErrorLog.log("SCAN", "Game library scan failed", e) }
        }.start()
    }
    /** Shows the Documents error log so users can report bugs with evidence. */
    private fun showErrorLog() {
        android.app.AlertDialog.Builder(this)
            .setTitle("Error log (Documents/PKEmu/pkemu-errors.log)")
            .setMessage(ErrorLog.readTail(this))
            .setPositiveButton("Clear log") { _, _ -> ErrorLog.clear(this) }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun isLikelyGame(title: String): Boolean {
        val t = title.lowercase()
        val words = listOf("game", "play", "racing", "war", "strike", "craft", "legends", "warrior")
        return words.any { t.contains(it) }
    }

    private fun gameRow(g: GameEntry): View {
        val (icon, c1, c2) = when (g.type) {
            GameType.BUILTIN_2D -> Triple(R.drawable.ic_gamepad, Ui.PINK, 0xFFFF9100.toInt())
            GameType.BUILTIN_3D -> Triple(R.drawable.ic_cube, Ui.VIOLET, 0xFF2979FF.toInt())
            GameType.WINDOWS_GAME -> Triple(R.drawable.ic_desktop, 0xFF2979FF.toInt(), Ui.CYAN)
            GameType.ANDROID_APP -> Triple(R.drawable.ic_phone, 0xFF00C853.toInt(), 0xFF00BFA5.toInt())
        }
        val sub = when (g.type) {
            GameType.WINDOWS_GAME -> "Windows PC game - %.0f MB".format(g.sizeMb)
            GameType.ANDROID_APP -> if (g.file != null) "Android APK - %.0f MB" else "Android game - tap to launch"
            else -> "Built-in PKEmu engine demo"
        }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14f), dp(14f), dp(14f), dp(14f))
            background = Ui.cardBg(this@MainActivity)
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, 0, 0, dp(10f)) }
        }
        // Gradient icon tile
        row.addView(android.widget.ImageView(this).apply {
            setImageResource(icon); setColorFilter(Color.WHITE)
            setPadding(dp(13f), dp(13f), dp(13f), dp(13f))
            background = Ui.gradientBg(this@MainActivity, intArrayOf(c1, c2), 14f)
            layoutParams = LinearLayout.LayoutParams(dp(52f), dp(52f))
        })
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        texts.layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(14f), 0, dp(8f), 0) }
        texts.addView(TextView(this).apply {
            text = g.title; setTextColor(Color.WHITE); textSize = 16f
            typeface = Typeface.DEFAULT_BOLD; maxLines = 2
        })
        texts.addView(TextView(this).apply { text = sub; setTextColor(Ui.MUTED); textSize = 12f })
        row.addView(texts)
        val play = Ui.pillButton(this, "PLAY", intArrayOf(c1, c2), size = 13f, iconRes = R.drawable.ic_play)
        play.setPadding(dp(18f), dp(12f), dp(18f), dp(12f))
        play.setOnClickListener { play(g) }
        row.addView(play)
        row.setOnClickListener { play(g) }
        Ui.pressScale(row)
        return row
    }

    private fun play(g: GameEntry) {
        when (g.type) {
            GameType.BUILTIN_2D -> startActivity(Intent(this, Demo2DActivity::class.java))
            GameType.BUILTIN_3D -> startActivity(Intent(this, Demo3DActivity::class.java))
            GameType.WINDOWS_GAME -> g.file?.let { LaunchHelper.launchWindowsGame(this, it, cfg) }
            GameType.ANDROID_APP -> {
                val pkg = g.packageName
                if (pkg != null && LaunchHelper.launchInstalled(this, pkg)) return
                g.file?.let { LaunchHelper.installApk(this, it) }
                    ?: Toast.makeText(this, "Cannot launch ${g.title}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private val importLauncher = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@registerForActivityResult
        Thread {
            try {
                val destDir = File(getExternalFilesDir(null), "games").apply { mkdirs() }
                val name = uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':')
                    ?: "game-${System.currentTimeMillis()}"
                val safe = if (name.contains('.')) name else "$name.apk"
                val dest = File(destDir, safe)
                contentResolver.openInputStream(uri)?.use { i ->
                    dest.outputStream().use { i.copyTo(it, 64 * 1024) }
                }
                runOnUiThread {
                    Toast.makeText(this, "Imported ${dest.name} — tap PLAY", Toast.LENGTH_LONG).show()
                    refresh()
                }
            } catch (e: Exception) {
                ErrorLog.log("IMPORT", "File import failed", e)
                runOnUiThread { Toast.makeText(this, "Import failed: ${e.message} (saved to Documents/PKEmu)", Toast.LENGTH_LONG).show() }
            }
        }.start()
    }

    private fun importFile() {
        importLauncher.launch(arrayOf(
            "application/vnd.android.package-archive",
            "application/x-msdownload", "application/octet-stream", "*/*"))
    }

    private fun requestStorageIfNeeded() {
        if (Build.VERSION.SDK_INT >= 30 && !android.os.Environment.isExternalStorageManager()) {
            try {
                startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:$packageName")))
            } catch (_: Throwable) { /* user can grant later in Settings */ }
        } else if (Build.VERSION.SDK_INT < 30) {
            requestPermissions(arrayOf(
                android.Manifest.permission.READ_EXTERNAL_STORAGE,
                android.Manifest.permission.WRITE_EXTERNAL_STORAGE), 1)
        }
    }
}
