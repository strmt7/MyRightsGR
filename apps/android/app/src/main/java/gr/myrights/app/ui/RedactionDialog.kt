package gr.myrights.app.ui

import android.graphics.Bitmap
import android.graphics.RectF
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

// A drag belongs to this preview. Only completed source-pixel bounds survive recreation.
private class MaskEditor(val width: Int, val height: Int, val areas: MutableList<RedactionArea>) {
    var dragging by mutableStateOf(false)
    val fullyCovered by derivedStateOf { areas.lastOrNull()?.coversAll == true }

    fun rectangles() = areas.map {
        RectF(it.x.startFraction, it.y.startFraction, it.x.endFraction, it.y.endFraction)
    }
}

/** The preview and the encrypted copy share the same source-pixel bounds. */
@Composable
fun RedactionDialog(
    bitmap: Bitmap,
    isGreek: Boolean,
    onDismiss: () -> Unit,
    onSaveCopy: (List<RectF>) -> Unit
) {
    RedactionDialog(bitmap, isGreek, null, onDismiss, onSaveCopy)
}

@Composable
internal fun RedactionDialog(
    bitmap: Bitmap,
    isGreek: Boolean,
    selection: RedactionSelection?,
    onDismiss: () -> Unit,
    onSaveCopy: (List<RectF>) -> Unit
) {
    val editor = remember(bitmap, selection) {
        MaskEditor(bitmap.width, bitmap.height, selection?.areas ?: mutableStateListOf())
    }
    PageDialog(if (isGreek) "Απόκρυψη στοιχείων" else tr("Hide details in a copy"), isGreek, onDismiss) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp)) {
            // Keep the image still and visible while scrolling through the edge controls.
            if (maxWidth >= 500.dp && maxWidth > maxHeight) {
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MaskPreview(bitmap, editor, isGreek, Modifier.weight(1f).fillMaxHeight())
                    MaskTools(editor, isGreek, onSaveCopy, Modifier.weight(1f).fillMaxHeight())
                }
            } else {
                val limit = minOf(maxHeight * 0.46f, 480.dp)
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    MaskPreview(bitmap, editor, isGreek, Modifier.fillMaxWidth().heightIn(max = limit))
                    MaskTools(editor, isGreek, onSaveCopy, Modifier.fillMaxWidth().weight(1f))
                }
            }
        }
    }
}

@Composable
private fun MaskPreview(bitmap: Bitmap, editor: MaskEditor, greek: Boolean, modifier: Modifier) {
    BoxWithConstraints(
        modifier.background(colors.secondaryContainer, MaterialTheme.shapes.large).padding(10.dp),
        contentAlignment = Alignment.Center
    ) {
        // Fit first, then draw the bitmap, gestures and overlay in exactly the same bounds.
        // An independent Fit inside this box could leave unselectable half-pixel margins.
        val ratio = bitmap.width.toFloat() / bitmap.height
        val w = minOf(maxWidth, maxHeight * ratio).coerceAtLeast(1.dp)
        val h = minOf(maxHeight, maxWidth / ratio).coerceAtLeast(1.dp)
        var pending by remember(editor, w, h) { mutableStateOf<RedactionArea?>(null) }
        Image(
            bitmap = remember(bitmap) { bitmap.asImageBitmap() },
            contentDescription = if (greek) "Εικόνα για επεξεργασία" else tr("Image to edit"),
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.size(w, h).background(Color.White)
                .drawWithContent {
                    drawContent()
                    editor.areas.forEach { drawMask(it) }
                    pending?.let { drawMask(it) }
                }
                .pointerInput(editor, w, h, editor.fullyCovered) {
                    if (editor.fullyCovered) return@pointerInput
                    var anchor = Offset.Zero
                    fun selection(end: Offset): RedactionArea? {
                        val x = RedactionSpan.fromDrag(anchor.x, end.x, size.width, editor.width) ?: return null
                        val y = RedactionSpan.fromDrag(anchor.y, end.y, size.height, editor.height) ?: return null
                        return RedactionArea(x, y)
                    }
                    fun reset() {
                        pending = null
                        editor.dragging = false
                    }
                    try {
                        detectDragGestures(
                            orientationLock = null,
                            onDragStart = { down, _, _ ->
                                // Use the initial touch even when a slow drag crosses touch slop later.
                                anchor = down.position
                                editor.dragging = true
                            },
                            onDrag = { change, _ -> pending = selection(change.position) },
                            onDragEnd = { up ->
                                selection(up.position)?.let { editor.areas.add(it) }
                                reset()
                            },
                            onDragCancel = { reset() }
                        )
                    } finally {
                        reset()
                    }
                }
        )
    }
}

private fun DrawScope.drawMask(area: RedactionArea) {
    drawRect(
        color = Color.Black,
        topLeft = Offset(area.x.startFraction * size.width, area.y.startFraction * size.height),
        size = Size(
            (area.x.endFraction - area.x.startFraction) * size.width,
            (area.y.endFraction - area.y.startFraction) * size.height
        )
    )
}

