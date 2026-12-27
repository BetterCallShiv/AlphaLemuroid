package com.swordfish.lemuroid.app.tv.shared

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import com.swordfish.lemuroid.lib.storage.local.ExternalStorageHelper

object TVHelper {
    fun isSAFSupported(context: Context): Boolean {
        val packageManager = context.packageManager

        val isStandardHardware =
            listOf(
                !packageManager.hasSystemFeature("android.hardware.type.television"),
                !packageManager.hasSystemFeature("android.hardware.type.watch"),
                !packageManager.hasSystemFeature("android.hardware.type.automotive"),
            ).all { it }

        val isNotLegacyStorage =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !Environment.isExternalStorageLegacy()

        return isStandardHardware || isNotLegacyStorage
    }

    fun isTV(context: Context): Boolean {
        val packageManager = context.packageManager
        return packageManager.hasSystemFeature("android.hardware.type.television")
    }

    fun createOpenDocumentTreeIntent(): Intent {
        return Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            addFlags(Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
            addFlags(Intent.FLAG_GRANT_PREFIX_URI_PERMISSION)
            putExtra(Intent.EXTRA_LOCAL_ONLY, true)
        }
    }

    fun isStubSystemPackage(packageName: String?): Boolean {
        if (packageName.isNullOrBlank()) return true
        return packageName.contains("frameworkpackagestubs", ignoreCase = true) ||
            packageName.endsWith(".stubs", ignoreCase = true)
    }

    fun isStubDocumentsUiPackage(packageName: String?): Boolean {
        return isStubSystemPackage(packageName)
    }

    fun canLaunchSAFPicker(context: Context): Boolean {
        if (!isSAFSupported(context)) return false
        val resolved = createOpenDocumentTreeIntent().resolveActivityInfo(context.packageManager, 0)
        return resolved != null && resolved.exported && !isStubSystemPackage(resolved.packageName)
    }

    fun findManageAllFilesIntent(context: Context): Intent? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return null
        }
        val candidates =
            listOf(
                ExternalStorageHelper.createManageAllFilesIntent(context),
                ExternalStorageHelper.createManageAllFilesFallbackIntent(context),
            )
        for (intent in candidates) {
            val resolved = intent.resolveActivityInfo(context.packageManager, 0)
            if (resolved != null && resolved.exported && !isStubSystemPackage(resolved.packageName)) {
                return intent
            }
        }
        return null
    }

    fun hasManageAllFilesAccessScreen(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return true
        }
        return findManageAllFilesIntent(context) != null
    }

    fun buildAllFilesAdbCommand(context: Context): String {
        return "adb shell appops set ${context.packageName} MANAGE_EXTERNAL_STORAGE allow"
    }
}
