package com.swordfish.lemuroid.app.tv.settings

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.text.format.DateUtils
import android.text.format.Formatter
import android.widget.Toast
import androidx.leanback.widget.BaseGridView
import androidx.preference.ListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceGroup
import androidx.preference.PreferenceScreen
import androidx.recyclerview.widget.RecyclerView
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.settings.coreselection.CoresSelectionViewModel.CoreManagerItem
import com.swordfish.lemuroid.app.mobile.feature.settings.coreselection.CoresSelectionViewModel.CoreStatus
import com.swordfish.lemuroid.app.mobile.feature.settings.coreselection.CoresSelectionViewModel.CoreUpdatesUiState
import com.swordfish.lemuroid.app.tv.shared.TVDialogHelper
import com.swordfish.lemuroid.lib.core.CoresSelection
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.SystemCoreConfig
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import kotlin.math.roundToInt

class CoresSelectionPreferences {
    data class Callbacks(
        val onCheckForUpdates: () -> Unit,
        val onUpdateAll: () -> Unit,
        val onUpdateCore: (CoreID) -> Unit,
        val onDownloadRemoteCore: (CoreID) -> Unit,
        val onRevertCore: (CoreID) -> Unit,
        val onDeleteCore: (CoreID) -> Unit,
        val onChangeCore: (GameSystem, SystemCoreConfig) -> Unit,
    )

    private var activeDialog: AlertDialog? = null
    private val lastCoreIdsBySection = mutableMapOf<String, List<CoreID>>()
    private val latestItemByPrefKey = mutableMapOf<String, CoreManagerItem>()
    private val latestPrefKeyByCoreId = mutableMapOf<CoreID, String>()
    private var pendingFocusCoreId: CoreID? = null
    private var latestUpdatesState: CoreUpdatesUiState = CoreUpdatesUiState()
    private var latestIndexingInProgress: Boolean = false
    private var latestSupportsInAppUpdates: Boolean = false
    private var latestCallbacks: Callbacks? = null
    private var lastSwitchSystemIds: List<String>? = null

