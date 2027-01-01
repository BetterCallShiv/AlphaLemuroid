package com.swordfish.lemuroid.app.shared.input

import android.content.Context
import android.content.SharedPreferences
import android.hardware.input.InputManager
import android.view.InputDevice
import android.view.KeyEvent
import androidx.core.content.edit
import com.fredporciuncula.flow.preferences.FlowSharedPreferences
import com.swordfish.lemuroid.app.shared.input.lemuroiddevice.getLemuroidInputDevice
import com.swordfish.lemuroid.app.shared.settings.GameShortcut
import com.swordfish.lemuroid.app.shared.settings.GameShortcutType
import com.swordfish.lemuroid.app.shared.settings.UiNavigationShortcut
import com.swordfish.lemuroid.app.shared.settings.UiNavigationShortcutType
import dagger.Lazy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.PairSerializer
import kotlinx.serialization.json.Json
import timber.log.Timber

@OptIn(ExperimentalCoroutinesApi::class)
class InputDeviceManager(
    private val context: Context,
    sharedPreferencesFactory: Lazy<SharedPreferences>,
) {
    private val inputManager = context.getSystemService(Context.INPUT_SERVICE) as InputManager

    private val sharedPreferences by lazy { sharedPreferencesFactory.get() }

    private val flowSharedPreferences by lazy { FlowSharedPreferences(sharedPreferences) }

    fun getInputBindingsObservable(): Flow<(InputDevice?) -> Map<InputKey, RetroKey>> {
        return observeBindings(::getBindingsFlow)
    }

    fun getJavaPhoneKeysObservable(): Flow<(InputDevice?) -> Map<InputKey, RetroKey>> {
        return observeBindings { getJavaPhoneKeysFlow(it) }
    }

    fun getJavaGameBindingsObservable(): Flow<(InputDevice?) -> Map<InputKey, RetroKey>> {
        return observeBindings {
            combine(getBindingsFlow(it), getJavaPhoneKeysFlow(it), JavaPhoneKeys::gameBindings)
        }
    }

    private fun getJavaPhoneKeysFlow(inputDevice: InputDevice): Flow<Map<InputKey, RetroKey>> {
        if (!inputDevice.hasGamePadSignal()) {
            return getBindingsFlow(inputDevice).map(JavaPhoneKeys::defaultKeys)
        }
        return flowSharedPreferences.getString(computeJavaPhoneKeysPreference(inputDevice))
            .asFlow()
            .map { parseJavaPhoneKeysPreference(it, inputDevice) }
            .flowOn(Dispatchers.IO)
    }

    private fun parseJavaPhoneKeysPreference(
        preference: String?,
        inputDevice: InputDevice,
    ): Map<InputKey, RetroKey> {
        val customKeys =
            preference
                ?.takeIf { it.isNotEmpty() }
                ?.let { content ->
                    runCatching { Json.decodeFromString(bindingsMapSerializer, content) }
                        .onFailure { Timber.w(it, "Failed parsing Java phone keys for %s", inputDevice.name) }
                        .getOrNull()
                }
        return customKeys ?: JavaPhoneKeys.defaultKeys(getDefaultBinding(inputDevice))
    }

    suspend fun updateJavaPhoneKey(
        inputDevice: InputDevice,
        phoneKey: RetroKey,
        inputKey: InputKey,
        clearConflictingCombos: Boolean = false,
    ) = withContext(Dispatchers.IO) {
        val preferenceKey = computeJavaPhoneKeysPreference(inputDevice)
        val currentKeys = parseJavaPhoneKeysPreference(sharedPreferences.getString(preferenceKey, ""), inputDevice)
        val updatedKeys = JavaPhoneKeys.assign(currentKeys, phoneKey, inputKey)
        Timber.i("Java phone key %d is now on %s of %s", phoneKey.keyCode, inputKey.displayName(), inputDevice.name)
        val currentCombos = if (clearConflictingCombos) getCurrentComboMappings(inputDevice) else emptyList()

        sharedPreferences.edit(commit = true) {
            putString(preferenceKey, Json.encodeToString(bindingsMapSerializer, updatedKeys))
            if (clearConflictingCombos) {
                clearConflictingCombosLocked(this, inputDevice, currentCombos, setOf(inputKey.keyCode))
            }
        }
    }

    private fun observeBindings(
        bindingsFlow: (InputDevice) -> Flow<Map<InputKey, RetroKey>>,
    ): Flow<(InputDevice?) -> Map<InputKey, RetroKey>> {
        return getEnabledInputsObservable()
            .flatMapLatest { devices ->
                if (devices.isEmpty()) {
                    return@flatMapLatest flowOf(emptyMap())
                }
                val allDeviceBindingsFlows = devices.map { device -> bindingsFlow(device).map { device.id to it } }
                combine(allDeviceBindingsFlows) { it.toMap() }
            }
            .map { bindingsById -> { bindingsById[it?.id] ?: mapOf() } }
    }

    fun getGameShortcutsObservable(): Flow<Map<InputDevice, List<GameShortcut>>> {
        return getEnabledInputsObservable()
            .flatMapLatest { devices ->
                if (devices.isEmpty()) {
                    return@flatMapLatest flowOf(emptyMap())
                }
                val allShortcutFlows = devices.map { device -> getShortcutBindingsFlow(device).map { device to it } }
                combine(allShortcutFlows) { it.toMap() }
            }
    }

    fun getComboMappingsObservable(): Flow<Map<InputDevice, List<GamepadComboMapping>>> {
        return getEnabledInputsObservable()
            .flatMapLatest { devices ->
                if (devices.isEmpty()) {
                    return@flatMapLatest flowOf(emptyMap())
                }
                val allComboFlows = devices.map { device -> getComboMappingsFlow(device).map { device to it } }
                combine(allComboFlows) { it.toMap() }
            }
    }

    fun getUiNavigationShortcutsObservable(): Flow<Map<InputDevice, List<UiNavigationShortcut>>> {
        return getEnabledInputsObservable()
            .flatMapLatest { devices ->
                if (devices.isEmpty()) {
                    return@flatMapLatest flowOf(emptyMap())
                }
                val allShortcutFlows =
                    devices.map { device -> getUiNavigationShortcutBindingsFlow(device).map { device to it } }
                combine(allShortcutFlows) { it.toMap() }
            }
    }

    private fun getUiNavigationShortcutBindingsFlow(device: InputDevice): Flow<List<UiNavigationShortcut>> {
        val flows =
            UiNavigationShortcutType.entries.map { type ->
                flowSharedPreferences.getString(computeUiNavigationShortcutPreference(device, type))
                    .asFlow()
                    .map { parseUiNavigationShortcutPreference(it, device, type) }
            }
        return if (flows.isEmpty()) {
            flowOf(emptyList())
        } else {
            combine(flows) { shortcuts -> shortcuts.toList() }
        }.flowOn(Dispatchers.IO)
    }

    private fun parseUiNavigationShortcutPreference(
        preference: String?,
        device: InputDevice,
        type: UiNavigationShortcutType,
    ): UiNavigationShortcut {
        if (preference.isNullOrEmpty()) {
            return UiNavigationShortcut.getDefault(device, type) ?: UiNavigationShortcut(type = type, keys = emptySet())
        }
        val decodedList =
            runCatching { Json.decodeFromString(bindingsListSerializer, preference) }
                .onFailure { Timber.w(it, "Failed parsing UI navigation shortcut preference for %s", type) }
                .getOrNull()
        return if (decodedList != null) {
            UiNavigationShortcut(type = type, keys = decodedList.map { it.keyCode }.toSet())
        } else {
            UiNavigationShortcut.getDefault(device, type) ?: UiNavigationShortcut(type = type, keys = emptySet())
        }
    }

    suspend fun getCurrentUiNavigationShortcuts(inputDevice: InputDevice): List<UiNavigationShortcut> {
        return withContext(Dispatchers.IO) {
            UiNavigationShortcutType.entries.map { type ->
                val preference =
                    sharedPreferences.getString(computeUiNavigationShortcutPreference(inputDevice, type), "")
                parseUiNavigationShortcutPreference(preference, inputDevice, type)
            }
        }
    }

    fun getGamePadsPortMapperObservable(): Flow<(InputDevice?) -> Int?> {
        return getEnabledInputsObservable().map { gamePads ->
            val portMappings =
                gamePads
                    .mapIndexed { index, inputDevice -> inputDevice.id to index }
                    .toMap()
            return@map { inputDevice -> portMappings[inputDevice?.id] }
        }
    }

    private fun getBindingsFlow(inputDevice: InputDevice): Flow<Map<InputKey, RetroKey>> {
        return flowSharedPreferences.getString(computeKeyBindingGamePadPreference(inputDevice))
            .asFlow()
            .map { parseBindingsPreference(it, inputDevice) }
            .flowOn(Dispatchers.IO)
    }

    private fun getComboMappingsFlow(inputDevice: InputDevice): Flow<List<GamepadComboMapping>> {
        return flowSharedPreferences.getString(computeComboMappingsPreference(inputDevice))
            .asFlow()
            .map { parseComboMappingsPreference(it) }
            .flowOn(Dispatchers.IO)
    }

    private fun parseComboMappingsPreference(preference: String?): List<GamepadComboMapping> {
        if (preference.isNullOrEmpty()) {
            return emptyList()
        }
        val decoded =
            runCatching { comboJson.decodeFromString(comboListSerializer, preference) }
                .onFailure { Timber.w(it, "Failed parsing gamepad combo mappings") }
                .getOrNull()
                ?: return emptyList()
        val seenIds = HashSet<String>()
        return decoded.mapNotNull { combo ->
            val sanitized = combo.sanitized()
            if (sanitized.normalizedOutputs.isEmpty() || !seenIds.add(sanitized.id)) {
                null
            } else {
                sanitized
            }
        }
    }

    suspend fun getCurrentComboMappings(inputDevice: InputDevice): List<GamepadComboMapping> {
        return withContext(Dispatchers.IO) {
            val preference = sharedPreferences.getString(computeComboMappingsPreference(inputDevice), "")
            parseComboMappingsPreference(preference)
        }
    }

    suspend fun upsertComboMapping(
        inputDevice: InputDevice,
        mapping: GamepadComboMapping,
    ) = withContext(Dispatchers.IO) {
        val sanitized = mapping.sanitized()
        if (sanitized.normalizedOutputs.isEmpty()) {
            return@withContext
        }
        val current = getCurrentComboMappings(inputDevice)
        val updated =
            buildList {
                var replaced = false
                for (existing in current) {
                    if (existing.id == sanitized.id) {
                        add(sanitized)
                        replaced = true
                    } else {
                        add(existing)
                    }
                }
                if (!replaced) {
                    add(sanitized)
                }
            }
        sharedPreferences.edit(commit = true) {
            putString(
                computeComboMappingsPreference(inputDevice),
                comboJson.encodeToString(comboListSerializer, updated),
            )
        }
    }

    suspend fun deleteComboMapping(
        inputDevice: InputDevice,
        comboId: String,
    ) = withContext(Dispatchers.IO) {
        val current = getCurrentComboMappings(inputDevice)
        val updated = current.filterNot { it.id == comboId }
        if (updated.size == current.size) {
            return@withContext
        }
        sharedPreferences.edit(commit = true) {
            putString(
                computeComboMappingsPreference(inputDevice),
                comboJson.encodeToString(comboListSerializer, updated),
            )
        }
    }

    data class ComboKeyConflict(
        val retroKey: RetroKey? = null,
        val shortcuts: List<GameShortcut> = emptyList(),
        val combos: List<GamepadComboMapping> = emptyList(),
    ) {
        fun formatTargetLabel(context: Context): String {
            return buildList {
                retroKey?.let { add(it.displayName(context)) }
                shortcuts.forEach { add(it.type.displayName(context)) }
                combos.forEach { add(it.displayTitle()) }
            }.joinToString(", ")
        }
    }

    suspend fun findConflictingCombosForKey(
        inputDevice: InputDevice,
        inputKey: InputKey,
        ignoreComboId: String? = null,
    ): List<GamepadComboMapping> =
        withContext(Dispatchers.IO) {
            if (inputKey.keyCode == KeyEvent.KEYCODE_UNKNOWN) {
                return@withContext emptyList()
            }
            getCurrentComboMappings(inputDevice).filter { existing ->
                existing.id != ignoreComboId && existing.inputKeyCode == inputKey.keyCode
            }
        }

    suspend fun findConflictingComboKeyTargets(
        inputDevice: InputDevice,
        inputKey: InputKey,
        ignoreComboId: String? = null,
    ): ComboKeyConflict? =
        withContext(Dispatchers.IO) {
            if (inputKey.keyCode == KeyEvent.KEYCODE_UNKNOWN) {
                return@withContext null
            }
            val retroKeyConflict =
                getCurrentBindings(inputDevice)[inputKey]
                    ?.takeUnless { it.keyCode == KeyEvent.KEYCODE_UNKNOWN }
            val shortcutConflicts =
                getCurrentShortcuts(inputDevice).filter { shortcut ->
                    shortcut.keys == setOf(inputKey.keyCode)
                }
            val comboConflicts =
                getCurrentComboMappings(inputDevice).filter { existing ->
                    existing.id != ignoreComboId && existing.inputKeyCode == inputKey.keyCode
                }
            if (retroKeyConflict == null && shortcutConflicts.isEmpty() && comboConflicts.isEmpty()) {
                null
            } else {
                ComboKeyConflict(
                    retroKey = retroKeyConflict,
                    shortcuts = shortcutConflicts,
                    combos = comboConflicts,
                )
            }
        }

    suspend fun assignComboInputKeyWithOverride(
        inputDevice: InputDevice,
        mapping: GamepadComboMapping,
        inputKey: InputKey,
        clearConflicts: Boolean,
    ) = withContext(Dispatchers.IO) {
        val updatedMapping = mapping.copy(inputKeyCode = inputKey.keyCode).sanitized()
        if (updatedMapping.normalizedOutputs.isEmpty()) {
            return@withContext
        }
        val currentBindings = getCurrentBindings(inputDevice)
        val currentShortcuts = getCurrentShortcuts(inputDevice)
        val currentCombos = getCurrentComboMappings(inputDevice)

        sharedPreferences.edit(commit = true) {
            if (clearConflicts && inputKey.keyCode != KeyEvent.KEYCODE_UNKNOWN) {
                if (currentBindings.containsKey(inputKey)) {
                    val trimmedBindings = currentBindings.filterKeys { it != inputKey }
                    putString(
                        computeKeyBindingGamePadPreference(inputDevice),
                        Json.encodeToString(bindingsMapSerializer, trimmedBindings),
                    )
                }
                currentShortcuts
                    .filter { it.keys == setOf(inputKey.keyCode) }
                    .forEach { conflictingShortcut ->
                        putString(
                            computeGameShortcutPreference(inputDevice, conflictingShortcut.type),
                            Json.encodeToString(bindingsListSerializer, emptyList()),
                        )
                    }
            }
            val updatedCombos =
                buildList {
                    var replaced = false
                    for (existing in currentCombos) {
                        val candidate =
                            if (clearConflicts &&
                                existing.id != updatedMapping.id &&
                                existing.inputKeyCode == inputKey.keyCode &&
                                inputKey.keyCode != KeyEvent.KEYCODE_UNKNOWN
                            ) {
                                existing.copy(inputKeyCode = KeyEvent.KEYCODE_UNKNOWN)
                            } else {
                                existing
                            }
                        if (candidate.id == updatedMapping.id) {
                            add(updatedMapping)
                            replaced = true
                        } else {
                            add(candidate)
                        }
                    }
                    if (!replaced) {
                        add(updatedMapping)
                    }
                }
            putString(
                computeComboMappingsPreference(inputDevice),
                comboJson.encodeToString(comboListSerializer, updatedCombos),
            )
        }
    }

    private fun clearConflictingCombosLocked(
        editor: SharedPreferences.Editor,
        inputDevice: InputDevice,
        currentCombos: List<GamepadComboMapping>,
        claimedKeyCodes: Set<Int>,
    ) {
        if (claimedKeyCodes.isEmpty() || currentCombos.isEmpty()) {
            return
        }
        var changed = false
        val updatedCombos =
            currentCombos.map { combo ->
                if (combo.inputKeyCode in claimedKeyCodes) {
                    changed = true
                    combo.copy(inputKeyCode = KeyEvent.KEYCODE_UNKNOWN)
                } else {
                    combo
                }
            }
        if (changed) {
            editor.putString(
                computeComboMappingsPreference(inputDevice),
                comboJson.encodeToString(comboListSerializer, updatedCombos),
            )
        }
    }

    private fun getShortcutBindingsFlow(device: InputDevice): Flow<List<GameShortcut>> {
        val flows =
            GameShortcutType.entries.map { type ->
                flowSharedPreferences.getString(computeGameShortcutPreference(device, type))
                    .asFlow()
                    .map { parseShortcutPreference(it, device, type) }
            }
        return if (flows.isEmpty()) {
            flowOf(emptyList())
        } else {
            combine(flows) { shortcuts -> shortcuts.toList() }
        }.flowOn(Dispatchers.IO)
    }

    private fun parseShortcutPreference(
        preference: String?,
        device: InputDevice,
        type: GameShortcutType,
    ): GameShortcut {
        if (preference.isNullOrEmpty()) {
            return GameShortcut.getDefault(device, type) ?: GameShortcut(type = type, keys = emptySet())
        }
        val decodedList =
            runCatching { Json.decodeFromString(bindingsListSerializer, preference) }.getOrNull()
        if (decodedList != null) {
            return GameShortcut(type = type, keys = decodedList.map { it.keyCode }.toSet())
        }
        val legacyCombo =
            runCatching { Json.decodeFromString(bindingsComboSerializer, preference) }
                .onFailure { Timber.w(it, "Failed parsing game shortcut preference for %s", type) }
                .getOrNull()
        return if (legacyCombo != null) {
            GameShortcut(type = type, keys = setOf(legacyCombo.first.keyCode, legacyCombo.second.keyCode))
        } else {
            GameShortcut.getDefault(device, type) ?: GameShortcut(type = type, keys = emptySet())
        }
    }

    suspend fun getCurrentBindings(inputDevice: InputDevice): Map<InputKey, RetroKey> {
        return withContext(Dispatchers.IO) {
            val preference =
                sharedPreferences.getString(
                    computeKeyBindingGamePadPreference(inputDevice),
                    "",
                )
            parseBindingsPreference(preference, inputDevice)
        }
    }

    suspend fun getCurrentShortcuts(inputDevice: InputDevice): List<GameShortcut> {
        return withContext(Dispatchers.IO) {
            GameShortcutType.entries.map { type ->
                val preference = sharedPreferences.getString(computeGameShortcutPreference(inputDevice, type), "")
                parseShortcutPreference(preference, inputDevice, type)
            }
        }
    }

    private fun parseBindingsPreference(
        preference: String?,
        inputDevice: InputDevice,
    ): Map<InputKey, RetroKey> {
        val defaultBindings = getDefaultBinding(inputDevice)
        if (preference.isNullOrEmpty()) {
            return defaultBindings
        }

        val decoded =
            runCatching { Json.decodeFromString(bindingsMapSerializer, preference) }
                .onFailure { Timber.w(it, "Failed parsing gamepad bindings for %s", inputDevice.name) }
        return decoded.getOrDefault(defaultBindings)
    }

    suspend fun findConflictingRetroKey(
        inputDevice: InputDevice,
        targetRetroKey: RetroKey,
        inputKey: InputKey,
    ): RetroKey? =
        withContext(Dispatchers.IO) {
            findConflictingRetroKey(
                bindings = getCurrentBindings(inputDevice),
                targetRetroKey = targetRetroKey,
                inputKey = inputKey,
            )
        }

    suspend fun updateBinding(
        inputDevice: InputDevice,
        retroKey: RetroKey,
        inputKey: InputKey,
        clearConflictingCombos: Boolean = false,
    ) = withContext(Dispatchers.IO) {
        val prevBindings =
            getCurrentBindings(inputDevice).entries
                .map { it.key to it.value }
                .filter { (_, value) -> value != retroKey }

        val bindings = prevBindings + listOf(inputKey to retroKey)

        val sharedPreferencesContent = Json.encodeToString(bindingsMapSerializer, bindings.toMap())
        val currentCombos = if (clearConflictingCombos) getCurrentComboMappings(inputDevice) else emptyList()

        sharedPreferences.edit(commit = true) {
            putString(computeKeyBindingGamePadPreference(inputDevice), sharedPreferencesContent)
            if (clearConflictingCombos && inputKey.keyCode != KeyEvent.KEYCODE_UNKNOWN) {
                clearConflictingCombosLocked(this, inputDevice, currentCombos, setOf(inputKey.keyCode))
            }
        }
    }

    suspend fun findConflictingShortcuts(
        inputDevice: InputDevice,
        targetShortcutType: GameShortcutType,
        inputKeys: List<InputKey>,
    ): List<GameShortcut> =
        withContext(Dispatchers.IO) {
            findConflictingShortcuts(
                shortcuts = getCurrentShortcuts(inputDevice),
                targetShortcutType = targetShortcutType,
                inputKeys = inputKeys,
            )
        }

    suspend fun overrideShortcutBinding(
        inputDevice: InputDevice,
        shortcutType: GameShortcutType,
        inputKeys: List<InputKey>,
        conflictsToClear: List<GameShortcutType>,
        clearConflictingCombos: Boolean = false,
    ) = withContext(Dispatchers.IO) {
        val distinctKeys = inputKeys.distinct()
        val currentCombos =
            if (clearConflictingCombos && distinctKeys.size == 1) {
                getCurrentComboMappings(inputDevice)
            } else {
                emptyList()
            }
        sharedPreferences.edit(commit = true) {
            conflictsToClear
                .filter { it != shortcutType }
                .forEach { conflictingType ->
                    putString(
                        computeGameShortcutPreference(inputDevice, conflictingType),
                        Json.encodeToString(bindingsListSerializer, emptyList()),
                    )
                }
            putString(
                computeGameShortcutPreference(inputDevice, shortcutType),
                Json.encodeToString(bindingsListSerializer, distinctKeys),
            )
            if (clearConflictingCombos && distinctKeys.size == 1) {
                clearConflictingCombosLocked(
                    this,
                    inputDevice,
                    currentCombos,
                    distinctKeys.map { it.keyCode }.toSet(),
                )
            }
        }
    }

    suspend fun updateShortcutBinding(
        inputDevice: InputDevice,
        shortcutType: GameShortcutType,
        inputKeys: List<InputKey>,
        clearConflictingCombos: Boolean = false,
    ) = withContext(Dispatchers.IO) {
        val distinctKeys = inputKeys.distinct()
        val currentCombos =
            if (clearConflictingCombos && distinctKeys.size == 1) {
                getCurrentComboMappings(inputDevice)
            } else {
                emptyList()
            }
        sharedPreferences.edit(commit = true) {
            val key = computeGameShortcutPreference(inputDevice, shortcutType)
            val value = Json.encodeToString(bindingsListSerializer, distinctKeys)
            putString(key, value)
            if (clearConflictingCombos && distinctKeys.size == 1) {
                clearConflictingCombosLocked(
                    this,
                    inputDevice,
                    currentCombos,
                    distinctKeys.map { it.keyCode }.toSet(),
                )
            }
        }
    }

    suspend fun findConflictingUiNavigationShortcuts(
        inputDevice: InputDevice,
        targetShortcutType: UiNavigationShortcutType,
        inputKeys: List<InputKey>,
    ): List<UiNavigationShortcutType> =
        withContext(Dispatchers.IO) {
            findConflictingUiNavigationShortcuts(
                shortcuts = getCurrentUiNavigationShortcuts(inputDevice),
                targetShortcutType = targetShortcutType,
                inputKeys = inputKeys,
            )
        }

    suspend fun updateUiNavigationShortcutBinding(
        inputDevice: InputDevice,
        shortcutType: UiNavigationShortcutType,
        inputKeys: List<InputKey>,
    ) = withContext(Dispatchers.IO) {
        sharedPreferences.edit(commit = true) {
            val key = computeUiNavigationShortcutPreference(inputDevice, shortcutType)
            val value = Json.encodeToString(bindingsListSerializer, inputKeys.distinct())
            putString(key, value)
        }
    }

    suspend fun overrideUiNavigationShortcutBinding(
        inputDevice: InputDevice,
        shortcutType: UiNavigationShortcutType,
        inputKeys: List<InputKey>,
        conflictsToClear: List<UiNavigationShortcutType>,
    ) = withContext(Dispatchers.IO) {
        sharedPreferences.edit(commit = true) {
            conflictsToClear
                .filter { it != shortcutType }
                .forEach { conflictingType ->
                    putString(
                        computeUiNavigationShortcutPreference(inputDevice, conflictingType),
                        Json.encodeToString(bindingsListSerializer, emptyList()),
                    )
                }
            putString(
                computeUiNavigationShortcutPreference(inputDevice, shortcutType),
                Json.encodeToString(bindingsListSerializer, inputKeys.distinct()),
            )
        }
    }

    suspend fun resetAllBindings() =
        withContext(Dispatchers.IO) {
            sharedPreferences.edit(commit = true) {
                sharedPreferences.all.keys
                    .filter { it.startsWith(GAME_PAD_BINDING_PREFERENCE_BASE_KEY) }
                    .forEach { remove(it) }
            }
        }

    fun getGamePadsObservable(): Flow<List<InputDevice>> {
        val result = MutableStateFlow(getAllGamePads())

        val listener =
            object : InputManager.InputDeviceListener {
                override fun onInputDeviceAdded(deviceId: Int) {
                    result.value = getAllGamePads()
                }

                override fun onInputDeviceChanged(deviceId: Int) {
                    result.value = getAllGamePads()
                }

                override fun onInputDeviceRemoved(deviceId: Int) {
                    result.value = getAllGamePads()
                }
            }

        return result
            .onSubscription { inputManager.registerInputDeviceListener(listener, null) }
            .onCompletion { inputManager.unregisterInputDeviceListener(listener) }
    }

    fun getDistinctGamePadsObservable(): Flow<List<InputDevice>> {
        return getGamePadsObservable()
            .map { device -> device.distinctBy { it.descriptor } }
    }

    fun getEnabledInputsObservable(): Flow<List<InputDevice>> {
        return getGamePadsObservable()
            .flatMapLatest { devices ->
                if (devices.isEmpty()) {
                    return@flatMapLatest flowOf(emptyList())
                }

                val deviceStatuesFlows = devices.map { getDeviceStatus(it) }
                combine(deviceStatuesFlows) { deviceStatues ->
                    deviceStatues
                        .filter { it.enabled }
                        .map { it.device }
                }
            }
    }

    fun isTouchControllerVisibleNow(): Boolean {
        return getAllGamePads().none { device ->
            val defaultValue = device.getLemuroidInputDevice().isEnabledByDefault(context)
            sharedPreferences.getBoolean(computeEnabledGamePadPreference(device), defaultValue)
        }
    }

    private fun getDeviceStatus(inputDevice: InputDevice): Flow<DeviceStatus> {
        val defaultValue = inputDevice.getLemuroidInputDevice().isEnabledByDefault(context)
        return flowSharedPreferences.getBoolean(computeEnabledGamePadPreference(inputDevice), defaultValue)
            .asFlow()
            .map { isEnabled -> DeviceStatus(inputDevice, isEnabled) }
    }

    private fun getDefaultBinding(inputDevice: InputDevice): Map<InputKey, RetroKey> {
        return inputDevice
            .getLemuroidInputDevice()
            .getDefaultBindings()
    }

    private fun getAllGamePads(): List<InputDevice> {
        return runCatching {
            InputDevice.getDeviceIds()
                .map { InputDevice.getDevice(it) }
                .filterNotNull()
                .filter { it.getLemuroidInputDevice().isSupported() }
                .filter { it.name !in BLACKLISTED_DEVICES }
                .sortedBy { it.controllerNumber }
        }.onFailure {
            Timber.e(it, "Failed enumerating connected gamepads")
        }.getOrNull() ?: listOf()
    }

    private data class DeviceStatus(val device: InputDevice, val enabled: Boolean)

    companion object {
        private const val GAME_PAD_BINDING_PREFERENCE_BASE_KEY = "pref_key_gamepad_binding_key"
        private const val GAME_PAD_ENABLED_PREFERENCE_BASE_KEY = "pref_key_gamepad_enabled"

        private val bindingsMapSerializer = MapSerializer(InputKey.serializer(), RetroKey.serializer())
        private val bindingsListSerializer = ListSerializer(InputKey.serializer())
        private val bindingsComboSerializer = PairSerializer(InputKey.serializer(), InputKey.serializer())
        private val comboListSerializer = ListSerializer(GamepadComboMapping.serializer())
        private val comboJson =
            Json {
                ignoreUnknownKeys = true
                encodeDefaults = true
            }

        private fun getSharedPreferencesId(inputDevice: InputDevice) = inputDevice.descriptor

        // This is a last resort, but sadly there are some devices which present keys and the
        // SOURCE_GAMEPAD, so we basically black list them.
        private val BLACKLISTED_DEVICES =
            setOf(
                "virtual-search",
            )

        fun computeEnabledGamePadPreference(inputDevice: InputDevice) =
            "${GAME_PAD_ENABLED_PREFERENCE_BASE_KEY}_${getSharedPreferencesId(inputDevice)}"

        fun computeGameShortcutPreference(
            inputDevice: InputDevice,
            type: GameShortcutType,
        ) = "${GAME_PAD_BINDING_PREFERENCE_BASE_KEY}_${getSharedPreferencesId(inputDevice)}_shortcut_$type."

        fun computeUiNavigationShortcutPreference(
            inputDevice: InputDevice,
            type: UiNavigationShortcutType,
        ) = "${GAME_PAD_BINDING_PREFERENCE_BASE_KEY}_${getSharedPreferencesId(inputDevice)}_uishortcut_$type."

        fun computeKeyBindingGamePadPreference(inputDevice: InputDevice) =
            "${GAME_PAD_BINDING_PREFERENCE_BASE_KEY}_${getSharedPreferencesId(inputDevice)}"

        fun computeComboMappingsPreference(inputDevice: InputDevice) =
            "${GAME_PAD_BINDING_PREFERENCE_BASE_KEY}_${getSharedPreferencesId(inputDevice)}_combos"

        fun computeJavaPhoneKeysPreference(inputDevice: InputDevice) =
            "${GAME_PAD_BINDING_PREFERENCE_BASE_KEY}_${getSharedPreferencesId(inputDevice)}_java"

        fun computeKeyBindingRetroKeyPreference(
            inputDevice: InputDevice,
            retroKey: RetroKey,
        ): String {
            val keyCode = retroKey.keyCode
            return "${GAME_PAD_BINDING_PREFERENCE_BASE_KEY}_${getSharedPreferencesId(inputDevice)}_$keyCode"
        }

        internal fun findConflictingRetroKey(
            bindings: Map<InputKey, RetroKey>,
            targetRetroKey: RetroKey,
            inputKey: InputKey,
        ): RetroKey? {
            val existing = bindings[inputKey] ?: return null
            return existing.takeIf { it != targetRetroKey }
        }

        internal fun findConflictingShortcuts(
            shortcuts: List<GameShortcut>,
            targetShortcutType: GameShortcutType,
            inputKeys: List<InputKey>,
        ): List<GameShortcut> {
            val normalizedKeys = inputKeys.map { it.keyCode }.toSet()
            if (normalizedKeys.isEmpty()) {
                return emptyList()
            }
            return shortcuts.filter { existing ->
                existing.type != targetShortcutType && existing.keys == normalizedKeys
            }
        }

        internal fun findConflictingUiNavigationShortcuts(
            shortcuts: List<UiNavigationShortcut>,
            targetShortcutType: UiNavigationShortcutType,
            inputKeys: List<InputKey>,
        ): List<UiNavigationShortcutType> {
            val normalizedKeys = inputKeys.map { it.keyCode }.toSet()
            if (normalizedKeys.isEmpty()) {
                return emptyList()
            }
            return shortcuts
                .filter { existing ->
                    existing.type != targetShortcutType && existing.keys == normalizedKeys
                }
                .map { it.type }
        }

        val OUTPUT_KEYS: List<RetroKey> =
            retroKeysOf(
                KeyEvent.KEYCODE_BUTTON_A,
                KeyEvent.KEYCODE_BUTTON_B,
                KeyEvent.KEYCODE_BUTTON_X,
                KeyEvent.KEYCODE_BUTTON_Y,
                KeyEvent.KEYCODE_BUTTON_START,
                KeyEvent.KEYCODE_BUTTON_SELECT,
                KeyEvent.KEYCODE_BUTTON_L1,
                KeyEvent.KEYCODE_BUTTON_L2,
                KeyEvent.KEYCODE_BUTTON_R1,
                KeyEvent.KEYCODE_BUTTON_R2,
                KeyEvent.KEYCODE_BUTTON_THUMBL,
                KeyEvent.KEYCODE_BUTTON_THUMBR,
                KeyEvent.KEYCODE_BUTTON_MODE,
                KeyEvent.KEYCODE_UNKNOWN,
                KeyEvent.KEYCODE_DPAD_UP,
                KeyEvent.KEYCODE_DPAD_LEFT,
                KeyEvent.KEYCODE_DPAD_DOWN,
                KeyEvent.KEYCODE_DPAD_RIGHT,
            )
    }
}
