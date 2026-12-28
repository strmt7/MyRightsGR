package gr.myrights.app.export

import gr.myrights.app.ui.tr
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import gr.myrights.app.security.PortableBackup
import gr.myrights.app.security.VaultStore
import gr.myrights.app.ui.display
import gr.myrights.domain.*
import kotlinx.serialization.json.*
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.time.Instant
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Write directly to the document chosen by the user. No shared plaintext cache. */
object PdfExporter {
    private val json = Json { encodeDefaults = true }

    fun writePdf(
        out: OutputStream, record: CaseRecord, procedure: ProcedureRecord?, authority: AuthorityRecord?,
        draft: String, greek: Boolean
    ) = renderPdf(out, record, procedure, authority, draft, greek, emptyList())

    private fun renderPdf(
        out: OutputStream, record: CaseRecord, procedure: ProcedureRecord?, authority: AuthorityRecord?,
        draft: String, greek: Boolean, redacted: List<EvidenceItem>
    ) {
        val body = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 11f; color = Color.BLACK }
        val heading = Paint(body).apply { textSize = 14f; color = Color.rgb(5, 76, 72); isFakeBoldText = true }
        val small = Paint(body).apply { textSize = 8f; color = Color.DKGRAY }
        val document = PdfDocument()
        try {
            var number = 0
            var y = 0f
            fun start(): PdfDocument.Page {
                val page = document.startPage(PdfDocument.PageInfo.Builder(595, 842, ++number).create())
                val title = if (greek) "Δικαιώματα • Σύνοψη υπόθεσης" else tr("MyRightsGR • Case summary")
                page.canvas.drawText("$title   /   $number", 40f, 48f, heading)
                page.canvas.drawText("x-myrightsgr-origin: ${record.origin} | catalog=${record.catalogVersion} | EU 2024/1689 Art. 50", 40f, 799f, small)
                if (number == 1) page.canvas.drawText(if (greek) "Ιδιωτική εφαρμογή • Δεν παρέχει νομικές συμβουλές • Σε άμεσο κίνδυνο καλέστε το 112."
                    else tr("Private app • No legal advice • If you’re in immediate danger, call 112."), 40f, 815f, small)
                y = 78f
                return page
            }
            var page = start()
            fun line(value: String, paint: Paint = body) {
                for (paragraph in value.lineSequence()) {
                    var offset = 0
                    do {
                        if (y > 766f) {
                            document.finishPage(page)
                            page = start()
                        }
                        val fit = paint.breakText(paragraph, offset, paragraph.length, true, 515f, null)
                        var end = (offset + maxOf(fit, 1)).coerceAtMost(paragraph.length)
                        if (end < paragraph.length) {
                            val space = paragraph.lastIndexOf(' ', end - 1)
                            if (space > offset) end = space + 1
                            if (paragraph[end - 1].isHighSurrogate() && end > offset + 1) end--
                        }
                        page.canvas.drawText(paragraph, offset, end, 40f, y, paint)
                        offset = end
                        y += paint.textSize + 6f
                    } while (offset < paragraph.length)
                }
            }
            line(procedure?.let { if (greek) it.titleEl else tr(it.titleEn) } ?: record.title, heading)
            val related = if (greek) authority?.nameEl else authority?.nameEn?.let { tr(it) }
            line(if (greek) "Σχετικός φορέας · ${related ?: record.authorityId}"
                else tr("Related organisation · {0}", related ?: record.authorityId))
            line(record.procedureId + " • " + record.state.display(greek))
            procedure?.let {
                line(if (it.reviewStatus == "reviewed") {
                    if (greek) "Η διαδικασία έχει περάσει από νομικό έλεγχο." else tr("This procedure has undergone legal review.")
                } else if (greek) "Δεν έχει επιβεβαιωθεί ο νομικός έλεγχος της διαδικασίας."
                    else tr("Legal review of this procedure hasn’t been confirmed."))
                if (it.sourceIds.isNotEmpty()) line((if (greek) "Πηγές • " else tr("Sources • ")) + it.sourceIds.joinToString())
            }
            line(if (greek) "Προσχέδιο" else tr("Draft"), heading)
            line(draft)
            if (redacted.isNotEmpty()) line(if (greek) "Αντίγραφα με απόκρυψη στοιχείων" else tr("Edited copies"), heading)
            redacted.forEachIndexed { index, item -> line("copy-${index + 1}.png   SHA-256 ${item.sha256}", small) }
            document.finishPage(page)
            document.writeTo(out)
        } finally {
            document.close()
        }
    }

    internal fun selectedCopies(record: CaseRecord, selection: Set<String>): List<EvidenceItem> {
        val unique = record.evidence.associateBy { it.id }
        require(unique.size == record.evidence.size)
        val copies = record.evidence.filter { it.id in selection }
        require(copies.size == selection.size)
        for (item in copies) {
            require(item.isRedactedCopy && item.mimeType == "image/png")
            val parent = requireNotNull(unique[item.originalEvidenceId])
            require(parent.id != item.id && parent.mimeType.startsWith("image/"))
        }
        return copies
    }

    private fun checkedCopy(item: EvidenceItem, read: (EvidenceItem) -> ByteArray): ByteArray =
        read(item).also { bytes ->
            require(bytes.size in 1..PortableBackup.MAX_ITEM)
            require(VaultStore.sha256Hex(bytes) == item.sha256)
        }

    /** The reader must be repeatable. Only one selected image is needed at a time. */
    fun writePacket(
        out: OutputStream, record: CaseRecord, procedure: ProcedureRecord, authority: AuthorityRecord,
        draft: String, greek: Boolean, selection: Set<String>, read: (EvidenceItem) -> ByteArray
    ) {
        require(procedure.id == record.procedureId && procedure.authorityId == authority.id && record.authorityId == authority.id)
        val copies = selectedCopies(record, selection)
        // Check every selected copy before writing even the draft. Recheck at point of use
        // because a case can be changed or deleted while the export is running.
        for (item in copies) checkedCopy(item, read)
        val origin = OriginMetadata(origin = record.origin, catalogVersion = record.catalogVersion,
            sourceIds = procedure.sourceIds, generatedAtIso = Instant.now().toString())
        ZipOutputStream(out).use { zip ->
            fun entry(name: String, write: () -> Unit) {
                zip.putNextEntry(ZipEntry(name))
                write()
                zip.closeEntry()
            }
            entry("case.pdf") { renderPdf(zip, record, procedure, authority, draft, greek, copies) }
            entry("summary.json") {
                val summary = buildJsonObject {
                    put("procedure_id", procedure.id)
                    put("authority_id", authority.id)
                    put("state", record.state.name)
                    put("review_status", procedure.reviewStatus)
                    put("redacted_copies", copies.size)
                }
                zip.write(summary.toString().encodeToByteArray())
            }
            entry("origin.json") { zip.write(json.encodeToString(origin).encodeToByteArray()) }
            entry("checklist.txt") {
                val checklist = if (greek) {
                    "Πριν από την υποβολή, ελέγξτε τον παραλήπτη και το κείμενο.\n" +
                        "Αν έχετε προσθέσει εικόνες, βεβαιωθείτε ότι έχετε καλύψει όσα στοιχεία θέλετε να κρύψετε.\n" +
                        "Μετά την υποβολή, κρατήστε το αποδεικτικό."
                } else {
                    tr("Check the recipient and your draft before you submit it.\\n") +
                        tr("If you’ve included images, make sure you’ve covered every detail you want to hide.\\n") +
                        tr("Keep proof of submission for your records.")
                }
                zip.write(checklist.encodeToByteArray())
            }
            copies.forEachIndexed { index, item ->
                val bytes = checkedCopy(item, read)
                entry("copies/copy-${index + 1}.png") { zip.write(bytes) }
            }
        }
    }
}

