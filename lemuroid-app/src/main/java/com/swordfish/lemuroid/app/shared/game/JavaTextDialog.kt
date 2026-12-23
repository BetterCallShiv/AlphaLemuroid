package com.swordfish.lemuroid.app.shared.game

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidInputDialog
import com.swordfish.lemuroid.app.mobile.shared.controller.trackControllerTextInputFocus
import com.swordfish.libretrodroid.CoreEvent

@Composable
fun JavaTextDialog(
    request: CoreEvent.TextRequest,
    onClose: (String?) -> Unit,
) {
    val rules = remember(request) { JavaTextRules(request.constraints, request.maxLength, request.multiline, request.text) }
    var value by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(fieldValueOf(request.text)) }
    var isEdited by rememberSaveable { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(request.text) {
        if (!isEdited) value = fieldValueOf(request.text)
    }

    LemuroidInputDialog(
        title = stringResource(R.string.java_text_title),
        onDismiss = { onClose(null) },
        onConfirm = { onClose(value.text) },
        content = { isCompactHeight ->
            val counter = "${value.text.length}/${request.maxLength}"
            val keyboard = LocalSoftwareKeyboardController.current
            val isWindowFocused = LocalWindowInfo.current.isWindowFocused
            LaunchedEffect(isWindowFocused) {
                if (isWindowFocused) {
                    runCatching { focusRequester.requestFocus() }
                    keyboard?.show()
                }
            }
            OutlinedTextField(
                value = value,
                onValueChange = { typed ->
                    val (text, cursor) = rules.accept(value.text, typed.text, typed.selection.end) ?: return@OutlinedTextField
                    isEdited = isEdited || text != value.text
                    value = if (text == typed.text) typed else TextFieldValue(text, TextRange(cursor))
                },
                singleLine = rules.isSingleLine,
                maxLines = if (rules.isSingleLine) 1 else if (isCompactHeight) 2 else 6,
                visualTransformation =
                    if (rules.isPassword) PasswordVisualTransformation() else VisualTransformation.None,
                keyboardOptions =
                    KeyboardOptions(
                        keyboardType = keyboardTypeOf(rules),
                        imeAction = if (rules.isSingleLine) ImeAction.Done else ImeAction.Default,
                    ),
                keyboardActions = KeyboardActions(onDone = { onClose(value.text) }),
                suffix = if (isCompactHeight) { { Text(text = counter) } } else { null },
                supportingText =
                    if (isCompactHeight) {
                        null
                    } else {
                        {
                            Text(
                                text = counter,
                                textAlign = TextAlign.End,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    },
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .trackControllerTextInputFocus(),
            )
        },
    )
}

private fun fieldValueOf(text: String) = TextFieldValue(text, TextRange(text.length))

private fun keyboardTypeOf(rules: JavaTextRules): KeyboardType =
    when (rules.kind) {
        JavaTextRules.KIND_NUMERIC -> if (rules.isPassword) KeyboardType.NumberPassword else KeyboardType.Number
        JavaTextRules.KIND_PHONE_NUMBER -> KeyboardType.Phone
        JavaTextRules.KIND_DECIMAL -> KeyboardType.Decimal
        JavaTextRules.KIND_EMAIL -> KeyboardType.Email
        JavaTextRules.KIND_URL -> KeyboardType.Uri
        else -> if (rules.isPassword) KeyboardType.Password else KeyboardType.Text
    }
