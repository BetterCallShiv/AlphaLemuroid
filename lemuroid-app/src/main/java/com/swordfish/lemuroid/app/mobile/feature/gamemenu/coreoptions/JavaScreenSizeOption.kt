package com.swordfish.lemuroid.app.mobile.feature.gamemenu.coreoptions

import android.app.Activity
import android.content.SharedPreferences
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.alorma.compose.settings.storage.base.SettingValueState
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidInputDialog
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.showMaterialDialog
import com.swordfish.lemuroid.app.mobile.shared.controller.trackControllerTextInputFocus
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsList

object JavaCustomScreenSize {
    const val MIN = 64
    const val MAX = 1024
    private val SIZE_REGEX = Regex("(\\d{2,4})x(\\d{2,4})")

    fun parse(value: String): Pair<String, String>? =
        SIZE_REGEX.matchEntire(value)
            ?.destructured
            ?.let { (width, height) -> width to height }
            ?.takeIf { isValidSide(it.first) && isValidSide(it.second) }

    fun isValidSide(side: String): Boolean = side.toIntOrNull() in MIN..MAX

    fun customValueOf(
        value: String?,
        listedValues: List<String>,
    ): String? = value?.takeIf { it !in listedValues && parse(it) != null }
}

@Composable
fun JavaScreenSizeOption(
    prefs: SharedPreferences,
    prefKey: String,
    fallbackValue: String,
    listedValues: List<String>,
    listedItems: List<String>,
    enabled: Boolean,
    title: @Composable () -> Unit,
    subtitle: (@Composable () -> Unit)?,
) {
    var currentValue by remember(prefs, prefKey, fallbackValue) {
        mutableStateOf(readCoreOptionValue(prefs, prefKey) ?: fallbackValue)
    }
    var isDialogOpen by rememberSaveable { mutableStateOf(false) }
    val customValue = JavaCustomScreenSize.customValueOf(currentValue, listedValues)
    val values = listedValues + listOfNotNull(customValue)
    val storeValue: (String) -> Unit = { value ->
        prefs.edit().putString(prefKey, value).apply()
        currentValue = value
    }

    LemuroidSettingsList(
        enabled = enabled,
        title = title,
        items = listedItems + listOfNotNull(customValue) + stringResource(R.string.java_screen_size_custom),
        state =
            object : SettingValueState<Int> {
                override var value: Int
                    get() = values.indexOf(currentValue).coerceAtLeast(0)
                    set(index) {
                        values.getOrNull(index)?.let(storeValue)
                    }

                override fun reset() = storeValue(fallbackValue)
            },
        useSelectedValueAsSubtitle = enabled,
        subtitle = subtitle,
        onItemSelected = { index, _ -> if (index == values.size) isDialogOpen = true },
    )

    if (isDialogOpen) {
        JavaScreenSizeDialog(
            currentValue = currentValue,
            onDismiss = { isDialogOpen = false },
            onConfirm = { value ->
                storeValue(value)
                isDialogOpen = false
            },
        )
    }
}

@Composable
private fun JavaScreenSizeDialog(
    currentValue: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val input = rememberSaveable(saver = JavaScreenSizeInput.SAVER) { JavaScreenSizeInput(currentValue) }
    val confirm: () -> Unit = { input.submit()?.let(onConfirm) }
    LemuroidInputDialog(
        title = stringResource(R.string.java_screen_size_title),
        onDismiss = onDismiss,
        onConfirm = confirm,
        content = { JavaScreenSizeFields(input, onDone = confirm) },
    )
}

fun Activity.showJavaScreenSizeDialog(
    currentValue: String,
    onConfirm: (String) -> Unit,
) {
    val input = JavaScreenSizeInput(currentValue)
    var dismissDialog = {}
    val confirm: () -> Unit = {
        input.submit()?.let {
            onConfirm(it)
            dismissDialog()
        }
    }
    val dialog =
        showMaterialDialog(
            title = { Text(text = stringResource(R.string.java_screen_size_title)) },
            text = { JavaScreenSizeFields(input, onDone = confirm) },
            confirmButton = {
                TextButton(onClick = confirm) {
                    Text(text = stringResource(R.string.ok))
                }
            },
            dismissButton = { dismiss ->
                TextButton(onClick = dismiss) {
                    Text(text = stringResource(R.string.cancel))
                }
            },
        )
    dismissDialog = { dialog.dismiss() }
}

private class JavaScreenSizeInput(currentValue: String) {
    var width by mutableStateOf(JavaCustomScreenSize.parse(currentValue)?.first.orEmpty())
    var height by mutableStateOf(JavaCustomScreenSize.parse(currentValue)?.second.orEmpty())
    var isChecked by mutableStateOf(false)

    fun isWrong(side: String): Boolean = isChecked && !JavaCustomScreenSize.isValidSide(side)

    fun submit(): String? {
        isChecked = true
        if (isWrong(width) || isWrong(height)) return null
        return "${width.toInt()}x${height.toInt()}"
    }

    companion object {
        val SAVER: Saver<JavaScreenSizeInput, Any> =
            listSaver(
                save = { listOf(it.width, it.height, it.isChecked.toString()) },
                restore = { (width, height, isChecked) ->
                    JavaScreenSizeInput("").also {
                        it.width = width
                        it.height = height
                        it.isChecked = isChecked.toBoolean()
                    }
                },
            )
    }
}

@Composable
private fun JavaScreenSizeFields(
    input: JavaScreenSizeInput,
    onDone: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        JavaScreenSideField(
            value = input.width,
            onValueChange = { input.width = it },
            label = stringResource(R.string.java_screen_size_width),
            isWrong = input.isWrong(input.width),
            imeAction = ImeAction.Next,
            keyboardActions = KeyboardActions.Default,
            modifier = Modifier.weight(1f).focusRequester(focusRequester),
        )
        JavaScreenSideField(
            value = input.height,
            onValueChange = { input.height = it },
            label = stringResource(R.string.java_screen_size_height),
            isWrong = input.isWrong(input.height),
            imeAction = ImeAction.Done,
            keyboardActions = KeyboardActions(onDone = { onDone() }),
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun JavaScreenSideField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    isWrong: Boolean,
    imeAction: ImeAction,
    keyboardActions: KeyboardActions,
    modifier: Modifier,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { typed -> onValueChange(typed.filter { it in '0'..'9' }.take(4)) },
        label = { Text(text = label) },
        isError = isWrong,
        supportingText =
            if (isWrong) {
                { Text(text = stringResource(R.string.java_screen_size_error, JavaCustomScreenSize.MIN, JavaCustomScreenSize.MAX)) }
            } else {
                null
            },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = imeAction),
        keyboardActions = keyboardActions,
        modifier = modifier.trackControllerTextInputFocus(),
    )
}