    fun updatePreferences(
        preferenceScreen: PreferenceScreen,
        selectedCores: List<CoresSelection.SelectedCore>,
        updatesState: CoreUpdatesUiState,
        indexingInProgress: Boolean,
        supportsInAppUpdates: Boolean,
        callbacks: Callbacks,
        recyclerView: RecyclerView? = null,
    ) {
        val context = preferenceScreen.context
        val focusedChild = recyclerView?.focusedChild
        val focusedCoreId = findFocusedCoreId(recyclerView, focusedChild)
        val targetCoreId =
            if (focusedChild != null) {
                focusedCoreId
            } else {
                pendingFocusCoreId
            }
        latestUpdatesState = updatesState
        latestIndexingInProgress = indexingInProgress
        latestSupportsInAppUpdates = supportsInAppUpdates
        latestCallbacks = callbacks

        CoresSelection.migrateDefault3dsCore(SharedPreferencesHelper.getSharedPreferences(context))

        val checkUpdatesPref =
            preferenceScreen.findPreference<Preference>(KEY_CHECK_UPDATES)
                ?: Preference(context).apply {
                    key = KEY_CHECK_UPDATES
                    order = ORDER_CHECK_UPDATES
                    isIconSpaceReserved = false
                    preferenceScreen.addPreference(this)
                }

        val updateAllPref =
            preferenceScreen.findPreference<Preference>(KEY_UPDATE_ALL)
                ?: Preference(context).apply {
                    key = KEY_UPDATE_ALL
                    order = ORDER_UPDATE_ALL
                    isIconSpaceReserved = false
                    preferenceScreen.addPreference(this)
                }

        updateTopActionPreferences(
            context = context,
            checkUpdatesPref = checkUpdatesPref,
            updateAllPref = updateAllPref,
            state = updatesState,
            indexingInProgress = indexingInProgress,
            supportsInAppUpdates = supportsInAppUpdates,
        )

        val switchCategory =
            findOrCreateCategory(
                screen = preferenceScreen,
                key = KEY_CATEGORY_SWITCH,
                title = context.getString(R.string.settings_core_manager_tab_switch),
                order = ORDER_CATEGORY_SWITCH,
            )
        updateSwitchCoresCategory(
            context = context,
            category = switchCategory,
            selectedCores = selectedCores,
            updatesState = updatesState,
            indexingInProgress = indexingInProgress,
            callbacks = callbacks,
        )

        val updatesAvailable =
            updatesState.items.filter {
                it.status is CoreStatus.UpdateAvailable ||
                    (it.status as? CoreStatus.Downloading)?.isUpdate == true
            }
        val installedItems =
            updatesState.items.filter {
                it.status !is CoreStatus.UpdateAvailable &&
                    (it.status as? CoreStatus.Downloading)?.isUpdate != true &&
                    it.status !is CoreStatus.NotDownloaded &&
                    (it.isBundled || it.isDownloaded)
            }
        val downloadableNotInstalled =
            updatesState.items.filter {
                it.status is CoreStatus.NotDownloaded ||
                    (
                        it.isRemoteOnly &&
                            !it.isDownloaded &&
                            it.status !is CoreStatus.UpdateAvailable &&
                            (it.status as? CoreStatus.Downloading)?.isUpdate != true
                    )
            }

        val availableCategory =
            findOrCreateCategory(
                screen = preferenceScreen,
                key = KEY_CATEGORY_AVAILABLE,
                title = context.getString(R.string.settings_core_updates_section_available),
                order = ORDER_CATEGORY_AVAILABLE,
            )
        val installedCategory =
            findOrCreateCategory(
                screen = preferenceScreen,
                key = KEY_CATEGORY_INSTALLED,
                title = context.getString(R.string.settings_core_updates_section_installed),
                order = ORDER_CATEGORY_INSTALLED,
            )
        val downloadableCategory =
            findOrCreateCategory(
                screen = preferenceScreen,
                key = KEY_CATEGORY_DOWNLOADABLE,
                title = context.getString(R.string.settings_core_updates_section_downloadable),
                order = ORDER_CATEGORY_DOWNLOADABLE,
            )

        latestItemByPrefKey.clear()
        latestPrefKeyByCoreId.clear()
        val availableChanged =
            updateCoreSection(
                context = context,
                sectionKey = KEY_CATEGORY_AVAILABLE,
                category = availableCategory,
                items = updatesAvailable,
                manifestLoaded = updatesState.manifestLoaded,
            )
        val installedChanged =
            updateCoreSection(
                context = context,
                sectionKey = KEY_CATEGORY_INSTALLED,
                category = installedCategory,
                items = installedItems,
                manifestLoaded = updatesState.manifestLoaded,
            )
        val downloadableChanged =
            updateCoreSection(
                context = context,
                sectionKey = KEY_CATEGORY_DOWNLOADABLE,
                category = downloadableCategory,
                items = downloadableNotInstalled,
                manifestLoaded = updatesState.manifestLoaded,
            )

        val sectionsChanged = availableChanged || installedChanged || downloadableChanged
        if (sectionsChanged && targetCoreId != null && recyclerView != null) {
            val targetPrefKey = latestPrefKeyByCoreId[targetCoreId]
            if (targetPrefKey != null) {
                restoreCorePreferenceFocus(recyclerView, targetPrefKey)
                val targetItem = latestItemByPrefKey[targetPrefKey]
                if (pendingFocusCoreId == targetCoreId && targetItem?.status !is CoreStatus.Downloading) {
                    pendingFocusCoreId = null
                }
            }
        }
    }

    fun onPreferenceTreeClick(
        activity: Activity?,
        preference: Preference,
    ): Boolean {
        val key = preference.key ?: return false
        val callbacks = latestCallbacks ?: return false
        val state = latestUpdatesState
        val actionsBlocked = latestIndexingInProgress || state.isGameRunning || state.isUpdatingAll

        when {
            key == KEY_CHECK_UPDATES -> {
                if (!state.isChecking && !state.anyDownloading) {
                    callbacks.onCheckForUpdates()
                }
                return true
            }
            key == KEY_UPDATE_ALL -> {
                if (!actionsBlocked && !state.isChecking && !state.anyDownloading && state.updateCount > 0) {
                    callbacks.onUpdateAll()
                } else if (state.isGameRunning && activity != null) {
                    Toast.makeText(
                        activity,
                        R.string.settings_core_updates_blocked_game_running,
                        Toast.LENGTH_SHORT,
                    ).show()
                }
                return true
            }
            key.startsWith(CORE_ITEM_KEY_PREFIX) -> {
                val hostActivity = activity ?: return true
                val item = latestItemByPrefKey[key] ?: return true
                val status = item.status
                if (status is CoreStatus.Downloading) {
                    val msg =
                        status.progress?.let { progress ->
                            "${item.coreID.coreDisplayName}: " +
                                hostActivity.getString(
                                    R.string.settings_core_updates_download_progress,
                                    (progress * 100f).roundToInt(),
                                )
                        } ?: "${item.coreID.coreDisplayName}: ${hostActivity.getString(R.string.settings_core_status_downloading)}"
                    Toast.makeText(hostActivity, msg, Toast.LENGTH_SHORT).show()
                    return true
                }
                showCoreActionDialog(
                    activity = hostActivity,
                    item = item,
                    state = state,
                    actionsBlocked = actionsBlocked,
                    supportsInAppUpdates = latestSupportsInAppUpdates,
                    callbacks = callbacks,
                )
                return true
            }
        }
        return false
    }

