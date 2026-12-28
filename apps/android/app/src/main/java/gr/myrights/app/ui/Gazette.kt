package gr.myrights.app.ui

import java.io.DataInputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.time.LocalDate

/** An index of publications. None of these fields describes applicability or legal effect. */
internal data class GazetteLaw(
    val number: Int, val published: LocalDate, val issue: Int, val page: Int, val pages: Int
) {
    val citation get() = "$number/" + published.year
    val link get() = "https://api.et.gr/apiFEK/1/" + published.year + "/$issue/pdf#page=$page"
}

internal class Gazette private constructor(
    val cutoff: LocalDate, private val entries: List<GazetteLaw>
) {
    val first get() = entries.first().number
    val last get() = entries.last().number
    val firstCitation get() = entries.first().citation
    val lastCitation get() = entries.last().citation
    val size get() = entries.size
    private val newestFirst = entries.asReversed()

    fun find(key: String): GazetteLaw? {
        val (number, year) = exact.matchEntire(key.trim())?.destructured ?: return null
        return entries.getOrNull(number.toInt() - first)?.takeIf { it.published.year == year.toInt() }
    }

    /** Match a whole law number, law/year, publication year or date. Never
     * join a number on one row with a date on another or search in PDF text. */
    fun search(query: String): List<GazetteLaw> {
        val raw = query.trim()
        if (raw.isEmpty()) return newestFirst
        val stripped = if (lawPrefix.find(raw)?.range?.first == 0) lawPrefix.replaceFirst(raw, "").trim() else raw
        val explicit = stripped != raw
        find(stripped)?.let { return listOf(it) }
        if (single.matches(stripped)) {
            val value = stripped.toInt()
            val law = entries.getOrNull(value - first)
            if (explicit || value !in 1975..cutoff.year) return listOfNotNull(law)
            // A bare year can itself also be a law number.
            return newestFirst.filter { it.published.year == value || it == law }
        }
        if (explicit) return emptyList()
        val day = dateKey(raw) ?: return emptyList()
        return newestFirst.filter { it.published == day }
    }

    private fun dateKey(raw: String): LocalDate? {
        val values = (dayFirst.matchEntire(raw) ?: isoDate.matchEntire(raw))?.groupValues ?: return null
        val parts = values.drop(1).map(String::toInt)
        val (d, m, y) = if (values[1].length == 4) parts.reversed() else parts
        return try { LocalDate.of(y, m, d) } catch (_: java.time.DateTimeException) { null }
    }

    companion object {
        private val single = Regex("""[1-9][0-9]{0,4}""")
        private val exact = Regex("""([1-9][0-9]{0,4})\s*/\s*([0-9]{4})""")
        private val dayFirst = Regex("""([0-9]{1,2})[./-]([0-9]{1,2})[./-]([0-9]{4})""")
        private val isoDate = Regex("""([0-9]{4})-([0-9]{2})-([0-9]{2})""")
        private const val HEADER = 20
        private const val ENTRY = 10
        private const val PROOF = 32
        private const val MAX_NUMBER = 99_999
        private fun day(value: Int): LocalDate =
            LocalDate.of(value / 10_000, value / 100 % 100, value % 100).also {
                require(it.year in 1975..2099)
            }

        // Match tools/ingest/export_gazette.py. The last hash detects transfer
        // damage. Only the archive check can establish publication provenance.
        fun read(input: InputStream): Gazette {
            val data = DataInputStream(input.buffered())
            val header = ByteArray(HEADER).also(data::readFully)
            val h = ByteBuffer.wrap(header)
            require(ByteArray(8).also { h.get(it) }.contentEquals("MRGFEK1\n".toByteArray()))
            val cutoff = day(h.int)
            val first = h.int
            val count = h.int
            require(first in 1..MAX_NUMBER && count in 1..MAX_NUMBER - first + 1)
            val body = ByteArray(count * ENTRY + PROOF).also(data::readFully)
            val expected = ByteArray(32).also(data::readFully)
            require(data.read() == -1)
            val digest = MessageDigest.getInstance("SHA-256")
            digest.update(header)
            require(MessageDigest.isEqual(digest.digest(body), expected))

            val buffer = ByteBuffer.wrap(body)
            val sheets = HashMap<Int, Pair<LocalDate, Int>>()
            val locations = HashSet<Long>()
            val rows = List(count) { index ->
                val published = day(buffer.int)
                val issue = buffer.short.toInt() and 0xffff
                val page = buffer.short.toInt() and 0xffff
                val pages = buffer.short.toInt() and 0xffff
                require(published <= cutoff && issue > 0 && page in 1..pages)
                val key = (published.year shl 16) or issue
                val sheet = published to pages
                require(sheets.getOrPut(key) { sheet } == sheet)
                require(locations.add((key.toLong() shl 16) or page.toLong()))
                GazetteLaw(first + index, published, issue, page, pages)
            }
            return Gazette(cutoff, rows)
        }
    }
}
