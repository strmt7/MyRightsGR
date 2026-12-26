package gr.myrights.app.ui

import kotlin.math.ceil
import kotlin.math.floor

/** Source pixel boundaries, with an exclusive end. Even the smallest area covers a pixel. */
internal data class RedactionSpan(val start: Int, val end: Int, val pixels: Int) {
    init {
        require(start >= 0 && start < end && end <= pixels)
    }

    val startRange get() = 0 until end
    val endRange get() = (start + 1)..pixels
    val startFraction get() = start.toFloat() / pixels
    val endFraction get() = end.toFloat() / pixels

    fun withStart(value: Int) = copy(start = value.coerceIn(startRange))
    fun withEnd(value: Int) = copy(end = value.coerceIn(endRange))

    companion object {
        fun centered(pixels: Int) = RedactionSpan(pixels / 4, pixels - pixels / 4, pixels)

        fun fromDrag(a: Float, b: Float, preview: Int, pixels: Int): RedactionSpan? {
            if (preview <= 0 || pixels <= 0 || !a.isFinite() || !b.isFinite()) return null
            val low = minOf(a, b).toDouble().coerceIn(0.0, preview.toDouble())
            val high = maxOf(a, b).toDouble().coerceIn(0.0, preview.toDouble())
            if (low == high) return null
            // Round outward so a partially selected source pixel is covered in the PNG.
            return RedactionSpan(
                floor(low * pixels / preview).toInt(),
                ceil(high * pixels / preview).toInt(),
                pixels
            )
        }
    }
}

internal data class RedactionArea(val x: RedactionSpan, val y: RedactionSpan) {
    val coversAll get() = x.start == 0 && y.start == 0 && x.end == x.pixels && y.end == y.pixels

    companion object {
        fun centered(width: Int, height: Int) =
            RedactionArea(RedactionSpan.centered(width), RedactionSpan.centered(height))

        fun full(width: Int, height: Int) =
            RedactionArea(RedactionSpan(0, width, width), RedactionSpan(0, height, height))
    }
}
