package com.shizq.bika.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File

/**
 * SharedPreferences-backed record of a verified update APK that is waiting to
 * be installed. Android 8+ kills and restarts the app when the per-app
 * "install unknown apps" permission changes, so the pending install must
 * survive process death and be resumed from MainActivity.onResume().
 */
internal object UnifiedUpdatePending {
    private const val PREFS = "unified_update_pending"
    private const val KEY_TAG = "tag"
    private const val KEY_PATH = "path"
    private const val KEY_TOTAL = "total_bytes"
    private const val KEY_AUTO = "auto_install"
    private const val KEY_AWAITING_PERMISSION = "awaiting_permission"

    data class Pending(
        val tag: String,
        val file: File,
        val totalBytes: Long,
        val autoInstall: Boolean,
        val awaitingPermission: Boolean,
    )

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun recordDownloaded(
        context: Context,
        tag: String,
        file: File,
        totalBytes: Long,
        awaitingPermission: Boolean,
    ) {
        prefs(context).edit()
            .putString(KEY_TAG, tag)
            .putString(KEY_PATH, file.absolutePath)
            .putLong(KEY_TOTAL, totalBytes)
            .putBoolean(KEY_AUTO, true)
            .putBoolean(KEY_AWAITING_PERMISSION, awaitingPermission)
            .commit()
    }

    fun markAwaitingPermission(context: Context, awaiting: Boolean) {
        prefs(context).edit().putBoolean(KEY_AWAITING_PERMISSION, awaiting).commit()
    }

    fun markAutoInstallHandled(context: Context) {
        prefs(context).edit()
            .putBoolean(KEY_AUTO, false)
            .putBoolean(KEY_AWAITING_PERMISSION, false)
            .commit()
    }

    fun read(context: Context): Pending? {
        val prefs = prefs(context)
        val tag = prefs.getString(KEY_TAG, null)?.takeIf { it.isNotBlank() } ?: return null
        val path = prefs.getString(KEY_PATH, null)?.takeIf { it.isNotBlank() } ?: return null
        return Pending(
            tag = tag,
            file = File(path),
            totalBytes = prefs.getLong(KEY_TOTAL, 0L),
            autoInstall = prefs.getBoolean(KEY_AUTO, false),
            awaitingPermission = prefs.getBoolean(KEY_AWAITING_PERMISSION, false),
        )
    }

    fun clear(context: Context) {
        prefs(context).edit().clear().commit()
    }

    /**
     * Called from MainActivity.onResume(). If a verified download was waiting
     * for the unknown-apps permission and it is now granted, launch the system
     * installer immediately. The auto flag is cleared before the installer is
     * shown so returning from a cancelled install does not loop.
     */
    fun resumePendingInstallIfAllowed(context: Context): Boolean {
        val pending = read(context) ?: return false
        if (!pending.autoInstall) return false
        if (!pending.file.exists()) {
            markAutoInstallHandled(context)
            return false
        }
        if (!canRequestInstall(context)) return false
        val launched = launchInstaller(context, pending.file)
        if (launched) markAutoInstallHandled(context)
        return launched
    }

    fun canRequestInstall(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            context.applicationContext.packageManager.canRequestPackageInstalls()

    fun launchInstaller(context: Context, file: File): Boolean = try {
        val appContext = context.applicationContext
        val uri = FileProvider.getUriForFile(
            appContext,
            "${appContext.packageName}.fileprovider",
            file,
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        appContext.startActivity(intent)
        true
    } catch (_: Exception) {
        false
    }

    fun openUnknownSourcesSettings(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        return try {
            val appContext = context.applicationContext
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${appContext.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            appContext.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }
}