    fun dismissDialogs() {
        activeDialog?.let { dialog ->
            runCatching {
                if (dialog.isShowing) {
                    dialog.dismiss()
                }
            }
        }
        activeDialog = null
    }

    private fun updateTopActionPreferences(
        context: Context,
        checkUpdatesPref: Preference,
        updateAllPref: Preference,
        state: CoreUpdatesUiState,
        indexingInProgress: Boolean,
        supportsInAppUpdates: Boolean,
    ) {
        checkUpdatesPref.isVisible = supportsInAppUpdates
        if (!supportsInAppUpdates) {
            updateAllPref.isVisible = false
            return
        }

        checkUpdatesPref.title =
            context.getString(
                if (state.isChecking) {
                    R.string.settings_core_action_checking
                } else {
                    R.string.settings_core_action_check_updates
                },
            )

        val hasInstalledCores = state.items.any { it.isBundled || it.isDownloaded }
        val statusSummary =
            when {
                state.isGameRunning ->
                    context.getString(R.string.settings_core_updates_blocked_game_running)
                !state.checkError.isNullOrBlank() ->
                    state.checkError
                state.updateCount > 0 && state.totalUpdateBytes > 0L ->
                    context.getString(
                        R.string.settings_core_updates_summary_available_size,
                        state.updateCount,
                        Formatter.formatShortFileSize(context, state.totalUpdateBytes),
                    )
                state.updateCount > 0 ->
                    context.getString(R.string.settings_core_updates_summary_available, state.updateCount)
                state.items.isNotEmpty() && !hasInstalledCores ->
                    context.getString(R.string.settings_core_updates_summary_no_installed)
                state.manifestLoaded ->
                    context.getString(R.string.settings_core_updates_summary_none)
                else ->
                    context.getString(R.string.settings_core_updates_summary_not_checked)
            }

        val lastCheckedSuffix =
            state.lastCheckedAtMs?.let { timestamp ->
                val relative =
                    if (System.currentTimeMillis() - timestamp < DateUtils.MINUTE_IN_MILLIS) {
                        context.getString(R.string.settings_core_updates_just_now)
                    } else {
                        DateUtils.getRelativeTimeSpanString(
                            timestamp,
                            System.currentTimeMillis(),
                            DateUtils.MINUTE_IN_MILLIS,
                        ).toString()
                    }
                context.getString(R.string.settings_core_updates_last_checked, relative)
            }

        checkUpdatesPref.summary =
            if (lastCheckedSuffix != null && state.checkError.isNullOrBlank() && !state.isGameRunning) {
                "$statusSummary · $lastCheckedSuffix"
            } else {
                statusSummary
            }

        val hasUpdates = state.updateCount > 0
        updateAllPref.isVisible = hasUpdates
        if (hasUpdates) {
            updateAllPref.title =
                if (state.isUpdatingAll) {
                    context.getString(R.string.settings_core_status_downloading)
                } else {
                    context.getString(R.string.settings_core_action_update_all)
                }
            updateAllPref.summary =
                if (state.totalUpdateBytes > 0L) {
                    context.getString(
                        R.string.settings_core_updates_summary_available_size,
                        state.updateCount,
                        Formatter.formatShortFileSize(context, state.totalUpdateBytes),
                    )
                } else {
                    context.getString(R.string.settings_core_updates_summary_available, state.updateCount)
                }
            updateAllPref.isEnabled = !indexingInProgress && !state.isGameRunning && !state.isChecking
        }
    }

