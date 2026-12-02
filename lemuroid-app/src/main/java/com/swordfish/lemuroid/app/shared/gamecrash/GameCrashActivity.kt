package com.swordfish.lemuroid.app.shared.gamecrash

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.core.view.isVisible
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.settings.bios.BiosSettingsViewModel
import com.swordfish.lemuroid.lib.bios.BiosManager
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class GameCrashActivity : Activity() {
    private val activityScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var primaryText: TextView
    private lateinit var importBiosButton: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_crash)

        val message = intent.getStringExtra(EXTRA_MESSAGE)
        val messageDetail = intent.getStringExtra(EXTRA_MESSAGE_DETAIL)
        val isMissingBios = intent.getBooleanExtra(EXTRA_IS_MISSING_BIOS, false)

        primaryText =
            findViewById<TextView>(R.id.text1).apply {
                isVisible = !message.isNullOrEmpty()
                text = message
            }

        findViewById<TextView>(R.id.text2).apply {
            isVisible = !messageDetail.isNullOrEmpty()
            text = messageDetail
        }

        importBiosButton =
            findViewById<Button>(R.id.import_bios_button).apply {
                isVisible = isMissingBios
                setOnClickListener {
                    openBiosDocumentPicker()
                }
            }
    }

    private fun openBiosDocumentPicker() {
        val pickerIntent =
            Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "*/*"
                putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            }
        runCatching {
            startActivityForResult(pickerIntent, REQUEST_IMPORT_BIOS)
        }.onFailure {
            Toast.makeText(
                this,
                R.string.settings_bios_picker_unavailable,
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?,
    ) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_IMPORT_BIOS || resultCode != RESULT_OK || data == null) return

        val uris =
            buildList<Uri> {
                data.data?.let(::add)
                data.clipData?.let { clip ->
                    for (index in 0 until clip.itemCount) {
                        clip.getItemAt(index).uri?.let(::add)
                    }
                }
            }.distinct()

        if (uris.isEmpty()) return

        importBiosButton.isEnabled = false
        activityScope.launch {
            val biosManager = BiosManager(DirectoriesManager(applicationContext))
            val imported = biosManager.importBiosFromUris(applicationContext, uris)
            importBiosButton.isEnabled = true

            val feedback = BiosSettingsViewModel.formatImportMessage(this@GameCrashActivity, imported)
            Toast.makeText(this@GameCrashActivity, feedback, Toast.LENGTH_LONG).show()
            if (imported.isNotEmpty()) {
                val names = imported.joinToString(", ") { it.libretroFileName }
                primaryText.isVisible = true
                primaryText.text = getString(R.string.game_crash_import_bios_done, names)
            }
        }
    }

    override fun onDestroy() {
        activityScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_MESSAGE = "EXTRA_MESSAGE"
        private const val EXTRA_MESSAGE_DETAIL = "EXTRA_MESSAGE_DETAIL"
        private const val EXTRA_IS_MISSING_BIOS = "EXTRA_IS_MISSING_BIOS"
        private const val REQUEST_IMPORT_BIOS = 2001

        fun launch(
            activity: Activity,
            message: String,
            messageDetail: String?,
            isMissingBios: Boolean = false,
        ) {
            val intent =
                Intent(activity, GameCrashActivity::class.java).apply {
                    putExtra(EXTRA_MESSAGE, message)
                    putExtra(EXTRA_MESSAGE_DETAIL, messageDetail)
                    putExtra(EXTRA_IS_MISSING_BIOS, isMissingBios)
                }
            activity.startActivity(intent)
        }
    }
}
