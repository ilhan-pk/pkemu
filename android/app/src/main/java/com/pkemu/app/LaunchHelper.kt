package com.pkemu.app

import android.app.Activity
import android.app.ProgressDialog
import android.content.Context
import android.content.Intent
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
            Toast.makeText(activity, "Could not open installer for ${apk.name} (saved to Documents/PKEmu)", Toast.LENGTH_LONG).show()
        }
    }

    /**
     * Run a Windows .exe through the bundled runtime (Box64 -> Wine -> DXVK).
     * First launch extracts assets/runtime.zip (Wine/Box64 packed by GitHub
     * Actions). Guest output + any failure are saved to
     * Documents/PKEmu/pkemu-errors.log and shown in the result dialog.
     */
    fun launchWindowsGame(activity: Activity, exe: File, cfg: PerfConfig) {
        val staged = WindowsGuest.stageExe(activity, exe)
        val dialog = ProgressDialog(activity).apply {
            setMessage("Preparing Windows runtime...")
            setCancelable(true)
            show()
        }
        Thread {
            val result = try {
                WindowsRuntime.launch(activity, staged, cfg) { msg ->
                    activity.runOnUiThread { if (dialog.isShowing) dialog.setMessage(msg) }
                }
            } catch (e: Throwable) {
                ErrorLog.log("WINE", "Windows launch crashed for ${exe.name}", e)
                WindowsRuntime.GuestResult(false, null, "${e.javaClass.simpleName}: ${e.message}", "")
            }
            activity.runOnUiThread {
                if (dialog.isShowing) dialog.dismiss()
                if (result.started) {
                    Toast.makeText(activity,
                        "Windows game started (${exe.name}) - guest running in background",
                        Toast.LENGTH_LONG).show()
                } else {
                    val tail = result.outputTail.ifBlank { "(no output captured)" }
                    android.app.AlertDialog.Builder(activity)
                        .setTitle("Windows game: ${exe.name}")
                        .setMessage(
                            "Guest exited (code ${result.exitCode}).\n\n" +
                            tail.takeLast(1500) + "\n\n" +
                            "Full log saved to Documents/PKEmu/pkemu-errors.log\n" +
                            "Command: ${result.command}")
                        .setPositiveButton("Play built-in 2D demo") { _, _ ->
                            activity.startActivity(Intent(activity, Demo2DActivity::class.java))
                        }
                        .setNegativeButton("Close", null)
                        .show()
                }
            }
        }.start()
    }
}
