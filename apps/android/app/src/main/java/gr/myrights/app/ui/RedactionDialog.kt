package gr.myrights.app.ui

import android.graphics.Bitmap
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

/**
 * Copy-safe redaction dialog (Pro feature).
 * User drags opaque black rectangles over sensitive fields (e.g., AFM, AMKA, third-party faces/names).
 * Original encrypted evidence file is NEVER modified.
 */
@Composable
fun RedactionDialog(
    bitmap: Bitmap,
    isGreek: Boolean,
    onDismiss: () -> Unit,
    onSaveCopy: (List<RectF>) -> Unit
) {
    val boxes = remember { mutableStateListOf<RectF>() }
    var dragStart by remember { mutableStateOf<Offset?>(null) }
    var dragEnd by remember { mutableStateOf<Offset?>(null) }
    var canvasSize by remember { mutableStateOf(IntSize(1, 1)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (isGreek) "Απόκρυψη Δεδομένων (Αντίγραφο)" else "Redact Copy (Original Untouched)")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (isGreek) "Σύρετε πάνω στην εικόνα για να καλύψετε ευαίσθητα στοιχεία. Το πρωτότυπο παραμένει ανέπαφο."
                    else "Drag over the image to black out sensitive info. Your original encrypted file stays untouched.",
                    style = MaterialTheme.typography.bodySmall
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp)
                        .background(Color.Black)
                        .onSizeChanged { canvasSize = it }
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { pos ->
                                    dragStart = pos
                                    dragEnd = pos
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    dragEnd = change.position
                                },
                                onDragEnd = {
                                    val s = dragStart
                                    val e = dragEnd
                                    if (s != null && e != null && canvasSize.width > 0 && canvasSize.height > 0) {
                                        val left = (minOf(s.x, e.x) / canvasSize.width).coerceIn(0f, 1f)
                                        val top = (minOf(s.y, e.y) / canvasSize.height).coerceIn(0f, 1f)
                                        val right = (maxOf(s.x, e.x) / canvasSize.width).coerceIn(0f, 1f)
                                        val bottom = (maxOf(s.y, e.y) / canvasSize.height).coerceIn(0f, 1f)
                                        if (right - left > 0.01f && bottom - top > 0.01f) {
                                            boxes.add(RectF(left, top, right, bottom))
                                        }
                                    }
                                    dragStart = null
                                    dragEnd = null
                                }
                            )
                        }
                ) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = if (isGreek) "Εικόνα προς απόκρυψη" else "Image to redact",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.FillBounds
                    )
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        boxes.forEach { r ->
                            drawRect(
                                color = Color.Black,
                                topLeft = Offset(r.left * size.width, r.top * size.height),
                                size = Size((r.right - r.left) * size.width, (r.bottom - r.top) * size.height)
                            )
                        }
                        val s = dragStart
                        val e = dragEnd
                        if (s != null && e != null) {
                            drawRect(
                                color = Color.Black.copy(alpha = 0.65f),
                                topLeft = Offset(minOf(s.x, e.x), minOf(s.y, e.y)),
                                size = Size(kotlin.math.abs(e.x - s.x), kotlin.math.abs(e.y - s.y))
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { if (boxes.isNotEmpty()) boxes.removeAt(boxes.lastIndex) }) {
                        Text(if (isGreek) "Αναίρεση" else "Undo")
                    }
                    TextButton(onClick = { boxes.clear() }) {
                        Text(if (isGreek) "Καθαρισμός" else "Clear")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSaveCopy(boxes.toList()) },
                enabled = boxes.isNotEmpty()
            ) {
                Text(if (isGreek) "Αποθήκευση Αντιγράφου" else "Save Redacted Copy")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isGreek) "Άκυρο" else "Cancel")
            }
        }
    )
}