    private fun updateSwitchCoresCategory(
        context: Context,
        category: PreferenceCategory,
        selectedCores: List<CoresSelection.SelectedCore>,
        updatesState: CoreUpdatesUiState,
        indexingInProgress: Boolean,
        callbacks: Callbacks,
    ) {
        val sortedSelected =
            selectedCores.sortedWith(
                compareBy(String.CASE_INSENSITIVE_ORDER) { context.getString(it.system.titleResId) },
            )
        category.isVisible = sortedSelected.isNotEmpty()
        if (sortedSelected.isEmpty()) return

        val itemsByCore = updatesState.items.associateBy { it.coreID }
        val systemIds = sortedSelected.map { it.system.id.dbname }
        val switchEnabled = !indexingInProgress && !updatesState.isUpdatingAll

        if (lastSwitchSystemIds != systemIds) {
            for (i in category.preferenceCount - 1 downTo 0) {
                category.removePreference(category.getPreference(i))
            }
            sortedSelected.forEachIndexed { index, selected ->
                val system = selected.system
                val coreConfigs = CoresSelection.supportedCoreConfigs(system)
                val prefKey = CoresSelection.computeSystemPreferenceKey(system.id)
                val listPref =
                    ListPreference(context).apply {
                        key = prefKey
                        title = context.getString(system.titleResId)
                        order = index
                        isPersistent = false
                        isIconSpaceReserved = false
                        entries = coreConfigs.map { it.coreID.coreDisplayName }.toTypedArray()
                        entryValues = coreConfigs.map { it.coreID.coreName }.toTypedArray()
                        isEnabled = switchEnabled && coreConfigs.size > 1
                        summary = buildSwitchCoreSummary(context, selected.coreConfig.coreID, itemsByCore[selected.coreConfig.coreID])
                        setOnPreferenceChangeListener { _, newValue ->
                            val chosenName = newValue as? String ?: return@setOnPreferenceChangeListener false
                            val chosenConfig =
                                coreConfigs.firstOrNull { it.coreID.coreName == chosenName }
                                    ?: return@setOnPreferenceChangeListener false
                            callbacks.onChangeCore(system, chosenConfig)
                            true
                        }
                    }
                category.addPreference(listPref)
                listPref.value = selected.coreConfig.coreID.coreName
            }
            lastSwitchSystemIds = systemIds
        } else {
            sortedSelected.forEach { selected ->
                val prefKey = CoresSelection.computeSystemPreferenceKey(selected.system.id)
                category.findPreference<ListPreference>(prefKey)?.apply {
                    if (value != selected.coreConfig.coreID.coreName) {
                        value = selected.coreConfig.coreID.coreName
                    }
                    summary = buildSwitchCoreSummary(context, selected.coreConfig.coreID, itemsByCore[selected.coreConfig.coreID])
                    isEnabled = switchEnabled && entryValues.size > 1
                }
            }
        }
    }

    private fun buildSwitchCoreSummary(
        context: Context,
        coreID: CoreID,
        item: CoreManagerItem?,
    ): String {
        val name = coreID.coreDisplayName
        val suffix =
            when (val status = item?.status) {
                is CoreStatus.Downloading ->
                    status.progress?.let {
                        context.getString(R.string.settings_core_updates_download_progress, (it * 100f).roundToInt())
                    } ?: context.getString(R.string.settings_core_status_downloading)
                is CoreStatus.UpdateAvailable ->
                    context.getString(R.string.settings_core_status_update_available)
                is CoreStatus.NotDownloaded ->
                    context.getString(R.string.settings_core_status_not_downloaded)
                is CoreStatus.Error ->
                    context.getString(R.string.settings_core_status_error)
                else -> null
            }
        val summary = if (suffix != null) "$name · $suffix" else name
        return summary.replace("%", "%%")
    }

