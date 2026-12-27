package com.swordfish.lemuroid.app.tv.folderpicker

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import com.swordfish.lemuroid.app.shared.ImmersiveActivity
import com.swordfish.lemuroid.app.shared.settings.StorageFrameworkPickerLauncher
import java.io.File

class TVFolderPickerLauncher : ImmersiveActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (savedInstanceState == null) {
            startActivityForResult(
                TVFolderPickerActivity.createIntent(this),
                REQUEST_CODE_PICK_FOLDER,
            )
        }
    }

    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        resultData: Intent?,
    ) {
        super.onActivityResult(requestCode, resultCode, resultData)

        if (requestCode == REQUEST_CODE_PICK_FOLDER && resultCode == Activity.RESULT_OK) {
            val newPath = resultData?.getStringExtra(TVFolderPickerActivity.RESULT_DIRECTORY_PATH)
            if (!newPath.isNullOrBlank()) {
                val resolvedDir = runCatching { File(newPath).canonicalFile }.getOrElse { File(newPath) }
                val folderUri = Uri.fromFile(resolvedDir).toString()
                StorageFrameworkPickerLauncher.addFolder(this, folderUri)
            }
        }
        finish()
    }

    companion object {
        private const val REQUEST_CODE_PICK_FOLDER = 1

        fun pickFolder(context: Context) {
            context.startActivity(Intent(context, TVFolderPickerLauncher::class.java))
        }
    }
}
