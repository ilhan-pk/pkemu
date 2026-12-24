package com.pkemu.app

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import java.io.File

enum class GameType { ANDROID_APP, WINDOWS_GAME, BUILTIN_2D, BUILTIN_3D, OTHER_GAME }

data class GameEntry(
    val title: String,
    val type: GameType,
    val packageName: String? = null,
    val file: File? = null,
    val sizeMb: Double = 0.0
)

/** Scans: (1) installed launchable Android apps, (2) .apk/.exe files in storage. */
object GameLibrary {

    fun scanInstalledApps(ctx: Context): List<GameEntry> {
        val pm = ctx.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(intent, 0)
            .mapNotNull { ri ->
                val pkg = ri.activityInfo.packageName
                if (pkg == ctx.packageName) null else GameEntry(
                    title = ri.loadLabel(pm).toString(),
                    type = GameType.ANDROID_APP,
                    packageName = pkg
                )
            }.distinctBy { it.packageName }.sortedBy { it.title.lowercase() }
    }

    /** Walks common game folders (plus PKEmu's own import folder). Depth-capped, fast. */
    fun scanFiles(ctx: Context): List<GameEntry> {
        val roots = listOfNotNull(
            File(ctx.getExternalFilesDir(null), "games"),
            ctx.getExternalFilesDir(null),
            File("/sdcard/Download"),
            File("/sdcard/PKEmu"),
            File("/sdcard/Games")
        ).filter { it.exists() }
        val out = mutableListOf<GameEntry>()
        val seenPaths = HashSet<String>()
        fun walk(dir: File, depth: Int) {
            if (depth > 4) return
            dir.listFiles()?.forEach { f ->
                if (!seenPaths.add(f.absolutePath)) return@forEach
                when {
                    f.isDirectory -> walk(f, depth + 1)
                    f.extension.equals("exe", true) -> out += GameEntry(
                        f.name, GameType.WINDOWS_GAME, file = f,
                        sizeMb = f.length() / 1_048_576.0)
                    f.extension.equals("apk", true) -> out += GameEntry(
                        f.name, GameType.ANDROID_APP, file = f,
                        sizeMb = f.length() / 1_048_576.0)
                    f.extension.equals("iso", true) || f.extension.equals("cso", true) ||
                    f.extension.equals("pbp", true) -> out += GameEntry(
                        f.name, GameType.OTHER_GAME, file = f,
                        sizeMb = f.length() / 1_048_576.0)
                }
            }
        }
        roots.forEach { walk(it, 0) }
        return out.sortedBy { it.title.lowercase() }
    }

    fun builtIns() = listOf(
        GameEntry("PKEmu 2D Demo — smooth canvas engine", GameType.BUILTIN_2D),
        GameEntry("PKEmu 3D Demo — OpenGL ES cube engine", GameType.BUILTIN_3D)
    )

    fun isLaunchableApp(ctx: Context, pkg: String): Boolean =
        ctx.packageManager.getLaunchIntentForPackage(pkg) != null

    fun isGameApp(ctx: Context, pkg: String): Boolean = try {
        val ai = ctx.packageManager.getApplicationInfo(pkg, 0)
        ai.flags and ApplicationInfo.FLAG_SYSTEM == 0
    } catch (_: Throwable) { false }
}
