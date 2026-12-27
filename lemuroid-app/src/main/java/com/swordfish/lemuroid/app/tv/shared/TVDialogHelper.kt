package com.swordfish.lemuroid.app.tv.shared

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.DialogInterface
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.text.TextUtils
import android.text.format.Formatter
import android.util.TypedValue
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.toArgb
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.resolveAppColorScheme
import com.swordfish.lemuroid.app.shared.core.CoreDownloadMessages
import com.swordfish.lemuroid.lib.core.CoreDownloadFailure
import com.swordfish.lemuroid.lib.core.MissingCoreInfo
import com.swordfish.lemuroid.lib.library.CoreID

object TVDialogHelper {
    data class Choice(
        val label: String,
        val isDestructive: Boolean = false,
        val onSelected: () -> Unit,
    )

    class ProgressDialogHandle(
        val dialog: AlertDialog,
        private val messageView: TextView,
        private val progressBar: ProgressBar,
        private val detailView: TextView,
    ) {
        fun updateMessage(message: String) {
            messageView.text = message
        }

        fun updateProgress(
            indeterminate: Boolean,
            progress: Int = 0,
            max: Int = 100,
            detail: String? = null,
        ) {
            if (progressBar.isIndeterminate != indeterminate) {
                progressBar.isIndeterminate = indeterminate
            }
            if (!indeterminate) {
                progressBar.max = max.coerceAtLeast(1)
                progressBar.progress = progress.coerceIn(0, max.coerceAtLeast(1))
            }
            if (detail.isNullOrBlank()) {
                detailView.visibility = View.GONE
            } else {
                detailView.visibility = View.VISIBLE
                detailView.text = detail
            }
        }

        fun updateNegativeButton(
            visible: Boolean,
            enabled: Boolean,
            label: String,
        ) {
            val button = dialog.getButton(DialogInterface.BUTTON_NEGATIVE) ?: return
            button.visibility = if (visible) View.VISIBLE else View.GONE
            button.isEnabled = enabled
            button.text = label
            button.alpha = if (enabled) 1f else DISABLED_ALPHA
        }
    }

    fun themedContext(activity: Activity): Context {
        return ContextThemeWrapper(activity, android.R.style.Theme_Material_Dialog_Alert)
    }

    fun showConfirmDialog(
        activity: Activity,
        title: String,
        message: String,
        positiveLabel: String,
        negativeLabel: String,
        defaultFocusPositive: Boolean = true,
        destructivePositive: Boolean = false,
        cancelable: Boolean = true,
        onConfirm: () -> Unit,
        onCancel: () -> Unit = {},
    ): AlertDialog? {
        if (activity.isFinishing || activity.isDestroyed) return null
        val ctx = themedContext(activity)
        val scheme = resolveAppColorScheme(activity)
        val dialog =
            AlertDialog.Builder(ctx)
                .setTitle(title)
                .setMessage(message)
                .setCancelable(cancelable)
                .setPositiveButton(positiveLabel) { _, _ -> onConfirm() }
                .setNegativeButton(negativeLabel) { _, _ -> onCancel() }
                .setOnCancelListener { onCancel() }
                .create()

        attachButtonStyling(
            dialog = dialog,
            context = ctx,
            scheme = scheme,
            defaultFocusButton =
                if (defaultFocusPositive) {
                    DialogInterface.BUTTON_POSITIVE
                } else {
                    DialogInterface.BUTTON_NEGATIVE
                },
            destructiveButton = if (destructivePositive) DialogInterface.BUTTON_POSITIVE else null,
        )
        dialog.show()
        return dialog
    }

