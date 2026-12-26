package gr.myrights.app.export

import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import gr.myrights.app.security.VaultStore
import gr.myrights.domain.*
import kotlinx.serialization.json.*
import java.io.OutputStream
import java.time.Instant
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Write directly to the document chosen by the user. No shared plaintext cache. */
object PdfExporter {
    private val json = Json { encodeDefaults = true }

    fun writePdf(
        out: OutputStream, record: CaseRecord, procedure: ProcedureRecord?, authority: AuthorityRecord?,
        draft: String, greek: Boolean
    ) {
        val body = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 11f; color = Color.BLACK }
        val heading = Paint(body).apply { textSize = 14f; color = Color.rgb(13, 43, 78); isFakeBoldText = true }
        val small = Paint(body).apply { textSize = 8f; color = Color.DKGRAY }
        val document = PdfDocument()
        try {
            var number = 0
            var y = 0f
            fun start(): PdfDocument.Page {
                val page = document.startPage(PdfDocument.PageInfo.Builder(595, 842, ++number).create())
                val title = if (greek) "Δικαιώματα • Φάκελος υπόθεσης" else "MyRightsGR • Case dossier"
                page.canvas.drawText("$title   /   $number", 40f, 48f, heading)
                page.canvas.drawText("x-myrightsgr-origin: ${record.origin} | catalog=${record.catalogVersion} | EU 2024/1689 Art. 50", 40f, 799f, small)
                page.canvas.drawText(if (greek) "Ιδιωτική εφαρμογή • Δεν παρέχει νομικές συμβουλές • Άμεσος κίνδυνος 112"
                    else "Private app • No legal advice • Immediate danger 112", 40f, 815f, small)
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
            line(record.title, heading)
            line(if (greek) authority?.nameEl ?: record.authorityId else authority?.nameEn ?: record.authorityId)
            line(record.procedureId + " • " + record.state.name)
            procedure?.let { line(it.reviewStatus + " • " + it.sourceIds.joinToString()) }
            line(if (greek) "Προσχέδιο" else "Draft", heading)
            line(draft)
            val redacted = record.evidence.filter { it.isRedactedCopy }
            if (redacted.isNotEmpty()) line(if (greek) "Αντίγραφα με απόκρυψη" else "Redacted copies", heading)
            redacted.forEachIndexed { index, item -> line("copy-${index + 1}.png   SHA-256 ${item.sha256}", small) }
            document.finishPage(page)
            document.writeTo(out)
        } finally {
            document.close()
        }
    }

    fun writePacket(
        out: OutputStream, record: CaseRecord, procedure: ProcedureRecord, authority: AuthorityRecord,
        draft: String, greek: Boolean, read: (EvidenceItem) -> ByteArray
    ) {
        require(procedure.id == record.procedureId && procedure.authorityId == authority.id && record.authorityId == authority.id)
        val copies = record.evidence.filter { it.isRedactedCopy }
        val origin = OriginMetadata(origin = record.origin, catalogVersion = record.catalogVersion,
            sourceIds = procedure.sourceIds, generatedAtIso = Instant.now().toString())
        ZipOutputStream(out).use { zip ->
            fun entry(name: String, write: () -> Unit) {
                zip.putNextEntry(ZipEntry(name))
                write()
                zip.closeEntry()
            }
            entry("case.pdf") { writePdf(zip, record, procedure, authority, draft, greek) }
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
                val checklist = if (greek) "Ελέγξτε παραλήπτη, κείμενο και απόκρυψη.\nΚρατήστε το αποδεικτικό υποβολής."
                    else "Review recipient, draft and redactions.\nKeep proof of submission."
                zip.write(checklist.encodeToByteArray())
            }
            copies.forEachIndexed { index, item ->
                require(item.mimeType == "image/png" && item.originalEvidenceId != null)
                val bytes = read(item)
                require(VaultStore.sha256Hex(bytes) == item.sha256)
                entry("copies/copy-${index + 1}.png") { zip.write(bytes) }
            }
        }
    }
}
