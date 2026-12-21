package com.swordfish.touchinput.radial.layouts.shared

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.swordfish.touchinput.radial.LocalLemuroidPadTheme
import com.swordfish.touchinput.radial.controls.LemuroidControlButton
import com.swordfish.touchinput.radial.ui.GlassSurface
import gg.padkit.PadKitScope
import gg.padkit.ids.Id

@Composable
internal fun PadKitScope.TouchKeypadPanel(
    rows: List<List<Pair<String, Int>>>,
    modifier: Modifier = Modifier,
) {
    val theme = LocalLemuroidPadTheme.current
    GlassSurface(
        modifier = modifier,
        cornerRadius = 16.dp,
        fillColor =
            if (theme.isOutlineOrGlass || theme.isFlat) {
                theme.compositeFill(false)
            } else {
                Color.Black.copy(alpha = 0.28f * theme.opacity.coerceIn(0f, 1f))
            },
        fillGradient = theme.compositeFillGradient(false),
        borderColor = theme.compositeBorder(false),
        borderGradient = theme.compositeBorderGradient(false),
        borderWidth = theme.level2BorderWidth,
        shadowColor = theme.level2Shadow,
        shadowWidth = theme.level2ShadowWidth,
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            val panelPadding = (maxWidth * 0.03f).coerceIn(3.dp, 8.dp)
            val gridGap = (maxWidth * 0.02f).coerceIn(2.dp, 5.dp)
            val availWidth = (maxWidth - panelPadding * 2 - gridGap * 2).coerceAtLeast(36.dp)
            val availHeight = (maxHeight - panelPadding * 2 - gridGap * 3).coerceAtLeast(48.dp)
            val cellSize = minOf(availWidth / 3f, availHeight / 4f).coerceAtLeast(12.dp)

            Column(
                modifier = Modifier.padding(panelPadding),
                verticalArrangement = Arrangement.spacedBy(gridGap, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                rows.forEach { row ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(gridGap, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        row.forEach { (label, keyCode) ->
                            LemuroidControlButton(
                                modifier = Modifier.size(cellSize),
                                id = Id.Key(keyCode),
                                label = label,
                            )
                        }
                    }
                }
            }
        }
    }
}
