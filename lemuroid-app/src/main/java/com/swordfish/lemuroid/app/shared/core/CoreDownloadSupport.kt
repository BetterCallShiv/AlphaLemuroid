package com.swordfish.lemuroid.app.shared.core

import android.content.Context
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.lib.core.CoreDownloadError
import com.swordfish.lemuroid.lib.core.CoreDownloadException
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

object CoreDownloadMessages {
    fun messageForError(
        context: Context,
        error: CoreDownloadError,
    ): String {
        val resId =
            when (error) {
                CoreDownloadError.NO_INTERNET -> R.string.core_download_error_no_internet
                CoreDownloadError.NO_SPACE -> R.string.core_download_error_no_space
                CoreDownloadError.SERVER -> R.string.core_download_error_server
                CoreDownloadError.CHECKSUM -> R.string.core_download_error_checksum
                CoreDownloadError.INVALID_FILE -> R.string.core_download_error_invalid_file
                CoreDownloadError.NOT_FOUND -> R.string.core_download_error_not_found
                CoreDownloadError.MANIFEST -> R.string.core_download_error_manifest
            }
        return context.getString(resId)
    }

    fun errorFromThrowable(throwable: Throwable): CoreDownloadError =
        when (throwable) {
            is CoreDownloadException -> throwable.error
            is UnknownHostException,
            is ConnectException,
            is NoRouteToHostException,
            is SocketTimeoutException,
            -> CoreDownloadError.NO_INTERNET
            is IOException -> CoreDownloadError.SERVER
            else -> CoreDownloadError.MANIFEST
        }

    fun messageForThrowable(
        context: Context,
        throwable: Throwable,
    ): String = messageForError(context, errorFromThrowable(throwable))
}

object MissingCoresPrefs {
    private const val KEY_DISMISSED_DIALOG_CORES = "pref_key_dismissed_missing_cores_dialog"
    private const val KEY_DISMISSED_HOME_CARD_CORES = "pref_key_dismissed_missing_cores_home"
    private const val KEY_CORE_UPDATE_LAST_CHECK_MS = "pref_key_core_update_card_last_check_ms"
    private const val KEY_CORE_UPDATE_LAST_VERSION_CODE = "pref_key_core_update_card_last_version_code"
    private const val KEY_CORE_UPDATE_DISMISSED_RELEASE = "pref_key_core_update_card_dismissed_release"

    const val WEEKLY_CHECK_INTERVAL_MS = 7L * 24L * 60L * 60L * 1000L

    private fun prefs(context: Context) = SharedPreferencesHelper.getSharedPreferences(context.applicationContext)

    fun getDismissedDialogCores(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_DISMISSED_DIALOG_CORES, emptySet())?.toSet() ?: emptySet()

    fun addDismissedDialogCores(
        context: Context,
        coreNames: Collection<String>,
    ) {
        if (coreNames.isEmpty()) return
        val updated = getDismissedDialogCores(context) + coreNames
        prefs(context).edit().putStringSet(KEY_DISMISSED_DIALOG_CORES, updated).apply()
    }

    fun removeDismissedDialogCores(
        context: Context,
        coreNames: Collection<String>,
    ) {
        if (coreNames.isEmpty()) return
        val current = getDismissedDialogCores(context)
        val updated = current - coreNames.toSet()
        if (updated.size != current.size) {
            prefs(context).edit().putStringSet(KEY_DISMISSED_DIALOG_CORES, updated).apply()
        }
    }

    fun pruneDismissedDialogCores(
        context: Context,
        stillMissingCoreNames: Set<String>,
    ) {
        val current = getDismissedDialogCores(context)
        val updated = current.intersect(stillMissingCoreNames)
        if (updated.size != current.size) {
            prefs(context).edit().putStringSet(KEY_DISMISSED_DIALOG_CORES, updated).apply()
        }
    }

    fun getDismissedHomeCardCores(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_DISMISSED_HOME_CARD_CORES, emptySet())?.toSet() ?: emptySet()

    fun addDismissedHomeCardCores(
        context: Context,
        coreNames: Collection<String>,
    ) {
        if (coreNames.isEmpty()) return
        val updated = getDismissedHomeCardCores(context) + coreNames
        prefs(context).edit().putStringSet(KEY_DISMISSED_HOME_CARD_CORES, updated).apply()
    }

    fun removeDismissedHomeCardCores(
        context: Context,
        coreNames: Collection<String>,
    ) {
        if (coreNames.isEmpty()) return
        val current = getDismissedHomeCardCores(context)
        val updated = current - coreNames.toSet()
        if (updated.size != current.size) {
            prefs(context).edit().putStringSet(KEY_DISMISSED_HOME_CARD_CORES, updated).apply()
        }
    }

    fun pruneDismissedHomeCardCores(
        context: Context,
        stillMissingCoreNames: Set<String>,
    ) {
        val current = getDismissedHomeCardCores(context)
        val updated = current.intersect(stillMissingCoreNames)
        if (updated.size != current.size) {
            prefs(context).edit().putStringSet(KEY_DISMISSED_HOME_CARD_CORES, updated).apply()
        }
    }

    fun shouldCheckCoreUpdates(
        context: Context,
        appVersionCode: Int,
        nowMs: Long = System.currentTimeMillis(),
    ): Boolean {
        val sharedPrefs = prefs(context)
        val lastVersionCode = sharedPrefs.getInt(KEY_CORE_UPDATE_LAST_VERSION_CODE, -1)
        val lastCheckMs = sharedPrefs.getLong(KEY_CORE_UPDATE_LAST_CHECK_MS, 0L)
        return lastVersionCode != appVersionCode || (nowMs - lastCheckMs) >= WEEKLY_CHECK_INTERVAL_MS
    }

    fun recordCoreUpdateCheck(
        context: Context,
        appVersionCode: Int,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        prefs(context).edit()
            .putInt(KEY_CORE_UPDATE_LAST_VERSION_CODE, appVersionCode)
            .putLong(KEY_CORE_UPDATE_LAST_CHECK_MS, nowMs)
            .apply()
    }

    fun getDismissedCoreUpdateRelease(context: Context): String? =
        prefs(context).getString(KEY_CORE_UPDATE_DISMISSED_RELEASE, null)?.takeIf { it.isNotBlank() }

    fun dismissCoreUpdateRelease(
        context: Context,
        releaseKey: String,
    ) {
        prefs(context).edit().putString(KEY_CORE_UPDATE_DISMISSED_RELEASE, releaseKey).apply()
    }
}
