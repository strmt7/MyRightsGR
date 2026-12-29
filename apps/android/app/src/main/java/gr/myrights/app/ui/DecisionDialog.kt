package gr.myrights.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * One scrollable reading order for a decision, including the actions.
 * A fixed title and button row can leave no space for the explanation in a
 * short window. Use AppAlertDialog for forms with their own scrolling inputs.
 */
@Composable
internal fun DecisionDialog(
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    text: (@Composable () -> Unit)? = null,
    confirmButton: @Composable () -> Unit,
    dismissButton: @Composable () -> Unit
) {
    val scroll = rememberScrollState()
    AppDialog(onDismissRequest, usePlatformDefaultWidth = false, decorFitsSystemWindows = false) {
        val surface = colors.surfaceContainerHigh
        val thumb = colors.primary.copy(alpha = .68f)
        Surface(
            modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 16.dp, vertical = 12.dp).widthIn(max = 480.dp).fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge, color = surface, contentColor = colors.onSurface
        ) {
            Column(
                Modifier.fillMaxWidth().testTag("decision").drawWithContent {
                    drawContent()
                    val distance = scroll.maxValue
                    if (distance <= 0 || distance == Int.MAX_VALUE || size.height == 0f) return@drawWithContent
                    val fade = minOf(20.dp.toPx(), size.height / 6f)
                    val clear = surface.copy(alpha = 0f)
                    if (scroll.canScrollForward) {
                        val top = size.height - fade
                        drawRect(Brush.verticalGradient(listOf(clear, surface), top, size.height),
                            Offset(0f, top), Size(size.width, fade))
                    }
                    if (scroll.canScrollBackward) {
                        drawRect(Brush.verticalGradient(listOf(surface, clear), 0f, fade), size = Size(size.width, fade))
                    }
                    val track = size.height - 2 * fade
                    val height = (track * size.height / (size.height + distance)).coerceIn(minOf(20.dp.toPx(), track), track)
                    val offset = fade + (track - height) * (scroll.value.toFloat() / distance)
                    drawRoundRect(thumb, Offset(size.width - 9.dp.toPx(), offset), Size(3.dp.toPx(), height),
                        CornerRadius(2.dp.toPx()))
                }.verticalScroll(scroll).padding(horizontal = 20.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(Modifier.semantics { heading() }) {
                    ProvideTextStyle(fonts.titleLarge, title)
                }
                if (text != null) ProvideTextStyle(fonts.bodyMedium.copy(color = colors.onSurfaceVariant), text)
                FlowRow(
                    Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(4.dp), itemVerticalAlignment = Alignment.CenterVertically
                ) {
                    dismissButton()
                    confirmButton()
                }
            }
        }
    }
}
