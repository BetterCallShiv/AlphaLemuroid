package com.swordfish.lemuroid.app.mobile.feature.settings.about

import android.content.Context
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidAlertDialog
import com.swordfish.lemuroid.lib.updater.AvailableAppUpdate
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

private const val LINK_ANNOTATION_TAG = "release_note_url"

@Composable
fun AppUpdateDialog(
    update: AvailableAppUpdate,
    onDismiss: () -> Unit,
    onUpdateClick: () -> Unit,
    onSkipClick: () -> Unit,
) {
    val context = LocalContext.current
    val screenHeightDp = LocalConfiguration.current.screenHeightDp
    val changelogMaxHeightDp = remember(screenHeightDp) { (screenHeightDp * 0.36f).coerceIn(140f, 300f).dp }
    val blocks = remember(update.changelog) { ReleaseNotesParser.parse(update.changelog) }
    val scrollState = rememberScrollState()
    val cardColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    val metadataText = remember(update.apkSizeBytes, update.publishedAt) {
        buildMetadataText(context, update.apkSizeBytes, update.publishedAt)
    }

    LemuroidAlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.fillMaxWidth(0.92f).widthIn(max = 420.dp),
        icon = {
            Icon(
                imageVector = Icons.Outlined.SystemUpdate,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        title = {
            Text(text = update.title.ifBlank { stringResource(id = R.string.updater_dialog_title) })
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Text(
                            text =
                                stringResource(
                                    id = R.string.updater_dialog_version_transition,
                                    update.currentVersion,
                                    update.latestVersion,
                                ),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }

                    metadataText?.let { meta ->
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(id = R.string.updater_dialog_changelog_label),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.primary,
                )

                Surface(
                    color = cardColor,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 80.dp, max = changelogMaxHeightDp)
                                    .verticalScroll(scrollState)
                                    .padding(12.dp),
                        ) {
                            if (blocks.isEmpty()) {
                                Text(
                                    text = stringResource(id = R.string.updater_dialog_changelog_empty),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else {
                                ReleaseNotesContent(blocks = blocks, context = context)
                            }
                        }

                        if (scrollState.canScrollForward) {
                            Box(
                                modifier =
                                    Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .height(20.dp)
                                        .background(
                                            Brush.verticalGradient(
                                                colors = listOf(Color.Transparent, MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f)),
                                            ),
                                        ),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    openExternalUri(context, update.releaseUrl)
                    onUpdateClick()
                },
            ) {
                Text(text = stringResource(id = R.string.updater_action_update))
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onSkipClick) {
                    Text(text = stringResource(id = R.string.updater_action_skip))
                }
                TextButton(onClick = onDismiss) {
                    Text(text = stringResource(id = R.string.updater_action_later))
                }
            }
        },
    )
}

@Composable
private fun ReleaseNotesContent(
    blocks: List<ReleaseNoteBlock>,
    context: Context,
) {
    blocks.forEachIndexed { index, block ->
        if (index > 0) {
            val topGap =
                when {
                    block is ReleaseNoteBlock.Heading -> 10.dp
                    block is ReleaseNoteBlock.Divider -> 8.dp
                    block is ReleaseNoteBlock.BulletItem && block.indentLevel > 0 -> 3.dp
                    block is ReleaseNoteBlock.NumberedItem && block.indentLevel > 0 -> 3.dp
                    else -> 6.dp
                }
            Spacer(modifier = Modifier.height(topGap))
        }

        when (block) {
            is ReleaseNoteBlock.Heading -> {
                ReleaseNoteInlineText(
                    text = block.text,
                    style =
                        if (block.level <= 1) {
                            MaterialTheme.typography.titleSmall
                        } else {
                            MaterialTheme.typography.labelLarge
                        },
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                    onLinkClick = { url -> openExternalUri(context, url) },
                )
            }

            is ReleaseNoteBlock.BulletItem -> {
                val startIndent = (block.indentLevel * 16).dp
                val bulletGlyph =
                    when (block.indentLevel) {
                        0 -> "\u2022"
                        1 -> "\u25E6"
                        else -> "\u25AA"
                    }
                val bulletColor =
                    if (block.indentLevel == 0) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = startIndent),
                    verticalAlignment = Alignment.Top,
                ) {
                    Text(
                        text = bulletGlyph,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = bulletColor,
                        modifier = Modifier.width(14.dp),
                    )
                    ReleaseNoteInlineText(
                        text = block.text,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                        onLinkClick = { url -> openExternalUri(context, url) },
                    )
                }
            }

            is ReleaseNoteBlock.NumberedItem -> {
                val startIndent = (block.indentLevel * 16).dp
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = startIndent),
                    verticalAlignment = Alignment.Top,
                ) {
                    Text(
                        text = "${block.number}.",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.widthIn(min = 20.dp).padding(end = 4.dp),
                    )
                    ReleaseNoteInlineText(
                        text = block.text,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                        onLinkClick = { url -> openExternalUri(context, url) },
                    )
                }
            }

            is ReleaseNoteBlock.Quote -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                ) {
                    Box(
                        modifier =
                            Modifier
                                .width(3.dp)
                                .heightIn(min = 16.dp)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    ReleaseNoteInlineText(
                        text = block.text,
                        style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                        onLinkClick = { url -> openExternalUri(context, url) },
                    )
                }
            }

            ReleaseNoteBlock.Divider -> {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                )
            }

            is ReleaseNoteBlock.Paragraph -> {
                ReleaseNoteInlineText(
                    text = block.text,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    onLinkClick = { url -> openExternalUri(context, url) },
                )
            }
        }
    }
}

