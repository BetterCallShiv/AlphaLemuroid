package com.swordfish.lemuroid.app.shared.coreoptions

import com.swordfish.lemuroid.lib.core.CoreVariable
import com.swordfish.libretrodroid.Variable
import java.io.Serializable

data class CoreOption(
    val variable: CoreVariable,
    val name: String,
    val optionValues: List<String>,
) : Serializable {
    companion object {
        fun fromLibretroDroidVariable(variable: Variable): CoreOption {
            val description = variable.description ?: throw IllegalArgumentException("Missing description")
            val separatorIndex = description.indexOf(';')
            if (separatorIndex <= 0) throw IllegalArgumentException("Invalid description format")
            val name = description.substring(0, separatorIndex).trim()
            val values =
                description.substring(separatorIndex + 1)
                    .trim()
                    .split('|')
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
            val key = variable.key ?: throw IllegalArgumentException("Missing variable key")
            val value = variable.value ?: values.firstOrNull() ?: throw IllegalArgumentException("Missing value")
            val coreVariable = CoreVariable(key, value)
            return CoreOption(coreVariable, name, values)
        }
    }
}