internal enum class ExportOutcome { VERIFIED, UNVERIFIED, FAILED_REMOVED, FAILED }

/** Verify the provider's final bytes after close, with bounded memory and no plaintext temp file. */
internal fun writeAndCheckExport(
    open: () -> OutputStream,
    reopen: () -> InputStream,
    removeNewDocument: () -> Boolean,
    write: (OutputStream) -> Unit
): ExportOutcome {
    val expected = MessageDigest.getInstance("SHA-256")
    var length = 0L
    try {
        // Defer opening the provider (and any truncation) until the first byte, after
        // preflight. ZIP can close its wrapper without closing the provider twice.
        val destination = lazy(LazyThreadSafetyMode.NONE, open)
        try {
            val tracked = object : OutputStream() {
                override fun write(value: Int) {
                    destination.value.write(value)
                    expected.update(value.toByte())
                    length++
                }

                override fun write(bytes: ByteArray, offset: Int, count: Int) {
                    destination.value.write(bytes, offset, count)
                    expected.update(bytes, offset, count)
                    length += count
                }
            }
            write(tracked)
            check(length > 0)
            destination.value.flush()
        } finally {
            if (destination.isInitialized()) destination.value.close()
        }
        val matches = try {
            reopen().use { input ->
                val actual = MessageDigest.getInstance("SHA-256")
                val buffer = ByteArray(32 * 1024)
                var remaining = length
                while (remaining > 0) {
                    val count = input.read(buffer, 0, minOf(remaining, buffer.size.toLong()).toInt())
                    if (count <= 0) return@use false
                    actual.update(buffer, 0, count)
                    remaining -= count
                }
                input.read() == -1 && MessageDigest.isEqual(expected.digest(), actual.digest())
            }
        } catch (_: Exception) {
            // A write-only provider may hold a complete file. Never claim success or delete
            // a possibly good copy merely because readback is unavailable.
            return ExportOutcome.UNVERIFIED
        }
        check(matches)
        return ExportOutcome.VERIFIED
    } catch (_: Exception) {
        return if (runCatching(removeNewDocument).getOrDefault(false)) ExportOutcome.FAILED_REMOVED
        else ExportOutcome.FAILED
    }
}