    fun showMessageDialog(
        activity: Activity,
        title: String,
        message: String,
        okLabel: String = activity.getString(R.string.ok),
        onDismiss: () -> Unit = {},
    ): AlertDialog? {
        if (activity.isFinishing || activity.isDestroyed) return null
        val ctx = themedContext(activity)
        val scheme = resolveAppColorScheme(activity)
        val dialog =
            AlertDialog.Builder(ctx)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton(okLabel) { _, _ -> onDismiss() }
                .setOnCancelListener { onDismiss() }
                .create()

        attachButtonStyling(
            dialog = dialog,
            context = ctx,
            scheme = scheme,
            defaultFocusButton = DialogInterface.BUTTON_POSITIVE,
        )
        dialog.show()
        return dialog
    }

    fun showVerticalChoicesDialog(
        activity: Activity,
        title: String,
        message: String,
        note: String? = null,
        warning: String? = null,
        choices: List<Choice>,
        onCancel: () -> Unit = {},
    ): AlertDialog? {
        if (activity.isFinishing || activity.isDestroyed) return null
        val ctx = themedContext(activity)
        val scheme = resolveAppColorScheme(activity)
        val dp = { value: Int -> dpToPx(ctx, value) }

        val scrollView =
            ScrollView(ctx).apply {
                isFocusable = false
                isFocusableInTouchMode = false
            }

        val container =
            LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(24), dp(12), dp(24), dp(16))
            }

        container.addView(
            TextView(ctx).apply {
                text = message
                setTextColor(scheme.onSurface.toArgb())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            },
        )

        if (!note.isNullOrBlank()) {
            container.addView(
                TextView(ctx).apply {
                    text = note
                    setTextColor(scheme.primary.toArgb())
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    layoutParams =
                        LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                        ).apply { topMargin = dp(10) }
                },
            )
        }

        if (!warning.isNullOrBlank()) {
            container.addView(
                TextView(ctx).apply {
                    text = warning
                    setTextColor(scheme.error.toArgb())
                    setTypeface(typeface, Typeface.BOLD)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    layoutParams =
                        LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                        ).apply { topMargin = dp(10) }
                },
            )
        }

        var dialogRef: AlertDialog? = null
        val buttons = mutableListOf<Button>()

        choices.forEachIndexed { index, choice ->
            val button =
                Button(ctx).apply {
                    text = choice.label
                    isAllCaps = false
                    isFocusable = true
                    isFocusableInTouchMode = false
                    gravity = Gravity.START or Gravity.CENTER_VERTICAL
                    minHeight = dp(46)
                    setPadding(dp(16), dp(10), dp(16), dp(10))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                    background =
                        createChoiceButtonDrawable(
                            context = ctx,
                            scheme = scheme,
                            isDestructive = choice.isDestructive,
                            filledWhenUnfocused = true,
                        )
                    setTextColor(createChoiceTextColorStateList(scheme, choice.isDestructive))
                    layoutParams =
                        LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                        ).apply {
                            topMargin = if (index == 0) dp(16) else dp(8)
                        }
                    setOnClickListener {
                        dialogRef?.dismiss()
                        choice.onSelected()
                    }
                }
            buttons.add(button)
            container.addView(button)
        }

        scrollView.addView(container)

        val dialog =
            AlertDialog.Builder(ctx)
                .setTitle(title)
                .setView(scrollView)
                .setCancelable(true)
                .setOnCancelListener { onCancel() }
                .create()
        dialogRef = dialog

        dialog.setOnShowListener {
            buttons.firstOrNull()?.requestFocus()
        }
        dialog.show()
        return dialog
    }

    fun showProgressDialog(
        activity: Activity,
        title: String,
        initialMessage: String,
        cancelLabel: String,
        cancelable: Boolean,
        dismissOnCancelClick: Boolean,
        onCancelRequested: () -> Unit,
    ): ProgressDialogHandle? {
        if (activity.isFinishing || activity.isDestroyed) return null
        val ctx = themedContext(activity)
        val scheme = resolveAppColorScheme(activity)
        val dp = { value: Int -> dpToPx(ctx, value) }

        val container =
            LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(24), dp(16), dp(24), dp(8))
            }

        val messageView =
            TextView(ctx).apply {
                text = initialMessage
                setTextColor(scheme.onSurface.toArgb())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            }
        container.addView(messageView)

        val progressBar =
            ProgressBar(ctx, null, android.R.attr.progressBarStyleHorizontal).apply {
                isIndeterminate = true
                indeterminateTintList = ColorStateList.valueOf(scheme.primary.toArgb())
                progressTintList = ColorStateList.valueOf(scheme.primary.toArgb())
                layoutParams =
                    LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                    ).apply { topMargin = dp(14) }
            }
        container.addView(progressBar)

        val detailView =
            TextView(ctx).apply {
                visibility = View.GONE
                setTextColor(scheme.onSurfaceVariant.toArgb())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                layoutParams =
                    LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                    ).apply { topMargin = dp(8) }
            }
        container.addView(detailView)

        val dialog =
            AlertDialog.Builder(ctx)
                .setTitle(title)
                .setView(container)
                .setCancelable(cancelable)
                .setNegativeButton(cancelLabel, null)
                .setOnCancelListener { onCancelRequested() }
                .create()

        dialog.setOnShowListener {
            val cancelButton = dialog.getButton(DialogInterface.BUTTON_NEGATIVE)
            if (cancelButton != null) {
                styleAlertButton(cancelButton, ctx, scheme, isDestructive = false)
                cancelButton.setOnClickListener {
                    if (dismissOnCancelClick) {
                        dialog.dismiss()
                    }
                    onCancelRequested()
                }
                if (cancelButton.visibility == View.VISIBLE && cancelButton.isEnabled) {
                    cancelButton.requestFocus()
                }
            }
        }
        dialog.show()
        return ProgressDialogHandle(dialog, messageView, progressBar, detailView)
    }

    fun showRomFolderAllFilesRequiredDialog(
        activity: Activity,
        onGrantPermission: () -> Unit,
        onCancel: () -> Unit = {},
    ): AlertDialog? {
        return showConfirmDialog(
            activity = activity,
            title = activity.getString(R.string.home_all_files_title),
            message = activity.getString(R.string.tv_rom_folder_all_files_required_message),
            positiveLabel = activity.getString(R.string.data_folder_grant_permission),
            negativeLabel = activity.getString(R.string.cancel),
            defaultFocusPositive = true,
            onConfirm = onGrantPermission,
            onCancel = onCancel,
        )
    }

    fun showAllFilesAccessUnavailableDialog(
        activity: Activity,
        internalRomsPath: String,
        onDismiss: () -> Unit = {},
    ): AlertDialog? {
        val adbCommand = TVHelper.buildAllFilesAdbCommand(activity)
        val message =
            activity.getString(
                R.string.tv_all_files_unavailable_message,
                internalRomsPath,
                adbCommand,
            )
        return showMessageDialog(
            activity = activity,
            title = activity.getString(R.string.tv_all_files_unavailable_title),
            message = message,
            onDismiss = onDismiss,
        )
    }

    fun showMissingCoresDialog(
        activity: Activity,
        missingCores: List<MissingCoreInfo>,
        manifestError: String?,
        initialSelectedCoreNames: Set<String> = missingCores.map { it.coreID.coreName }.toSet(),
        onSelectionChanged: (Set<String>) -> Unit = {},
        onDownload: (selected: List<CoreID>, unselected: List<CoreID>) -> Unit,
        onLater: () -> Unit,
        onRetryManifest: () -> Unit,
    ): AlertDialog? {
        if (activity.isFinishing || activity.isDestroyed || missingCores.isEmpty()) return null
        val ctx = themedContext(activity)
        val scheme = resolveAppColorScheme(activity)
        val dp = { value: Int -> dpToPx(ctx, value) }

        val validNames = missingCores.map { it.coreID.coreName }.toSet()
        val selectedCoreNames = initialSelectedCoreNames.intersect(validNames).toMutableSet()
        val hasAnyKnownSize = missingCores.any { it.downloadSizeBytes > 0L }

        val root =
            LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(20), dp(10), dp(20), dp(8))
            }

        root.addView(
            TextView(ctx).apply {
                text = activity.getString(R.string.missing_cores_dialog_message)
                setTextColor(scheme.onSurfaceVariant.toArgb())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            },
        )

        var selectedCountView: TextView? = null
        var toggleAllButton: Button? = null
        val rowCheckBoxes = LinkedHashMap<String, CheckBox>()
        var dialogRef: AlertDialog? = null

        val totalView =
            TextView(ctx).apply {
                setTextColor(scheme.onSurface.toArgb())
                setTypeface(typeface, Typeface.BOLD)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                visibility = View.GONE
                layoutParams =
                    LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                    ).apply { topMargin = dp(10) }
            }

        fun updateSelectionUi() {
            val selectedInfos = missingCores.filter { it.coreID.coreName in selectedCoreNames }
            val allSelected = selectedInfos.size == missingCores.size
            selectedCountView?.text =
                activity.getString(
                    R.string.missing_cores_dialog_selected_count,
                    selectedInfos.size,
                    missingCores.size,
                )
            toggleAllButton?.text =
                activity.getString(
                    if (allSelected) {
                        R.string.missing_cores_dialog_clear
                    } else {
                        R.string.missing_cores_dialog_select_all
                    },
                )
            val totalBytes = selectedInfos.sumOf { it.downloadSizeBytes }
            if (hasAnyKnownSize && totalBytes > 0L) {
                totalView.visibility = View.VISIBLE
                totalView.text =
                    "${activity.getString(R.string.missing_cores_dialog_total_label)}: " +
                    Formatter.formatShortFileSize(activity, totalBytes)
            } else {
                totalView.visibility = View.GONE
            }
            dialogRef?.getButton(DialogInterface.BUTTON_POSITIVE)?.let { downloadBtn ->
                val enabled = selectedInfos.isNotEmpty()
                downloadBtn.isEnabled = enabled
                downloadBtn.alpha = if (enabled) 1f else DISABLED_ALPHA
            }
            onSelectionChanged(selectedCoreNames.toSet())
        }

        if (missingCores.size > 1) {
            val headerRow =
                LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    layoutParams =
                        LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                        ).apply { topMargin = dp(10) }
                }

            selectedCountView =
                TextView(ctx).apply {
                    setTextColor(scheme.onSurfaceVariant.toArgb())
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    layoutParams =
                        LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
            headerRow.addView(selectedCountView)

            toggleAllButton =
                Button(ctx).apply {
                    isAllCaps = false
                    isFocusable = true
                    isFocusableInTouchMode = false
                    minHeight = dp(38)
                    setPadding(dp(12), dp(6), dp(12), dp(6))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    background =
                        createChoiceButtonDrawable(
                            context = ctx,
                            scheme = scheme,
                            isDestructive = false,
                            filledWhenUnfocused = true,
                        )
                    setTextColor(createChoiceTextColorStateList(scheme, isDestructive = false))
                    setOnClickListener {
                        if (selectedCoreNames.size == missingCores.size) {
                            selectedCoreNames.clear()
                        } else {
                            selectedCoreNames.addAll(validNames)
                        }
                        rowCheckBoxes.forEach { (coreName, box) ->
                            box.isChecked = coreName in selectedCoreNames
                        }
                        updateSelectionUi()
                    }
                }
            headerRow.addView(toggleAllButton)
            root.addView(headerRow)
        }

        val maxListHeight = (ctx.resources.displayMetrics.heightPixels * 0.42f).toInt().coerceAtLeast(dp(140))
        val scrollView =
            object : ScrollView(ctx) {
                override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                    val constrainedHeightSpec = MeasureSpec.makeMeasureSpec(maxListHeight, MeasureSpec.AT_MOST)
                    super.onMeasure(widthMeasureSpec, constrainedHeightSpec)
                }
            }.apply {
                isFocusable = false
                isFocusableInTouchMode = false
                layoutParams =
                    LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                    ).apply { topMargin = dp(10) }
            }

        val listContainer =
            LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
            }

        missingCores.forEachIndexed { index, info ->
            val coreName = info.coreID.coreName
            val systemsLabel = info.systems.joinToString(", ") { activity.getString(it.titleResId) }
            val sizeLabel =
                if (info.downloadSizeBytes > 0L) {
                    Formatter.formatShortFileSize(activity, info.downloadSizeBytes)
                } else {
                    null
                }

            val checkBox =
                CheckBox(ctx).apply {
                    isChecked = coreName in selectedCoreNames
                    isFocusable = false
                    isFocusableInTouchMode = false
                    isClickable = false
                    buttonTintList = ColorStateList.valueOf(scheme.primary.toArgb())
                }
            rowCheckBoxes[coreName] = checkBox

            val titleView =
                TextView(ctx).apply {
                    text = info.displayName
                    setTextColor(scheme.onSurface.toArgb())
                    setTypeface(typeface, Typeface.BOLD)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                }

            val subtitleView =
                TextView(ctx).apply {
                    text = systemsLabel
                    setTextColor(scheme.onSurfaceVariant.toArgb())
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    visibility = if (systemsLabel.isNotBlank()) View.VISIBLE else View.GONE
                }

            val sizeView =
                if (sizeLabel != null) {
                    TextView(ctx).apply {
                        text = sizeLabel
                        setTextColor(scheme.onSurfaceVariant.toArgb())
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                        setPadding(dp(8), 0, 0, 0)
                    }
                } else {
                    null
                }

            val textColumn =
                LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams =
                        LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                            marginStart = dp(8)
                        }
                    addView(titleView)
                    addView(subtitleView)
                }

            val row =
                LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    isFocusable = true
                    isFocusableInTouchMode = false
                    isClickable = true
                    minimumHeight = dp(48)
                    setPadding(dp(10), dp(8), dp(12), dp(8))
                    background =
                        createChoiceButtonDrawable(
                            context = ctx,
                            scheme = scheme,
                            isDestructive = false,
                            filledWhenUnfocused = true,
                        )
                    layoutParams =
                        LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                        ).apply {
                            if (index > 0) topMargin = dp(6)
                        }
                    addView(checkBox)
                    addView(textColumn)
                    sizeView?.let { addView(it) }

                    setOnFocusChangeListener { _, hasFocus ->
                        val primaryText =
                            if (hasFocus) scheme.onPrimary.toArgb() else scheme.onSurface.toArgb()
                        val secondaryText =
                            if (hasFocus) scheme.onPrimary.toArgb() else scheme.onSurfaceVariant.toArgb()
                        val boxColor =
                            if (hasFocus) scheme.onPrimary.toArgb() else scheme.primary.toArgb()
                        titleView.setTextColor(primaryText)
                        subtitleView.setTextColor(secondaryText)
                        sizeView?.setTextColor(secondaryText)
                        checkBox.buttonTintList = ColorStateList.valueOf(boxColor)
                    }

                    setOnClickListener {
                        if (coreName in selectedCoreNames) {
                            selectedCoreNames.remove(coreName)
                            checkBox.isChecked = false
                        } else {
                            selectedCoreNames.add(coreName)
                            checkBox.isChecked = true
                        }
                        updateSelectionUi()
                    }
                }

            listContainer.addView(row)
        }

        scrollView.addView(listContainer)
        root.addView(scrollView)

        if (!manifestError.isNullOrBlank()) {
            val errorRow =
                LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(12), dp(8), dp(8), dp(8))
                    background =
                        GradientDrawable().apply {
                            cornerRadius = dp(8).toFloat()
                            setColor(scheme.errorContainer.toArgb())
                        }
                    layoutParams =
                        LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                        ).apply { topMargin = dp(10) }
                }

            errorRow.addView(
                TextView(ctx).apply {
                    text = manifestError
                    setTextColor(scheme.onErrorContainer.toArgb())
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    layoutParams =
                        LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                            marginEnd = dp(8)
                        }
                },
            )

            errorRow.addView(
                Button(ctx).apply {
                    text = activity.getString(R.string.retry)
                    isAllCaps = false
                    isFocusable = true
                    isFocusableInTouchMode = false
                    minHeight = dp(36)
                    setPadding(dp(12), dp(6), dp(12), dp(6))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    background =
                        createChoiceButtonDrawable(
                            context = ctx,
                            scheme = scheme,
                            isDestructive = false,
                            filledWhenUnfocused = true,
                        )
                    setTextColor(createChoiceTextColorStateList(scheme, isDestructive = false))
                    setOnClickListener { onRetryManifest() }
                },
            )
            root.addView(errorRow)
        }

        root.addView(totalView)

        val dialog =
            AlertDialog.Builder(ctx)
                .setTitle(activity.getString(R.string.missing_cores_dialog_title))
                .setView(root)
                .setCancelable(false)
                .setPositiveButton(activity.getString(R.string.missing_cores_dialog_action_download), null)
                .setNegativeButton(activity.getString(R.string.missing_cores_dialog_action_later)) { _, _ ->
                    onLater()
                }
                .create()
        dialogRef = dialog
        dialog.setCanceledOnTouchOutside(false)

        dialog.setOnShowListener {
            val downloadBtn = dialog.getButton(DialogInterface.BUTTON_POSITIVE)
            val laterBtn = dialog.getButton(DialogInterface.BUTTON_NEGATIVE)
            downloadBtn?.let { styleAlertButton(it, ctx, scheme, isDestructive = false) }
            laterBtn?.let { styleAlertButton(it, ctx, scheme, isDestructive = false) }
            downloadBtn?.setOnClickListener {
                if (selectedCoreNames.isNotEmpty()) {
                    val selected =
                        missingCores
                            .filter { it.coreID.coreName in selectedCoreNames }
                            .map { it.coreID }
                    val unselected =
                        missingCores
                            .filter { it.coreID.coreName !in selectedCoreNames }
                            .map { it.coreID }
                    dialog.dismiss()
                    onDownload(selected, unselected)
                }
            }
            updateSelectionUi()
            if (downloadBtn != null && downloadBtn.isEnabled) {
                downloadBtn.requestFocus()
            } else {
                laterBtn?.requestFocus()
            }
        }

        updateSelectionUi()
        dialog.show()
        return dialog
    }

    fun showCoreDownloadFailuresDialog(
        activity: Activity,
        failures: List<CoreDownloadFailure>,
        onRetry: (List<CoreID>) -> Unit,
        onDismiss: () -> Unit,
    ): AlertDialog? {
        if (activity.isFinishing || activity.isDestroyed || failures.isEmpty()) return null
        val message =
            failures.joinToString("\n\n") { failure ->
                "${failure.coreID.coreDisplayName}\n${CoreDownloadMessages.messageForError(activity, failure.error)}"
            }
        return showConfirmDialog(
            activity = activity,
            title = activity.getString(R.string.core_download_failed_title),
            message = message,
            positiveLabel = activity.getString(R.string.retry),
            negativeLabel = activity.getString(R.string.close),
            defaultFocusPositive = true,
            onConfirm = { onRetry(failures.map { it.coreID }) },
            onCancel = onDismiss,
        )
    }

    fun openAllFilesAccessSettings(
        context: Context,
        launchIntent: (Intent) -> Unit = { context.startActivity(it) },
    ): Boolean {
        val intent =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                TVHelper.findManageAllFilesIntent(context)
            } else {
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.parse("package:${context.packageName}")
                }
            } ?: return false

        return runCatching {
            launchIntent(intent)
            true
        }.getOrDefault(false)
    }

    fun openAppDetailsSettings(
        context: Context,
        launchIntent: (Intent) -> Unit = { context.startActivity(it) },
    ) {
        val intent =
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        if (runCatching { launchIntent(intent) }.isFailure) {
            Toast.makeText(context, R.string.tv_all_files_settings_unavailable, Toast.LENGTH_LONG).show()
        }
    }

    private fun attachButtonStyling(
        dialog: AlertDialog,
        context: Context,
        scheme: ColorScheme,
        defaultFocusButton: Int,
        destructiveButton: Int? = null,
    ) {
        dialog.setOnShowListener {
            listOf(
                DialogInterface.BUTTON_POSITIVE,
                DialogInterface.BUTTON_NEGATIVE,
                DialogInterface.BUTTON_NEUTRAL,
            ).forEach { which ->
                dialog.getButton(which)?.let { button ->
                    styleAlertButton(button, context, scheme, isDestructive = which == destructiveButton)
                }
            }
            dialog.getButton(defaultFocusButton)?.requestFocus()
        }
    }

    private fun styleAlertButton(
        button: Button,
        context: Context,
        scheme: ColorScheme,
        isDestructive: Boolean,
    ) {
        val dp = { value: Int -> dpToPx(context, value) }
        button.isAllCaps = false
        button.minHeight = dp(42)
        button.setPadding(dp(16), dp(8), dp(16), dp(8))
        button.background =
            createChoiceButtonDrawable(
                context = context,
                scheme = scheme,
                isDestructive = isDestructive,
                filledWhenUnfocused = false,
            )
        button.setTextColor(createChoiceTextColorStateList(scheme, isDestructive))
    }

    private fun createChoiceButtonDrawable(
        context: Context,
        scheme: ColorScheme,
        isDestructive: Boolean,
        filledWhenUnfocused: Boolean,
    ): StateListDrawable {
        val radius = dpToPx(context, 6).toFloat()
        val strokeWidth = dpToPx(context, 2)
        val focusedFill =
            if (isDestructive) {
                scheme.errorContainer.toArgb()
            } else {
                scheme.primary.toArgb()
            }
        val strokeColor =
            if (isDestructive) {
                scheme.error.toArgb()
            } else {
                scheme.onSurface.toArgb()
            }

        val focusedDrawable =
            GradientDrawable().apply {
                cornerRadius = radius
                setColor(focusedFill)
                setStroke(strokeWidth, strokeColor)
            }

        val unfocusedDrawable =
            GradientDrawable().apply {
                cornerRadius = radius
                setColor(if (filledWhenUnfocused) scheme.surfaceVariant.toArgb() else Color.TRANSPARENT)
            }

        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), focusedDrawable)
            addState(intArrayOf(android.R.attr.state_selected), focusedDrawable)
            addState(intArrayOf(android.R.attr.state_pressed), focusedDrawable)
            addState(intArrayOf(), unfocusedDrawable)
        }
    }

    private fun createChoiceTextColorStateList(
        scheme: ColorScheme,
        isDestructive: Boolean,
    ): ColorStateList {
        val focusedTextColor =
            if (isDestructive) {
                scheme.onErrorContainer.toArgb()
            } else {
                scheme.onPrimary.toArgb()
            }
        val normalColor =
            if (isDestructive) {
                scheme.error.toArgb()
            } else {
                scheme.onSurface.toArgb()
            }
        val disabledColor = scheme.onSurface.copy(alpha = DISABLED_ALPHA).toArgb()
        return ColorStateList(
            arrayOf(
                intArrayOf(-android.R.attr.state_enabled),
                intArrayOf(android.R.attr.state_focused),
                intArrayOf(android.R.attr.state_selected),
                intArrayOf(android.R.attr.state_pressed),
                intArrayOf(),
            ),
            intArrayOf(
                disabledColor,
                focusedTextColor,
                focusedTextColor,
                focusedTextColor,
                normalColor,
            ),
        )
    }

    private fun dpToPx(context: Context, dp: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            dp.toFloat(),
            context.resources.displayMetrics,
        ).toInt()
    }

    private const val DISABLED_ALPHA = 0.38f
}