    private fun updateCoreSection(
        context: Context,
        sectionKey: String,
        category: PreferenceCategory,
        items: List<CoreManagerItem>,
        manifestLoaded: Boolean,
    ): Boolean {
        category.isVisible = items.isVisibleForSection()
        val newCoreIds = items.map { it.coreID }
        val structureChanged = lastCoreIdsBySection[sectionKey] != newCoreIds

        if (structureChanged) {
            val desiredKeys = items.mapTo(mutableSetOf()) { corePrefKey(sectionKey, it.coreID) }
            for (i in category.preferenceCount - 1 downTo 0) {
                val existing = category.getPreference(i)
                val existingKey = existing.key
                if (existingKey?.startsWith(CORE_ITEM_KEY_PREFIX) == true && existingKey !in desiredKeys) {
                    category.removePreference(existing)
                }
            }
            items.forEachIndexed { index, item ->
                val prefKey = corePrefKey(sectionKey, item.coreID)
                val existing = category.findPreference<Preference>(prefKey)
                if (existing != null) {
                    existing.order = index
                    existing.title = item.coreID.coreDisplayName
                    existing.summary = buildCoreItemSummary(context, item, manifestLoaded)
                } else {
                    val pref =
                        Preference(context).apply {
                            key = prefKey
                            title = item.coreID.coreDisplayName
                            summary = buildCoreItemSummary(context, item, manifestLoaded)
                            order = index
                            isIconSpaceReserved = false
                        }
                    category.addPreference(pref)
                }
                latestItemByPrefKey[prefKey] = item
                latestPrefKeyByCoreId[item.coreID] = prefKey
            }
            lastCoreIdsBySection[sectionKey] = newCoreIds
        } else {
            items.forEach { item ->
                val prefKey = corePrefKey(sectionKey, item.coreID)
                latestItemByPrefKey[prefKey] = item
                latestPrefKeyByCoreId[item.coreID] = prefKey
                category.findPreference<Preference>(prefKey)?.apply {
                    title = item.coreID.coreDisplayName
                    summary = buildCoreItemSummary(context, item, manifestLoaded)
                }
            }
        }
        return structureChanged
    }

    private fun List<CoreManagerItem>.isVisibleForSection(): Boolean = isNotEmpty()

    private fun findFocusedCoreId(
        recyclerView: RecyclerView?,
        focusedChild: android.view.View?,
    ): CoreID? {
        if (recyclerView == null || focusedChild == null) return null
        val positionCallback = recyclerView.adapter as? PreferenceGroup.PreferencePositionCallback ?: return null
        val focusedPosition = recyclerView.getChildAdapterPosition(focusedChild)
        if (focusedPosition == RecyclerView.NO_POSITION) return null
        val focusedKey =
            latestItemByPrefKey.keys.firstOrNull { key ->
                positionCallback.getPreferenceAdapterPosition(key) == focusedPosition
            } ?: return null
        return latestItemByPrefKey[focusedKey]?.coreID
    }

    private fun restoreCorePreferenceFocus(
        recyclerView: RecyclerView,
        targetPrefKey: String,
    ) {
        recyclerView.post {
            val positionCallback = recyclerView.adapter as? PreferenceGroup.PreferencePositionCallback ?: return@post
            val position = positionCallback.getPreferenceAdapterPosition(targetPrefKey)
            if (position == RecyclerView.NO_POSITION) return@post
            if (recyclerView is BaseGridView) {
                recyclerView.selectedPosition = position
            } else {
                recyclerView.scrollToPosition(position)
            }
            recyclerView.post {
                val targetView = recyclerView.findViewHolderForAdapterPosition(position)?.itemView
                if (targetView != null && !targetView.hasFocus()) {
                    targetView.requestFocus()
                }
            }
        }
    }

    private fun buildCoreItemSummary(
        context: Context,
        item: CoreManagerItem,
        manifestLoaded: Boolean,
    ): String {
        val updatedOverrideLabel = context.getString(R.string.settings_core_status_updated_override)
        val parts = mutableListOf<String>()

        when (val status = item.status) {
            is CoreStatus.Downloading -> {
                val progressText =
                    status.progress?.let { progress ->
                        context.getString(
                            R.string.settings_core_updates_download_progress,
                            (progress * 100f).roundToInt(),
                        )
                    }
                parts.add(
                    if (progressText != null) {
                        "${context.getString(R.string.settings_core_status_downloading)} $progressText"
                    } else {
                        context.getString(R.string.settings_core_status_downloading)
                    },
                )
            }
            is CoreStatus.Error -> {
                parts.add(status.message ?: context.getString(R.string.settings_core_status_error))
            }
            is CoreStatus.UpdateAvailable -> {
                parts.add(context.getString(R.string.settings_core_status_update_available))
                formatVersionTransition(item, updatedOverrideLabel)?.let(parts::add)
                if (item.downloadSizeBytes > 0L) {
                    parts.add(Formatter.formatShortFileSize(context, item.downloadSizeBytes))
                }
            }
            is CoreStatus.NotDownloaded -> {
                parts.add(context.getString(R.string.settings_core_status_not_downloaded))
                if (item.downloadSizeBytes > 0L) {
                    parts.add(Formatter.formatShortFileSize(context, item.downloadSizeBytes))
                }
            }
            is CoreStatus.UpToDate -> {
                val tag =
                    when {
                        item.hasOverride -> updatedOverrideLabel
                        item.isBundled -> context.getString(R.string.settings_core_status_bundled)
                        else -> null
                    }
                tag?.let(parts::add)
                if (manifestLoaded && item.remoteArtifact != null) {
                    parts.add(context.getString(R.string.settings_core_status_up_to_date))
                }
                item.installedVersionLabel
                    ?.takeIf { it.isNotBlank() && it != tag }
                    ?.let(parts::add)
            }
        }
        return parts.joinToString(" · ")
    }