@Composable
private fun MaskTools(editor: MaskEditor, greek: Boolean, save: (List<RectF>) -> Unit, modifier: Modifier) {
    val areas = editor.areas
    val enabled = !editor.dragging
    val canAdd = enabled && !editor.fullyCovered
    var confirmClear by remember(editor) { mutableStateOf(false) }
    val saveButton: @Composable () -> Unit = {
        Primary(if (greek) "Αποθήκευση αντιγράφου" else tr("Save edited copy"),
            enabled = enabled && areas.isNotEmpty()) {
            if (!editor.dragging && areas.isNotEmpty()) save(editor.rectangles())
        }
    }
    BoxWithConstraints(modifier) {
        // At large font sizes or in very short windows the footer must scroll too.
        val pinSave = maxHeight >= 176.dp * LocalDensity.current.fontScale
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    if (greek) "Σύρετε το δάχτυλό σας πάνω στα στοιχεία που θέλετε να κρύψετε ή προσθέστε μια περιοχή και ρυθμίστε τα όριά της. Το πρωτότυπο παραμένει όπως είναι."
                    else tr("Drag over the details you want to hide, or add an area and adjust its edges. The original stays unchanged."),
                    style = fonts.bodyMedium, color = colors.onSurfaceVariant
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilledTonalButton(
                        onClick = { areas.add(RedactionArea.centered(editor.width, editor.height)) },
                        enabled = canAdd,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Icon(Icons.Outlined.Add, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (greek) "Νέα περιοχή" else tr("Add area"))
                    }
                    OutlinedButton(
                        onClick = { areas.add(RedactionArea.full(editor.width, editor.height)) },
                        enabled = canAdd,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                    ) { Text(if (greek) "Κάλυψη όλης της εικόνας" else tr("Cover all")) }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    itemVerticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (editor.fullyCovered) {
                            if (greek) "Καλύψατε όλη την εικόνα" else tr("Entire image covered")
                        } else {
                            if (greek) "Περιοχές · ${areas.size}" else tr("Areas · {0}", areas.size)
                        },
                        style = fonts.titleSmall, color = colors.primary,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                    )
                    TextButton(onClick = { areas.removeLastOrNull() }, enabled = enabled && areas.isNotEmpty()) {
                        Text(if (greek) "Αναίρεση" else tr("Undo"))
                    }
                    TextButton(onClick = { confirmClear = true }, enabled = enabled && areas.isNotEmpty()) {
                        Text(if (greek) "Αφαίρεση όλων" else tr("Clear"))
                    }
                }
                val last = areas.lastOrNull()
                if (last != null) {
                    Panel {
                        Text(if (greek) "Ρύθμιση της τελευταίας περιοχής" else tr("Adjust the last area"),
                            style = fonts.titleMedium, modifier = Modifier.semantics { heading() })
                        Text(
                            if (greek) "Οι αποστάσεις μετρώνται από την πάνω αριστερή γωνία. Με κάθε πάτημα στο − ή στο + μετακινείτε το όριο κατά ένα πίξελ."
                            else tr("Distances are measured from the top left corner. Tap − or + to move an edge by one pixel."),
                            style = fonts.bodySmall, color = colors.onSurfaceVariant
                        )
                        val index = areas.lastIndex
                        fun update(transform: (RedactionArea) -> RedactionArea) {
                            if (!editor.dragging && areas.lastIndex == index) areas[index] = transform(areas[index])
                        }
                        EdgeControl(if (greek) "Αριστερό όριο" else tr("Left edge"), greek,
                            last.x.start, last.x.startRange, enabled) { px -> update { it.copy(x = it.x.withStart(px)) } }
                        EdgeControl(if (greek) "Δεξί όριο" else tr("Right edge"), greek,
                            last.x.end, last.x.endRange, enabled) { px -> update { it.copy(x = it.x.withEnd(px)) } }
                        EdgeControl(if (greek) "Πάνω όριο" else tr("Top edge"), greek,
                            last.y.start, last.y.startRange, enabled) { px -> update { it.copy(y = it.y.withStart(px)) } }
                        EdgeControl(if (greek) "Κάτω όριο" else tr("Bottom edge"), greek,
                            last.y.end, last.y.endRange, enabled) { px -> update { it.copy(y = it.y.withEnd(px)) } }
                    }
                }
                if (!pinSave) saveButton()
            }
            if (pinSave) saveButton()
        }
    }
    if (confirmClear) {
        AppAlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(if (greek) "Να αφαιρεθούν όλες οι περιοχές;" else tr("Remove all areas?")) },
            confirmButton = {
                TextButton(onClick = { areas.clear(); confirmClear = false }) {
                    Text(if (greek) "Αφαίρεση όλων" else tr("Remove all"))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text(if (greek) "Άκυρο" else tr("Cancel")) }
            }
        )
    }
}

@Composable
private fun EdgeControl(
    label: String,
    greek: Boolean,
    position: Int,
    range: IntRange,
    enabled: Boolean,
    change: (Int) -> Unit
) {
    Column {
        val distance = if (greek) "$position πίξελ" else if (position == 1) tr("1 pixel") else tr("{0} pixels", position)
        Text("$label · $distance", style = fonts.labelLarge)
        // Keep the row in place if the opposite edge moves to within one pixel of the border.
        // Use in-memory slider state so changing areas, undo and the step buttons share one value.
        val slider = remember(range) {
            SliderState(
                value = position.toFloat(),
                trackRange = range.first.toFloat()..maxOf(range.first + 1, range.last).toFloat()
            )
        }
        SideEffect { slider.value = position.toFloat() }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { change(position - 1) }, enabled = enabled && position > range.first,
                modifier = Modifier.semantics { stateDescription = distance }) {
                Icon(Icons.Outlined.Remove, if (greek) "$label, μείωση κατά ένα πίξελ" else tr("{0}, decrease by one pixel", label))
            }
            Slider(
                state = slider,
                onValueChange = { if (it.isFinite()) change(it.roundToInt()) },
                enabled = enabled && range.first < range.last,
                modifier = Modifier.weight(1f).semantics {
                    contentDescription = label
                    stateDescription = distance
                }
            )
            IconButton(onClick = { change(position + 1) }, enabled = enabled && position < range.last,
                modifier = Modifier.semantics { stateDescription = distance }) {
                Icon(Icons.Outlined.Add, if (greek) "$label, αύξηση κατά ένα πίξελ" else tr("{0}, increase by one pixel", label))
            }
        }
    }
}
