package com.swordfish.lemuroid.lib.core

import android.content.Context
import android.content.SharedPreferences
import com.frybits.harmony.getHarmonySharedPreferences
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.libretrodroid.Variable
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.io.File

data class CatalogOptionDescriptor(
    val key: String,
    val name: String,
    val defaultValue: String,
    val values: List<String>,
)

object CoreOptionCatalog {
    private const val CATALOG_PREFS_NAME = "lemuroid_core_options_catalog"
    private const val KEY_STAMP = "stamp"
    private const val KEY_OPTIONS = "options"
    private const val FIELD_KEY = "k"
    private const val FIELD_NAME = "n"
    private const val FIELD_DEFAULT = "d"
    private const val FIELD_VALUES = "v"

    private fun catalogPrefs(context: Context): SharedPreferences =
        context.applicationContext.getHarmonySharedPreferences(CATALOG_PREFS_NAME)

    fun libraryStamp(libraryFile: File?): String =
        if (libraryFile != null && libraryFile.exists()) {
            "${libraryFile.length()}:${libraryFile.lastModified()}"
        } else {
            ""
        }

    fun parseVariable(
        variable: Variable,
        fromLiveSession: Boolean = false,
    ): CatalogOptionDescriptor? {
        val key = variable.key?.takeIf { it.isNotBlank() } ?: return null
        val description = variable.description ?: return null
        val separatorIndex = description.indexOf(';')
        if (separatorIndex <= 0) return null
        val name = description.substring(0, separatorIndex).trim()
        if (name.isEmpty()) return null
        val values =
            description.substring(separatorIndex + 1)
                .trim()
                .split('|')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
        if (values.isEmpty()) return null
        val defaultValue =
            if (fromLiveSession) {
                values.first()
            } else {
                variable.value?.takeIf { it in values } ?: values.first()
            }
        return CatalogOptionDescriptor(
            key = key,
            name = name,
            defaultValue = defaultValue,
            values = values,
        )
    }

    fun getCachedOptions(
        context: Context,
        coreID: CoreID,
        libraryFile: File? = null,
    ): List<CatalogOptionDescriptor>? {
        val raw = catalogPrefs(context).getString(coreID.coreName, null) ?: return null
        return runCatching {
            val root = JSONObject(raw)
            val expectedStamp = libraryStamp(libraryFile)
            val savedStamp = root.optString(KEY_STAMP, "")
            if (expectedStamp.isNotEmpty() && savedStamp.isNotEmpty() && expectedStamp != savedStamp) {
                return null
            }
            val array = root.optJSONArray(KEY_OPTIONS) ?: return null
            val result = ArrayList<CatalogOptionDescriptor>(array.length())
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val key = obj.optString(FIELD_KEY).takeIf { it.isNotBlank() } ?: continue
                val name = obj.optString(FIELD_NAME).takeIf { it.isNotBlank() } ?: continue
                val valuesArr = obj.optJSONArray(FIELD_VALUES) ?: continue
                val values = ArrayList<String>(valuesArr.length())
                for (j in 0 until valuesArr.length()) {
                    if (valuesArr.isNull(j)) continue
                    val v = valuesArr.optString(j)
                    if (v.isNotBlank()) values.add(v)
                }
                val distinctValues = values.distinct()
                if (distinctValues.isEmpty()) continue
                val defaultValue =
                    obj.optString(FIELD_DEFAULT).takeIf { it in distinctValues } ?: distinctValues.first()
                result.add(
                    CatalogOptionDescriptor(
                        key = key,
                        name = name,
                        defaultValue = defaultValue,
                        values = distinctValues,
                    ),
                )
            }
            result
        }.onFailure {
            Timber.w(it, "Failed reading cached options catalog for %s", coreID.coreName)
        }.getOrNull()
    }

    fun saveVariables(
        context: Context,
        coreID: CoreID,
        variables: Array<Variable>?,
        libraryFile: File? = null,
        fromLiveSession: Boolean = false,
    ): List<CatalogOptionDescriptor> {
        val parsed =
            variables.orEmpty()
                .mapNotNull { parseVariable(it, fromLiveSession) }
                .distinctBy { it.key }
        if (parsed.isEmpty()) return emptyList()

        val prefs = catalogPrefs(context)
        val existingRaw = prefs.getString(coreID.coreName, null)
        val resolvedStamp =
            libraryStamp(libraryFile).ifEmpty {
                existingRaw?.let { raw ->
                    runCatching { JSONObject(raw).optString(KEY_STAMP, "") }.getOrNull().orEmpty()
                }.orEmpty()
            }
        val payload = encodePayload(resolvedStamp, parsed)
        if (existingRaw != payload) {
            prefs.edit().putString(coreID.coreName, payload).apply()
        }
        return parsed
    }

    fun clearCore(
        context: Context,
        coreID: CoreID,
    ) {
        val prefs = catalogPrefs(context)
        if (prefs.contains(coreID.coreName)) {
            prefs.edit().remove(coreID.coreName).apply()
        }
    }

    private fun encodePayload(
        stamp: String,
        options: List<CatalogOptionDescriptor>,
    ): String {
        val array = JSONArray()
        options.forEach { option ->
            val valuesArr = JSONArray()
            option.values.forEach { valuesArr.put(it) }
            array.put(
                JSONObject().apply {
                    put(FIELD_KEY, option.key)
                    put(FIELD_NAME, option.name)
                    put(FIELD_DEFAULT, option.defaultValue)
                    put(FIELD_VALUES, valuesArr)
                },
            )
        }
        return JSONObject().apply {
            put(KEY_STAMP, stamp)
            put(KEY_OPTIONS, array)
        }.toString()
    }
}