    private fun formatVersionTransition(
        item: CoreManagerItem,
        updatedOverrideLabel: String,
    ): String? {
        val oldLabel =
            item.installedVersionLabel
                ?.takeIf { it.isNotBlank() && it != updatedOverrideLabel }
        val newLabel = item.remoteVersionLabel
        return when {
            oldLabel != null && newLabel != null && oldLabel != newLabel -> "$oldLabel → $newLabel"
            newLabel != null -> newLabel
            else -> null
        }
    }

    private fun showCoreActionDialog(
        activity: Activity,
        item: CoreManagerItem,
        state: CoreUpdatesUiState,
        actionsBlocked: Boolean,
        supportsInAppUpdates: Boolean,
        callbacks: Callbacks,
    ) {
        dismissDialogs()
        val message = buildCoreItemSummary(activity, item, state.manifestLoaded)
        val ps2Note =
            if (item.coreID == CoreID.ARMSX2 && item.status is CoreStatus.UpdateAvailable) {
                activity.getString(R.string.settings_core_updates_ps2_states_note)
            } else {
                null
            }
        val warning =
            when {
                state.isGameRunning ->
                    activity.getString(R.string.settings_core_updates_blocked_game_running)
                item.status is CoreStatus.Error ->
                    item.status.message ?: activity.getString(R.string.settings_core_status_error)
                else -> null
            }

        val triggerDownload: () -> Unit = {
            pendingFocusCoreId = item.coreID
            if (supportsInAppUpdates) {
                callbacks.onUpdateCore(item.coreID)
            } else {
                callbacks.onDownloadRemoteCore(item.coreID)
            }
        }

        val choices = mutableListOf<TVDialogHelper.Choice>()
        if (!actionsBlocked) {
            when (item.status) {
                is CoreStatus.UpdateAvailable -> {
                    val label =
                        if (item.downloadSizeBytes > 0L) {
                            "${activity.getString(R.string.settings_core_action_update)} (${Formatter.formatShortFileSize(activity, item.downloadSizeBytes)})"
                        } else {
                            activity.getString(R.string.settings_core_action_update)
                        }
                    choices.add(
                        TVDialogHelper.Choice(
                            label = label,
                            onSelected = {
                                pendingFocusCoreId = item.coreID
                                callbacks.onUpdateCore(item.coreID)
                            },
                        ),
                    )
                }
                is CoreStatus.NotDownloaded -> {
                    val label =
                        if (item.downloadSizeBytes > 0L) {
                            "${activity.getString(R.string.settings_core_action_download)} (${Formatter.formatShortFileSize(activity, item.downloadSizeBytes)})"
                        } else {
                            activity.getString(R.string.settings_core_action_download)
                        }
                    choices.add(
                        TVDialogHelper.Choice(
                            label = label,
                            onSelected = triggerDownload,
                        ),
                    )
                }
                is CoreStatus.Error -> {
                    choices.add(
                        TVDialogHelper.Choice(
                            label = activity.getString(R.string.settings_core_action_retry),
                            onSelected = triggerDownload,
                        ),
                    )
                }
                else -> Unit
            }
        }

        if (item.hasChangelog) {
            choices.add(
                TVDialogHelper.Choice(
                    label = activity.getString(R.string.settings_core_action_whats_new),
                    onSelected = {
                        showCoreChangelogDialog(
                            activity = activity,
                            item = item,
                            actionsBlocked = actionsBlocked,
                            onUpdateCore = {
                                pendingFocusCoreId = item.coreID
                                callbacks.onUpdateCore(item.coreID)
                            },
                        )
                    },
                ),
            )
        }

        if (!actionsBlocked && item.canRevert) {
            choices.add(
                TVDialogHelper.Choice(
                    label = activity.getString(R.string.settings_core_action_revert),
                    onSelected = {
                        pendingFocusCoreId = item.coreID
                        callbacks.onRevertCore(item.coreID)
                    },
                ),
            )
        } else if (!actionsBlocked && item.canDeleteRemote) {
            choices.add(
                TVDialogHelper.Choice(
                    label = activity.getString(R.string.settings_core_action_delete),
                    isDestructive = true,
                    onSelected = {
                        pendingFocusCoreId = item.coreID
                        callbacks.onDeleteCore(item.coreID)
                    },
                ),
            )
        }

        choices.add(
            TVDialogHelper.Choice(
                label = activity.getString(R.string.close),
                onSelected = {},
            ),
        )

        activeDialog =
            TVDialogHelper.showVerticalChoicesDialog(
                activity = activity,
                title = item.coreID.coreDisplayName,
                message = message,
                note = ps2Note,
                warning = warning,
                choices = choices,
            )
    }

