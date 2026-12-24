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
    private var tab = "ALL"  // ALL | ANDROID | WINDOWS | DEMOS | OTHER

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        cfg = PerfConfig.load(this)
        cfg.applyGameMode(this)
        setContentView(buildUi())
        requestStorageIfNeeded()
        refresh()
    }

    override fun onResume() { super.onResume(); cfg = PerfConfig.load(this); refresh() }

    // PPSSPP-style palette (charcoal + orange accent, game-cover grid)
    private val ppsBg = 0xFF191B1F.toInt()
    private val ppsBar = 0xFF24272E.toInt()
    private val ppsCard = 0xFF262A31.toInt()
    private val ppsAccent = 0xFFFF9E2C.toInt()
    private val ppsAccent2 = 0xFFFF6F00.toInt()

    private fun buildUi(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(ppsBg)
        }
        // ---- Top toolbar (PPSSPP style): logo tile + title/path + round icon buttons ----
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(ppsBar)
            setPadding(dp(12f), dp(10f), dp(12f), dp(10f))
        }
        bar.addView(android.widget.ImageView(this).apply {
            setImageResource(R.drawable.ic_gamepad); setColorFilter(Color.WHITE)
            setPadding(dp(8f), dp(8f), dp(8f), dp(8f))
            background = Ui.gradientBg(this@MainActivity, intArrayOf(ppsAccent, ppsAccent2), 12f)
            layoutParams = LinearLayout.LayoutParams(dp(44f), dp(44f)).apply { setMargins(0, 0, dp(10f), 0) }
        })
        val titles = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        titles.layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        titles.addView(TextView(this).apply {
            text = "PKEmu"; textSize = 20f; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD
        })
        statusText = TextView(this).apply {
            setTextColor(Ui.MUTED); textSize = 11f; maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
            text = statusLine()
        }
        titles.addView(statusText)
        bar.addView(titles)
        fun roundBtn(iconRes: Int, desc: String, block: () -> Unit) {
            val b = android.widget.ImageView(this).apply {
                contentDescription = desc
                setImageResource(iconRes); setColorFilter(Color.WHITE)
                setPadding(dp(10f), dp(10f), dp(10f), dp(10f))
                background = Ui.gradientBg(this@MainActivity, intArrayOf(0xFF363B45.toInt(), 0xFF363B45.toInt()), 999f)
                layoutParams = LinearLayout.LayoutParams(dp(42f), dp(42f)).apply { setMargins(dp(4f), 0, 0, 0) }
                setOnClickListener { block() }
                Ui.pressScale(this)
            }
            bar.addView(b)
        }
        roundBtn(R.drawable.ic_refresh, "Refresh") { refresh() }
        roundBtn(R.drawable.ic_download, "Import game file") { importFile() }
        roundBtn(R.drawable.ic_keyboard, "Key mapping") { startActivity(Intent(this, KeyMappingActivity::class.java)) }
        roundBtn(R.drawable.ic_settings, "Performance settings") { startActivity(Intent(this, SettingsActivity::class.java)) }
        root.addView(bar)

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12f), dp(10f), dp(12f), dp(6f))
        }
        // ---- Search pill ----
        val search = EditText(this).apply {
            hint = "Search games..."; setHintTextColor(Ui.MUTED)
            setTextColor(Color.WHITE); textSize = 14f
            setPadding(dp(16f), dp(11f), dp(16f), dp(11f))
            background = Ui.gradientBg(this@MainActivity, intArrayOf(ppsBar, ppsBar), 999f)
            setOnEditorActionListener { _, _, _ -> filter = text.toString(); refresh(); true }
        }
        Ui.tintedIcon(this, R.drawable.ic_search, Ui.MUTED, dp(18f))?.let {
            search.setCompoundDrawables(it, null, null, null); search.compoundDrawablePadding = dp(10f)
        }
        content.addView(search)

        // ---- Filter tabs (All / Android / Windows / Demos / Disc) ----
        val tabs = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        tabs.layoutParams = LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, dp(10f), 0, dp(10f)) }
        buildTabs(tabs)
        content.addView(tabs)

        listLayout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this).apply { addView(listLayout) }
        content.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(content, LinearLayout.LayoutParams(-1, 0, 1f))

        // ---- Bottom status bar (tap = error log in Documents/PKEmu) ----
        root.addView(TextView(this).apply {
            text = "PKEmu engine - tap to view error log (Documents/PKEmu/pkemu-errors.log)"
            setTextColor(Ui.MUTED); textSize = 11f; gravity = Gravity.CENTER
            setBackgroundColor(ppsBar)
            setPadding(0, dp(9f), 0, dp(11f))
            setOnClickListener { showErrorLog() }
        })
        return root
    }

    private fun buildTabs(tabs: LinearLayout) {
        tabs.removeAllViews()
        val defs = listOf(
            "ALL" to "All Games", "ANDROID" to "Android", "WINDOWS" to "Windows",
            "DEMOS" to "Demos", "OTHER" to "Disc ISO")
        defs.forEach { (key, label) ->
            val selected = tab == key
            val chip = Ui.pillButton(this, label,
                if (selected) intArrayOf(ppsAccent, ppsAccent2) else intArrayOf(0xFF363B45.toInt(), 0xFF363B45.toInt()),
                textColor = if (selected) Color.WHITE else Ui.MUTED, size = 12f)
            chip.layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(4f), 0, dp(4f), 0) }
            chip.setOnClickListener { tab = key; buildTabs(tabs); refresh() }
            tabs.addView(chip)
        }
    }

    private fun dp(v: Float): Int = (v * resources.displayMetrics.density).toInt()

    private fun statusLine(): String {
        val cores = if (cfg.cpuCores > 0) cfg.cpuCores else NativeBridge.cpuCores()
        val rt = WindowsGuest.detect(this)
        return "Target ${cfg.targetFps} FPS • ${cfg.graphicsApi} • Res ×${cfg.resScale} • " +
            "${cfg.ramMb} MB • $cores cores • Native ${if (NativeBridge.available) "OK" else "fallback"} • " +
            "Windows: ${if (rt.ready) "ready" else if (rt.bundled) "bundled" else "no runtime"}"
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
                    .filter { g ->
                        when (tab) {
                            "ANDROID" -> g.type == GameType.ANDROID_APP
                            "WINDOWS" -> g.type == GameType.WINDOWS_GAME
                            "DEMOS" -> g.type == GameType.BUILTIN_2D || g.type == GameType.BUILTIN_3D
                            "OTHER" -> g.type == GameType.OTHER_GAME
                            else -> true
                        }
                    }
                // PPSSPP-style cover grid: 3 tiles per row
                rows.chunked(3).forEachIndexed { rowIdx, chunk ->
                    val line = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                    chunk.forEachIndexed { colIdx, g ->
                        val tile = gameTile(g)
                        line.addView(tile)
                        Ui.animateIn(tile, rowIdx * 3 + colIdx)
                    }
                    repeat(3 - chunk.size) {
                        line.addView(View(this), LinearLayout.LayoutParams(0, -2, 1f))
                    }
                    listLayout.addView(line)
                }
                if (rows.isEmpty()) listLayout.addView(TextView(this).apply {
                    text = "No games in this tab yet.\nTap Import (top bar) to add a .exe Windows game or an .apk.\nWindows .exe files also auto-appear from Download/ and Games/."
                    setTextColor(Ui.MUTED); textSize = 14f; gravity = Gravity.CENTER
                    setPadding(dp(16f), dp(40f), dp(16f), dp(40f))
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

    /** PPSSPP-style cover tile: gradient cover + icon + badge, title below. */
    private fun gameTile(g: GameEntry): View {
        val (icon, c1, c2, badge) = when (g.type) {
            GameType.BUILTIN_2D -> listOf(R.drawable.ic_gamepad, Ui.PINK, 0xFFFF9100.toInt(), "2D DEMO")
            GameType.BUILTIN_3D -> listOf(R.drawable.ic_cube, Ui.VIOLET, 0xFF2979FF.toInt(), "3D DEMO")
            GameType.WINDOWS_GAME -> listOf(R.drawable.ic_desktop, 0xFF2979FF.toInt(), Ui.CYAN, "WINDOWS")
            GameType.ANDROID_APP -> listOf(R.drawable.ic_phone, 0xFF00C853.toInt(), 0xFF00BFA5.toInt(), "ANDROID")
            GameType.OTHER_GAME -> listOf(R.drawable.ic_disc, 0xFF8E24AA.toInt(), 0xFF5E35B1.toInt(), "DISC ISO")
        }
        val tile = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(5f), dp(5f), dp(5f), dp(5f)) }
        }
        // Cover area
        val cover = FrameLayout(this).apply {
            background = Ui.gradientBg(this@MainActivity, intArrayOf(c1 as Int, c2 as Int), 16f)
            layoutParams = LinearLayout.LayoutParams(-1, dp(94f))
        }
        cover.addView(android.widget.ImageView(this).apply {
            setImageResource(icon as Int); setColorFilter(Color.WHITE)
            setPadding(dp(22f), dp(22f), dp(22f), dp(22f))
            layoutParams = FrameLayout.LayoutParams(dp(88f), dp(88f), Gravity.CENTER)
        })
        cover.addView(TextView(this).apply {
            text = badge as String; textSize = 9f; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(8f), dp(3f), dp(8f), dp(3f))
            background = Ui.gradientBg(this@MainActivity, intArrayOf(0x99000000.toInt(), 0x99000000.toInt()), 999f)
            layoutParams = FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.START).apply { setMargins(dp(8f), dp(8f), 0, 0) }
        })
        tile.addView(cover)
        tile.addView(TextView(this).apply {
            text = g.title; setTextColor(Color.WHITE); textSize = 13f
            typeface = Typeface.DEFAULT_BOLD; maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(dp(4f), dp(8f), dp(4f), 0)
        })
        val sub = when (g.type) {
            GameType.WINDOWS_GAME -> "Windows PC game" + if (g.sizeMb > 0) " - %.0f MB".format(g.sizeMb) else ""
            GameType.ANDROID_APP -> if (g.file != null) "APK file - %.0f MB".format(g.sizeMb) else "Installed app"
            GameType.OTHER_GAME -> "Disc image - %.0f MB".format(g.sizeMb)
            else -> "Built-in engine demo"
        }
        tile.addView(TextView(this).apply {
            text = sub; setTextColor(Ui.MUTED); textSize = 10f; maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(dp(4f), dp(2f), dp(4f), dp(6f))
        })
        tile.setOnClickListener { play(g) }
        Ui.pressScale(tile)
        return tile
    }

    private fun play(g: GameEntry) {
        when (g.type) {
            GameType.BUILTIN_2D -> startActivity(Intent(this, Demo2DActivity::class.java))
            GameType.BUILTIN_3D -> startActivity(Intent(this, Demo3DActivity::class.java))
            GameType.WINDOWS_GAME -> g.file?.let { LaunchHelper.launchWindowsGame(this, it, cfg) }
            GameType.OTHER_GAME -> {
                ErrorLog.log("ISO", "Disc image tapped (no disc core bundled): ${g.file?.absolutePath}")
                android.app.AlertDialog.Builder(this)
                    .setTitle(g.title)
                    .setMessage("Disc image detected. PSP/PS1/PS2 disc cores are not bundled in PKEmu yet - " +
                        "this file is listed so you can find it in one place. Details saved to Documents/PKEmu/pkemu-errors.log")
                    .setPositiveButton("Close", null).show()
            }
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
