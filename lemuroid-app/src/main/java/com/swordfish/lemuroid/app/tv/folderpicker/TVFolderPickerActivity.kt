package com.swordfish.lemuroid.app.tv.folderpicker

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.leanback.app.GuidedStepSupportFragment
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.tv.shared.BaseTVActivity

class TVFolderPickerActivity : BaseTVActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (null == savedInstanceState) {
            val storageFragment = TVFolderPickerStorageFragment()
            GuidedStepSupportFragment.addAsRoot(this, storageFragment, android.R.id.content)
        }
    }

    fun pickerTitle(): String {
        return intent?.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotBlank() }
            ?: getString(R.string.tv_folder_picker_title)
    }

    fun navigateTo(
        folder: String,
        displayTitle: String? = null,
    ) {
        val folderFragment = buildFolderFragment(folder, displayTitle)
        GuidedStepSupportFragment.add(supportFragmentManager, folderFragment)
    }

    private fun buildFolderFragment(
        folder: String,
        displayTitle: String?,
    ): TVFolderPickerFolderFragment {
        val folderFragment = TVFolderPickerFolderFragment()
        folderFragment.arguments =
            Bundle().apply {
                putString(TVFolderPickerFolderFragment.EXTRA_FOLDER, folder)
                if (!displayTitle.isNullOrBlank()) {
                    putString(TVFolderPickerFolderFragment.EXTRA_DISPLAY_TITLE, displayTitle)
                }
            }
        return folderFragment
    }

    companion object {
        const val RESULT_DIRECTORY_PATH = "RESULT_DIRECTORY_PATH"
        const val EXTRA_TITLE = "EXTRA_TITLE"

        fun createIntent(
            context: Context,
            title: String? = null,
        ): Intent {
            return Intent(context, TVFolderPickerActivity::class.java).apply {
                if (!title.isNullOrBlank()) {
                    putExtra(EXTRA_TITLE, title)
                }
            }
        }
    }
}
