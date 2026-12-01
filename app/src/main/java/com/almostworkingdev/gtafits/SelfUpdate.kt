package com.almostworkingdev.gtafits

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.widget.Toast
import androidx.core.content.IntentCompat
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Downloads a release APK into the app's private cache and installs it with PackageInstaller.
 * Android only accepts it if it is signed with the same key, so a tampered download is rejected.
 */
object SelfUpdate {
    private const val EXTRA_BACKGROUND = "background"

    fun dir(context: Context) = File(context.cacheDir, "updates").apply { mkdirs() }

    /** Deletes downloads for versions already installed. */
    fun cleanUp(context: Context) {
        dir(context).listFiles()?.forEach { if (Updates.isStaleApk(it.name, BuildConfig.VERSION_CODE)) it.delete() }
    }

    /** Returns the downloaded file, reusing a finished earlier download. Null on any failure. */
    fun download(context: Context, release: Updates.Release): File? {
        val url = release.apkUrl ?: return null
        val file = File(dir(context), Updates.apkName(release.tag))
        if (file.length() > 0) return file
        val tmp = File(dir(context), file.name + ".tmp")
        return try {
            val c = URL(url).openConnection() as HttpURLConnection // GitHub redirects https to https; followed
            c.connectTimeout = 15_000
            c.readTimeout = 60_000
            try {
                if (c.responseCode != 200) return null
                c.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
            } finally {
                c.disconnect()
            }
            if (tmp.renameTo(file)) file else null
        } catch (e: Exception) {
            null
        } finally {
            tmp.delete()
        }
    }

    /**
     * Starts the install. On Android 12+ it needs no prompt once "install apps" is allowed for GTA Fits.
     * From the background, a prompt can't be shown, so the update waits for the next open instead.
     */
    fun install(context: Context, apk: File, background: Boolean): Boolean = try {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            if (Build.VERSION.SDK_INT >= 31) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
        }
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            apk.inputStream().use { input ->
                session.openWrite("app.apk", 0, apk.length()).use { out ->
                    input.copyTo(out)
                    session.fsync(out)
                }
            }
            val result = Intent(context, InstallReceiver::class.java).putExtra(EXTRA_BACKGROUND, background)
            // Mutable: the system adds the install status to this intent.
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            session.commit(PendingIntent.getBroadcast(context, id, result, flags).intentSender)
        }
        true
    } catch (e: Exception) {
        false
    }

    class InstallReceiver : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val background = intent.getBooleanExtra(EXTRA_BACKGROUND, false)
            when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
                PackageInstaller.STATUS_PENDING_USER_ACTION -> if (!background) {
                    // First time: Android asks to allow installs from GTA Fits, then confirms.
                    IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)?.let {
                        context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }
                PackageInstaller.STATUS_SUCCESS -> Unit // the app is replaced; leftovers are cleaned on next open
                else -> if (!background) {
                    val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()
                    Toast.makeText(context, "Update failed. $msg".trim(), Toast.LENGTH_LONG).show()
                }
            }
        }
    }
}
