package com.swordfish.lemuroid.app.tv.folderpicker

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.os.Environment
import androidx.annotation.NonNull
import androidx.leanback.app.GuidedStepSupportFragment
import androidx.leanback.widget.GuidanceStylist
import androidx.leanback.widget.GuidedAction
import com.swordfish.lemuroid.R
import java.io.File

class TVFolderPickerFolderFragment : GuidedStepSupportFragment() {
    private lateinit var directory: File

    override fun onCreate(savedInstanceState: Bundle?) {
        directory =
            File(
                arguments?.getString(EXTRA_FOLDER)
                    ?: throw IllegalArgumentException("EXTRA_FOLDER cannot be null"),
            )

        super.onCreate(savedInstanceState)
    }

    @NonNull
    override fun onCreateGuidance(savedInstanceState: Bundle?): GuidanceStylist.Guidance {
        val title = resolveDisplayTitle()
        val description = directory.absolutePath
        val breadcrumb = (activity as? TVFolderPickerActivity)?.pickerTitle()
            ?: resources.getString(R.string.tv_folder_picker_title)
        return GuidanceStylist.Guidance(title, description, breadcrumb, null)
    }

    private fun resolveDisplayTitle(): String {
        arguments?.getString(EXTRA_DISPLAY_TITLE)?.takeIf { it.isNotBlank() }?.let { return it }
        val primaryRoot =
            runCatching { Environment.getExternalStorageDirectory().canonicalPath }.getOrNull()
        val dirCanonical =
            runCatching { directory.canonicalPath }.getOrElse { directory.absolutePath }
        if (primaryRoot != null && dirCanonical == primaryRoot) {
            return resources.getString(R.string.tv_folder_storage_primary)
        }
        return directory.name.ifBlank { directory.absolutePath }
    }

    override fun onCreateButtonActions(
        actions: MutableList<GuidedAction>,
        savedInstanceState: Bundle?,
    ) {
        super.onCreateButtonActions(actions, savedInstanceState)

        addAction(
            actions,
            ACTION_CHOOSE,
            resources.getString(R.string.tv_folder_picker_action_choose),
            "",
        )

        addAction(
            actions,
            ACTION_CANCEL,
            resources.getString(R.string.tv_folder_picker_action_cancel),
            "",
        )
    }

    override fun onCreateActions(
        actions: MutableList<GuidedAction>,
        savedInstanceState: Bundle?,
    ) {
        super.onCreateActions(actions, savedInstanceState)

        directory.listFiles()
            ?.filter { it.isDirectory && !it.name.startsWith(".") }
            ?.sortedBy { it.name.lowercase() }
            ?.forEachIndexed { index, subDir ->
                addAction(actions, ACTION_NAVIGATE_BASE + index, subDir.name, subDir.absolutePath)
            }
    }

    override fun onGuidedActionClicked(action: GuidedAction) {
        when (action.id) {
            ACTION_CHOOSE -> {
                val resultIntent =
                    Intent().apply {
                        putExtra(TVFolderPickerActivity.RESULT_DIRECTORY_PATH, directory.absolutePath)
                    }

                activity?.setResult(Activity.RESULT_OK, resultIntent)
                activity?.finish()
            }
            ACTION_CANCEL -> activity?.finish()
            else -> (activity as TVFolderPickerActivity).navigateTo(action.description.toString())
        }
    }

    private fun addAction(
        actions: MutableList<GuidedAction>,
        id: Long,
        title: String,
        desc: String,
    ) {
        actions.add(
            GuidedAction.Builder(activity)
                .id(id)
                .title(title)
                .description(desc)
                .build(),
        )
    }

    companion object {
        private const val ACTION_CHOOSE = 0L
        private const val ACTION_CANCEL = 1L
        private const val ACTION_NAVIGATE_BASE = 100L

        const val EXTRA_FOLDER = "EXTRA_FOLDER"
        const val EXTRA_DISPLAY_TITLE = "EXTRA_DISPLAY_TITLE"
    }
}