    private fun showCoreChangelogDialog(
        activity: Activity,
        item: CoreManagerItem,
        actionsBlocked: Boolean,
        onUpdateCore: () -> Unit,
    ) {
        dismissDialogs()
        val entry = item.remoteEntry
        val title = activity.getString(R.string.settings_core_changelog_title, item.coreID.coreDisplayName)
        val changesText =
            if (entry != null && entry.changes.isNotEmpty()) {
                entry.changes.joinToString("\n") { "• $it" }
            } else {
                activity.getString(R.string.settings_core_changelog_empty)
            }
        val header =
            item.remoteVersionLabel?.let { "$it\n\n$changesText" } ?: changesText

        activeDialog =
            if (item.status is CoreStatus.UpdateAvailable && !actionsBlocked) {
                TVDialogHelper.showConfirmDialog(
                    activity = activity,
                    title = title,
                    message = header,
                    positiveLabel = activity.getString(R.string.settings_core_action_update),
                    negativeLabel = activity.getString(R.string.settings_core_changelog_close),
                    defaultFocusPositive = true,
                    onConfirm = onUpdateCore,
                )
            } else {
                TVDialogHelper.showMessageDialog(
                    activity = activity,
                    title = title,
                    message = header,
                    okLabel = activity.getString(R.string.settings_core_changelog_close),
                )
            }
    }

    private fun findOrCreateCategory(
        screen: PreferenceScreen,
        key: String,
        title: String,
        order: Int,
    ): PreferenceCategory {
        return screen.findPreference<PreferenceCategory>(key)
            ?: PreferenceCategory(screen.context).apply {
                this.key = key
                this.title = title
                this.order = order
                this.isIconSpaceReserved = false
                screen.addPreference(this)
            }
    }

    private fun corePrefKey(
        sectionKey: String,
        coreID: CoreID,
    ): String = "$CORE_ITEM_KEY_PREFIX${sectionKey}_${coreID.coreName}"

    companion object {
        private const val KEY_CHECK_UPDATES = "tv_core_mgr_check_updates"
        private const val KEY_UPDATE_ALL = "tv_core_mgr_update_all"
        private const val KEY_CATEGORY_SWITCH = "tv_core_mgr_cat_switch"
        private const val KEY_CATEGORY_AVAILABLE = "tv_core_mgr_cat_available"
        private const val KEY_CATEGORY_INSTALLED = "tv_core_mgr_cat_installed"
        private const val KEY_CATEGORY_DOWNLOADABLE = "tv_core_mgr_cat_downloadable"
        private const val CORE_ITEM_KEY_PREFIX = "tv_core_mgr_item_"

        private const val ORDER_CHECK_UPDATES = 0
        private const val ORDER_UPDATE_ALL = 1
        private const val ORDER_CATEGORY_SWITCH = 10
        private const val ORDER_CATEGORY_AVAILABLE = 20
        private const val ORDER_CATEGORY_INSTALLED = 30
        private const val ORDER_CATEGORY_DOWNLOADABLE = 40
    }
}