@Composable
private fun ReleaseNoteInlineText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    fontWeight: FontWeight? = null,
    onLinkClick: (String) -> Unit,
) {
    val linkColor = MaterialTheme.colorScheme.primary
    val codeBackground = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.85f)
    val annotated =
        remember(text, linkColor, codeBackground) {
            buildReleaseNoteAnnotatedString(
                text = text,
                linkColor = linkColor,
                codeBackground = codeBackground,
            )
        }
    val hasLinks =
        remember(annotated) {
            annotated.getStringAnnotations(LINK_ANNOTATION_TAG, 0, annotated.length).isNotEmpty()
        }
    var layoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }

    val clickModifier =
        if (hasLinks) {
            Modifier.pointerInput(annotated) {
                detectTapGestures { offset ->
                    val layout = layoutResult ?: return@detectTapGestures
                    val position = layout.getOffsetForPosition(offset)
                    annotated
                        .getStringAnnotations(LINK_ANNOTATION_TAG, position, position)
                        .firstOrNull()
                        ?.let { annotation -> onLinkClick(annotation.item) }
                }
            }
        } else {
            Modifier
        }

    Text(
        text = annotated,
        style = LocalTextStyle.current.merge(style).copy(color = color, fontWeight = fontWeight ?: style.fontWeight),
        onTextLayout = { layoutResult = it },
        modifier = modifier.then(clickModifier),
    )
}

private fun buildReleaseNoteAnnotatedString(
    text: String,
    linkColor: Color,
    codeBackground: Color,
): AnnotatedString {
    val spans = ReleaseNotesParser.parseInline(text)
    return buildAnnotatedString {
        for (span in spans) {
            when (span) {
                is ReleaseNoteSpan.Text -> append(span.value)
                is ReleaseNoteSpan.Bold -> {
                    val start = length
                    append(span.value)
                    addStyle(SpanStyle(fontWeight = FontWeight.SemiBold), start, length)
                }
                is ReleaseNoteSpan.Italic -> {
                    val start = length
                    append(span.value)
                    addStyle(SpanStyle(fontStyle = FontStyle.Italic), start, length)
                }
                is ReleaseNoteSpan.Code -> {
                    val start = length
                    append(" ${span.value} ")
                    addStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            background = codeBackground,
                        ),
                        start,
                        length,
                    )
                }
                is ReleaseNoteSpan.Link -> {
                    val start = length
                    append(span.label)
                    addStyle(
                        SpanStyle(
                            color = linkColor,
                            fontWeight = FontWeight.Medium,
                            textDecoration = TextDecoration.Underline,
                        ),
                        start,
                        length,
                    )
                    addStringAnnotation(
                        tag = LINK_ANNOTATION_TAG,
                        annotation = span.url,
                        start = start,
                        end = length,
                    )
                }
            }
        }
    }
}

private fun buildMetadataText(
    context: Context,
    apkSizeBytes: Long?,
    publishedAt: String?,
): String? {
    val parts = mutableListOf<String>()
    apkSizeBytes?.let { bytes ->
        val formattedSize = Formatter.formatShortFileSize(context, bytes)
        parts += context.getString(R.string.updater_dialog_apk_size, formattedSize)
    }
    formatPublishedDate(publishedAt)?.let { formattedDate ->
        parts += formattedDate
    }
    return if (parts.isEmpty()) null else parts.joinToString(" • ")
}

private fun formatPublishedDate(publishedAt: String?): String? {
    val raw = publishedAt?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val patterns = listOf("yyyy-MM-dd'T'HH:mm:ss'Z'", "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", "yyyy-MM-dd")
    for (pattern in patterns) {
        val parsed =
            runCatching {
                SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }.parse(raw)
            }.getOrNull()
        if (parsed != null) {
            return DateFormat.getDateInstance(DateFormat.MEDIUM).format(parsed)
        }
    }
    return null
}
