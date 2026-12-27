package com.swordfish.lemuroid.app.tv.settings

import android.app.Activity
import android.app.AlertDialog
import android.text.format.Formatter
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.settings.general.SettingsViewModel
import com.swordfish.lemuroid.app.tv.shared.TVDialogHelper
import com.swordfish.lemuroid.app.tv.shared.TVHelper
import com.swordfish.lemuroid.lib.storage.DataFolderMigrationManager

class TVDataFolderDialogController {
    data class Callbacks(
        val onGrantAllFilesAccess: () -> Unit,
        val onDismissAllFilesDialog: () -> Unit,
        val onConfirmMove: (DataFolderMigrationManager.ConflictResolution) -> Unit,
        val onConfirmUnreachableSwitch: () -> Unit,
        val onCancelPendingMigration: () -> Unit,
        val onCancelRunningMigration: () -> Unit,
        val onDismissError: () -> Unit,
    )

    private enum class DialogKind {
        NONE,
        ALL_FILES,
        INSPECTING,
        PLAN,
        UNREACHABLE,
        MIGRATING,
        ERROR,
    }

    private var activeKind: DialogKind = DialogKind.NONE
    private var activeKey: Any? = null
    private var activeDialog: AlertDialog? = null
    private var progressHandle: TVDialogHelper.ProgressDialogHandle? = null

    fun render(
        activity: Activity,
        uiState: SettingsViewModel.DataFolderUiState,
        internalRomsPath: String,
        callbacks: Callbacks,
    ) {
        if (activity.isFinishing || activity.isDestroyed) {
            dismiss()
            return
        }

        when {
            uiState.isMigrating -> renderMigrating(activity, uiState, callbacks)
            uiState.isInspecting -> renderInspecting(activity, uiState, callbacks)
            uiState.pendingPlan != null -> renderPlan(activity, uiState.pendingPlan, callbacks)
            uiState.pendingUnreachableSwitch != null ->
                renderUnreachable(activity, uiState.pendingUnreachableSwitch, callbacks)
            uiState.showAllFilesRequiredDialog ->
                renderAllFilesRequired(activity, internalRomsPath, callbacks)
            uiState.errorMessage != null -> renderError(activity, uiState.errorMessage, callbacks)
            else -> dismiss()
        }
    }

    fun dismiss() {
        activeDialog?.let { dialog ->
            runCatching {
                if (dialog.isShowing) {
                    dialog.dismiss()
                }
            }
        }
        activeDialog = null
        progressHandle = null
        activeKind = DialogKind.NONE
        activeKey = null
    }

    private fun renderMigrating(
        activity: Activity,
        uiState: SettingsViewModel.DataFolderUiState,
        callbacks: Callbacks,
    ) {
        val progress = uiState.migrationProgress
        val phase = progress?.phase
        val canCancelPhase =
            phase == null ||
                phase == DataFolderMigrationManager.MigrationPhase.PREPARING ||
                phase == DataFolderMigrationManager.MigrationPhase.COPYING ||
                phase == DataFolderMigrationManager.MigrationPhase.VERIFYING
        val isShowingCancelling =
            phase == DataFolderMigrationManager.MigrationPhase.CANCELLING ||
                (uiState.isCancellingMigration && canCancelPhase)

        val phaseLabel =
            when {
                isShowingCancelling ->
                    activity.getString(R.string.data_folder_phase_cancelling)
                phase == DataFolderMigrationManager.MigrationPhase.PREPARING || phase == null ->
                    activity.getString(R.string.data_folder_phase_preparing)
                phase == DataFolderMigrationManager.MigrationPhase.COPYING ->
                    activity.getString(
                        R.string.data_folder_phase_copying,
                        (progress.processedFiles + 1).coerceAtMost(progress.totalFiles.coerceAtLeast(1)),
                        progress.totalFiles.coerceAtLeast(1),
                        progress.currentFileName,
                    )
                phase == DataFolderMigrationManager.MigrationPhase.VERIFYING ->
                    activity.getString(R.string.data_folder_phase_verifying)
                phase == DataFolderMigrationManager.MigrationPhase.UPDATING_DATABASE ->
                    activity.getString(R.string.data_folder_phase_updating_db)
                phase == DataFolderMigrationManager.MigrationPhase.CLEANING_OLD ->
                    activity.getString(R.string.data_folder_phase_cleaning)
                else ->
                    activity.getString(R.string.data_folder_phase_preparing)
            }

        if (activeKind != DialogKind.MIGRATING || activeDialog?.isShowing != true) {
            dismiss()
            val handle =
                TVDialogHelper.showProgressDialog(
                    activity = activity,
                    title = activity.getString(R.string.data_folder_moving_title),
                    initialMessage = phaseLabel,
                    cancelLabel = activity.getString(R.string.cancel),
                    cancelable = false,
                    dismissOnCancelClick = false,
                    onCancelRequested = callbacks.onCancelRunningMigration,
                ) ?: return
            progressHandle = handle
            activeDialog = handle.dialog
            activeKind = DialogKind.MIGRATING
            activeKey = null
        }

        val handle = progressHandle ?: return
        handle.updateMessage(phaseLabel)
        if (progress != null &&
            !isShowingCancelling &&
            phase == DataFolderMigrationManager.MigrationPhase.COPYING &&
            progress.totalBytes > 0L
        ) {
            val permille = (progress.fraction * PROGRESS_MAX).toInt().coerceIn(0, PROGRESS_MAX)
            val percent = (progress.fraction * 100f).toInt().coerceIn(0, 100)
            val sizeText = Formatter.formatFileSize(activity, progress.totalBytes)
            val etaSeconds = uiState.estimatedRemainingSeconds
            val etaText =
                if (etaSeconds > 0L) {
                    if (etaSeconds >= 60L) {
                        activity.getString(
                            R.string.backup_remaining_time_minutes,
                            etaSeconds / 60L,
                            etaSeconds % 60L,
                        )
                    } else {
                        activity.getString(R.string.backup_remaining_time_seconds, etaSeconds)
                    }
                } else {
                    null
                }
            val detail =
                if (etaText != null) {
                    "$percent%  •  $sizeText  •  $etaText"
                } else {
                    "$percent%  •  $sizeText"
                }
            handle.updateProgress(
                indeterminate = false,
                progress = permille,
                max = PROGRESS_MAX,
                detail = detail,
            )
        } else {
            handle.updateProgress(indeterminate = true, detail = null)
        }

        handle.updateNegativeButton(
            visible = canCancelPhase || isShowingCancelling,
            enabled = !isShowingCancelling,
            label =
                if (isShowingCancelling) {
                    activity.getString(R.string.data_folder_action_cancelling)
                } else {
                    activity.getString(R.string.cancel)
                },
        )
    }

