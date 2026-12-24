package com.pkemu.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File

object LaunchHelper {

    fun launchInstalled(ctx: Context, pkg: String): Boolean {
        val intent = ctx.packageManager.getLaunchIntentForPackage(pkg) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try { ctx.startActivity(intent); true } catch (e: Throwable) {
            ErrorLog.log("LAUNCH", "Failed to launch package $pkg", e); false
        }
    }

    /** Install an .apk file the user picked/scanned, then let them tap to play. */
    fun installApk(activity: Activity, apk: File) {
        try {
            val uri = FileProvider.getUriForFile(activity, "${activity.packageName}.files", apk)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            activity.startActivity(intent)
        } catch (e: Throwable) {
            ErrorLog.log("INSTALL", "Could not open installer for ${apk.name}", e)
            Toast.makeText(activity, "Could not open installer for ${apk.name}", Toast.LENGTH_LONG).show()
        }
    }

    fun launchWindowsGame(activity: Activity, exe: File, cfg: PerfConfig) {
        val status = WindowsGuest.detect(activity)
        val staged = WindowsGuest.stageExe(activity, exe)
        if (status.ready) {
            // Runtime present: hand off to the guest process in WineGuestActivity path.
            val env = WindowsGuest.buildEnv(activity, cfg, staged)
            val intent = Intent(activity, Demo2DActivity::class.java).apply {
                putExtra("windows_exe", staged.absolutePath)
                putExtra("windows_env", env.keys.joinToString(",") { "$it=${env[it]}" })
            }
            activity.startActivity(intent)
        } else {
            android.app.AlertDialog.Builder(activity)
                .setTitle("Windows game: ${exe.name}")
                .setMessage(WindowsGuest.missingMessage(status))
                .setPositiveButton("Play built-in 2D demo") { _, _ ->
                    activity.startActivity(Intent(activity, Demo2DActivity::class.java))
                }
                .setNegativeButton("Close", null)
                .show()
        }
    }
}
