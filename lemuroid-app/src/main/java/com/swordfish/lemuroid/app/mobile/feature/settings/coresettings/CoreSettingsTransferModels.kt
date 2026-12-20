package com.swordfish.lemuroid.app.mobile.feature.settings.coresettings

import kotlinx.serialization.Serializable

@Serializable
enum class CoreSettingsExportScope {
    ALL_CORES,
    SINGLE_CORE,
}

@Serializable
data class CoreSettingsExportFile(
    val formatVersion: Int,
    val scope: CoreSettingsExportScope,
    val appVersion: String,
    val exportedAt: Long,
    val cores: List<ExportedCoreEntry>,
) {
    companion object {
        const val CURRENT_FORMAT_VERSION = 1
    }
}

@Serializable
data class ExportedPrefValue(
    val type: String,
    val value: String,
) {
    companion object {
        const val TYPE_BOOLEAN = "boolean"
        const val TYPE_STRING = "string"

        fun fromRaw(raw: Any): ExportedPrefValue? =
            when (raw) {
                is Boolean -> ExportedPrefValue(TYPE_BOOLEAN, raw.toString())
                is String -> ExportedPrefValue(TYPE_STRING, raw)
                else -> null
            }
    }

    fun toRawOrNull(): Any? =
        when (type) {
            TYPE_BOOLEAN -> value.toBooleanStrictOrNull()
            TYPE_STRING -> value
            else -> null
        }
}

@Serializable
data class ExportedGameCoreOverrides(
    val fileName: String,
    val baseName: String,
    val title: String,
    val graphicsApi: String? = null,
    val coreVariables: Map<String, ExportedPrefValue> = emptyMap(),
    val controllerTypes: Map<Int, String> = emptyMap(),
)

@Serializable
data class ExportedCoreEntry(
    val systemId: String,
    val coreName: String,
    val coreDisplayName: String,
    val isActiveCoreForSystem: Boolean? = null,
    val graphicsApi: String? = null,
    val psxLeftJoystick: Boolean? = null,
    val swapThreeDsDpadJoystick: Boolean? = null,
    val threeDsNickname: String? = null,
    val systemCoreVariables: Map<String, ExportedPrefValue> = emptyMap(),
    val controllerTypes: Map<Int, String> = emptyMap(),
    val gameOverrides: List<ExportedGameCoreOverrides> = emptyList(),
)

enum class CoreSettingsImportMode {
    REPLACE,
    MERGE,
}

data class CoreSettingsExportPreview(
    val scope: CoreSettingsExportScope,
    val systemId: String? = null,
    val systemTitle: String? = null,
    val coreName: String? = null,
    val coreDisplayName: String? = null,
    val totalInstalledCores: Int = 0,
    val modifiedCoresCount: Int = 0,
    val systemOverrideCoresCount: Int = 0,
    val systemOverrideCount: Int = 0,
    val customizedGameCount: Int = 0,
    val hasActiveCoreSelections: Boolean = false,
)

data class CoreSettingsExportOptions(
    val includeGameOverrides: Boolean = true,
    val includeUnmodifiedCores: Boolean = false,
    val includeActiveCoreSelection: Boolean = true,
)

sealed class CoreSettingsImportInspection {
    data class Ready(
        val file: CoreSettingsExportFile,
        val targetSystemId: String?,
        val targetCoreName: String?,
        val matchedEntries: List<MatchedImportCore>,
        val skippedEntries: List<SkippedImportCore>,
        val totalSystemOverrides: Int,
        val matchedGameOverridesCount: Int,
        val totalGameOverridesCount: Int,
        val hasActiveCoreSelections: Boolean,
        val hasThreeDsNickname: Boolean,
    ) : CoreSettingsImportInspection()

    data class Invalid(
        val reason: ImportInvalidReason,
        val detail: String? = null,
    ) : CoreSettingsImportInspection()
}

enum class ImportInvalidReason {
    READ_ERROR,
    INVALID_FORMAT,
    UNSUPPORTED_VERSION,
    NO_MATCHING_CORE,
}

data class MatchedImportCore(
    val entry: ExportedCoreEntry,
    val targetCoreName: String,
    val targetCoreDisplayName: String,
    val systemTitle: String,
    val isCompatibleSiblingFallback: Boolean = false,
    val matchedGameCount: Int = 0,
)

data class SkippedImportCore(
    val entry: ExportedCoreEntry,
    val reason: SkippedCoreReason,
)

enum class SkippedCoreReason {
    UNKNOWN_SYSTEM,
    NOT_INSTALLED,
    NOT_TARGET_CORE,
}

data class CoreSettingsImportResult(
    val importedCoreCount: Int = 0,
    val skippedCoreCount: Int = 0,
    val gameOverridesRestored: Int = 0,
    val gameOverridesUnmatched: Int = 0,
    val activeCoresUpdated: Int = 0,
    val threeDsNicknameSkippedActiveGame: Boolean = false,
    val errorMessage: String? = null,
)