    private fun renderInspecting(
        activity: Activity,
        uiState: SettingsViewModel.DataFolderUiState,
        callbacks: Callbacks,
    ) {
        val message =
            if (uiState.inspectingFileCount > 0) {
                activity.getString(R.string.data_folder_checking_count, uiState.inspectingFileCount)
            } else {
                activity.getString(R.string.data_folder_checking_message)
            }

        if (activeKind != DialogKind.INSPECTING || activeDialog?.isShowing != true) {
            dismiss()
            val handle =
                TVDialogHelper.showProgressDialog(
                    activity = activity,
                    title = activity.getString(R.string.data_folder_checking_title),
                    initialMessage = message,
                    cancelLabel = activity.getString(R.string.cancel),
                    cancelable = true,
                    dismissOnCancelClick = true,
                    onCancelRequested = callbacks.onCancelPendingMigration,
                ) ?: return
            progressHandle = handle
            activeDialog = handle.dialog
            activeKind = DialogKind.INSPECTING
            activeKey = null
        }

        progressHandle?.updateMessage(message)
        progressHandle?.updateProgress(indeterminate = true, detail = null)
    }

    private fun renderPlan(
        activity: Activity,
        plan: DataFolderMigrationManager.MigrationPlan,
        callbacks: Callbacks,
    ) {
        if (activeKind == DialogKind.PLAN && activeKey == plan && activeDialog?.isShowing == true) {
            return
        }
        dismiss()

        val isResetToDefault = plan.targetCustomPath == null
        val title =
            activity.getString(
                if (isResetToDefault) {
                    R.string.data_folder_confirm_reset_title
                } else {
                    R.string.data_folder_confirm_title
                },
            )
        val targetDisplay =
            plan.targetCustomPath ?: activity.getString(R.string.settings_data_folder_default)
        val sizeStr = Formatter.formatShortFileSize(activity, plan.sourceTotalBytes)
        val freeStr = Formatter.formatShortFileSize(activity, plan.destinationAvailableBytes)
        val baseMessage =
            activity.getString(
                R.string.data_folder_confirm_message,
                targetDisplay,
                plan.sourceFileCount,
                sizeStr,
                freeStr,
            )
        val autoSubfolderNote =
            if (plan.usedAutoSubfolder) {
                activity.getString(R.string.data_folder_auto_subfolder_note)
            } else {
                null
            }

        activeDialog =
            if (plan.conflictingFileCount == 0) {
                val fullMessage =
                    if (autoSubfolderNote != null) {
                        "$baseMessage\n\n$autoSubfolderNote"
                    } else {
                        baseMessage
                    }
                TVDialogHelper.showConfirmDialog(
                    activity = activity,
                    title = title,
                    message = fullMessage,
                    positiveLabel = activity.getString(R.string.data_folder_action_move),
                    negativeLabel = activity.getString(R.string.cancel),
                    defaultFocusPositive = true,
                    onConfirm = {
                        callbacks.onConfirmMove(DataFolderMigrationManager.ConflictResolution.OVERWRITE_FROM_SOURCE)
                    },
                    onCancel = callbacks.onCancelPendingMigration,
                )
            } else {
                val conflictWarning =
                    activity.getString(
                        R.string.data_folder_conflict_notice,
                        plan.destinationExistingFileCount,
                        plan.conflictingFileCount,
                    )
                TVDialogHelper.showVerticalChoicesDialog(
                    activity = activity,
                    title = title,
                    message = baseMessage,
                    note = autoSubfolderNote,
                    warning = conflictWarning,
                    choices =
                        listOf(
                            TVDialogHelper.Choice(
                                label = activity.getString(R.string.data_folder_action_keep_existing),
                                onSelected = {
                                    callbacks.onConfirmMove(
                                        DataFolderMigrationManager.ConflictResolution.KEEP_EXISTING,
                                    )
                                },
                            ),
                            TVDialogHelper.Choice(
                                label = activity.getString(R.string.data_folder_action_overwrite),
                                isDestructive = true,
                                onSelected = {
                                    callbacks.onConfirmMove(
                                        DataFolderMigrationManager.ConflictResolution.OVERWRITE_FROM_SOURCE,
                                    )
                                },
                            ),
                            TVDialogHelper.Choice(
                                label = activity.getString(R.string.cancel),
                                onSelected = callbacks.onCancelPendingMigration,
                            ),
                        ),
                    onCancel = callbacks.onCancelPendingMigration,
                )
            }
        activeKind = DialogKind.PLAN
        activeKey = plan
    }

