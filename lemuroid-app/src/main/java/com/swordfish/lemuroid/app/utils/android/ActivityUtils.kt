package com.swordfish.lemuroid.app.utils.android

import android.app.Activity
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.showMaterialDialog

// TODO COMPOSE... How do they look in the post compose world?
fun Activity.displayErrorDialog(
    messageId: Int,
    actionLabelId: Int,
    action: () -> Unit,
) {
    displayErrorDialog(resources.getString(messageId), resources.getString(actionLabelId), action)
}

fun Activity.displayErrorDialog(
    message: String,
    actionLabel: String,
    action: () -> Unit,
) {
    showMaterialDialog(
        cancelable = false,
        text = {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = { dismiss ->
            Button(
                onClick = {
                    dismiss()
                    action()
                },
            ) {
                Text(text = actionLabel)
            }
        },
    )
}