    private fun renderUnreachable(
        activity: Activity,
        unreachable: DataFolderMigrationManager.PreflightResult.UnreachableCustomSource,
        callbacks: Callbacks,
    ) {
        if (activeKind == DialogKind.UNREACHABLE && activeKey == unreachable && activeDialog?.isShowing == true) {
            return
        }
        dismiss()

        val targetDisplay =
            unreachable.targetCustomPath ?: activity.getString(R.string.settings_data_folder_default)
        activeDialog =
            TVDialogHelper.showConfirmDialog(
                activity = activity,
                title = activity.getString(R.string.data_folder_unreachable_source_title),
                message =
                    activity.getString(
                        R.string.data_folder_unreachable_source_message,
                        unreachable.unavailablePath,
                        targetDisplay,
                    ),
                positiveLabel = activity.getString(R.string.data_folder_action_switch_anyway),
                negativeLabel = activity.getString(R.string.cancel),
                defaultFocusPositive = false,
                destructivePositive = true,
                onConfirm = callbacks.onConfirmUnreachableSwitch,
                onCancel = callbacks.onCancelPendingMigration,
            )
        activeKind = DialogKind.UNREACHABLE
        activeKey = unreachable
    }

    private fun renderAllFilesRequired(
        activity: Activity,
        internalRomsPath: String,
        callbacks: Callbacks,
    ) {
        if (activeKind == DialogKind.ALL_FILES && activeDialog?.isShowing == true) {
            return
        }
        dismiss()

        activeDialog =
            if (TVHelper.hasManageAllFilesAccessScreen(activity)) {
                TVDialogHelper.showConfirmDialog(
                    activity = activity,
                    title = activity.getString(R.string.data_folder_all_files_required_title),
                    message = activity.getString(R.string.data_folder_all_files_required_message),
                    positiveLabel = activity.getString(R.string.data_folder_grant_permission),
                    negativeLabel = activity.getString(R.string.cancel),
                    defaultFocusPositive = true,
                    onConfirm = callbacks.onGrantAllFilesAccess,
                    onCancel = callbacks.onDismissAllFilesDialog,
                )
            } else {
                TVDialogHelper.showAllFilesAccessUnavailableDialog(
                    activity = activity,
                    internalRomsPath = internalRomsPath,
                    onDismiss = callbacks.onDismissAllFilesDialog,
                )
            }
        activeKind = DialogKind.ALL_FILES
        activeKey = null
    }

    private fun renderError(
        activity: Activity,
        errorMessage: String,
        callbacks: Callbacks,
    ) {
        if (activeKind == DialogKind.ERROR && activeKey == errorMessage && activeDialog?.isShowing == true) {
            return
        }
        dismiss()

        activeDialog =
            TVDialogHelper.showMessageDialog(
                activity = activity,
                title = activity.getString(R.string.data_folder_error_title),
                message = errorMessage,
                onDismiss = callbacks.onDismissError,
            )
        activeKind = DialogKind.ERROR
        activeKey = errorMessage
    }

    companion object {
        private const val PROGRESS_MAX = 1000
    }
}
