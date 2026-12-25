package gr.myrights.app.export

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import gr.myrights.domain.AuthorityRecord
import gr.myrights.domain.CaseRecord
import gr.myrights.domain.OriginMetadata
import gr.myrights.domain.ProcedureRecord
import java.io.File
import java.io.FileOutputStream
import java.time.Instant

/**
 * Zero-dependency formatted PDF claim generator using Android built-in PdfDocument API.
 * Includes EU AI Act (Regulation (EU) 2024/1689) Art. 50(2) machine-readable origin metadata.
 */
object PdfExporter {

    fun exportCasePdf(
        context: Context,
        caseRecord: CaseRecord,
        procedure: ProcedureRecord?,
        authority: AuthorityRecord?,
        draftText: String,
        isGreek: Boolean
    ): File {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(exportDir, "myrights_${caseRecord.id.take(8)}.pdf")

        val doc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create() // A4 72 DPI
        val page = doc.startPage(pageInfo)
        val canvas = page.canvas

        val titlePaint = Paint().apply {
            color = Color.rgb(13, 43, 78)
            textSize = 18f
            isFakeBoldText = true
        }
        val headingPaint = Paint().apply {
            color = Color.rgb(27, 94, 158)
            textSize = 12f
            isFakeBoldText = true
        }
        val bodyPaint = Paint().apply {
            color = Color.BLACK
            textSize = 10f
        }
        val smallPaint = Paint().apply {
            color = Color.DKGRAY
            textSize = 8f
        }

        var y = 44f
        val left = 40f
        val maxWidth = 515

        val appTitle = if (isGreek) "Δικαιώματα — Φάκελος Υπόθεσης" else "MyRightsGR — Case Dossier"
        canvas.drawText(appTitle, left, y, titlePaint)
        y += 22f

        canvas.drawText(caseRecord.title, left, y, headingPaint)
        y += 18f

        val metaLines = listOf(
            "ID: ${caseRecord.id}",
            "Status: ${caseRecord.state} | Catalog: ${caseRecord.catalogVersion}",
            "Authority: ${if (isGreek) authority?.nameEl ?: caseRecord.authorityId else authority?.nameEn ?: caseRecord.authorityId}",
            "Procedure: ${if (isGreek) procedure?.titleEl ?: caseRecord.procedureId else procedure?.titleEn ?: caseRecord.procedureId}",
            "Official URL: ${authority?.officialUrl ?: "-"}",
            "Deadline: ${caseRecord.deadlineIso ?: "-"} (verified=${caseRecord.deadlineVerified})"
        )
        metaLines.forEach {
            canvas.drawText(it, left, y, bodyPaint)
            y += 14f
        }

        y += 10f
        canvas.drawText(if (isGreek) "Προσχέδιο / Κείμενο" else "Draft / Submission Text", left, y, headingPaint)
        y += 14f

        for (line in wrapText(draftText, 86)) {
            if (y > 760f) break
            canvas.drawText(line, left, y, bodyPaint)
            y += 13f
        }

        y += 10f
        if (caseRecord.evidence.isNotEmpty() && y < 740f) {
            canvas.drawText(if (isGreek) "Επισυναπτόμενα (SHA-256)" else "Evidence Index (SHA-256)", left, y, headingPaint)
            y += 14f
            caseRecord.evidence.forEach { ev ->
                if (y < 760f) {
                    val tag = if (ev.isRedactedCopy) "[REDACTED COPY]" else "[ORIGINAL]"
                    canvas.drawText("- ${ev.displayName} $tag sha256=${ev.sha256.take(16)}...", left, y, smallPaint)
                    y += 12f
                }
            }
        }

        val originMeta = OriginMetadata(
            origin = caseRecord.origin,
            catalogVersion = caseRecord.catalogVersion,
            sourceIds = procedure?.sourceIds.orEmpty(),
            generatedAtIso = Instant.now().toString()
        )
        canvas.drawText(
            "x-myrightsgr-origin: ${originMeta.origin} | catalog=${originMeta.catalogVersion} | EU AI Act 2024/1689 Art.50",
            left,
            805f,
            smallPaint
        )
        canvas.drawText(
            if (isGreek) "Ιδιωτικό εργαλείο οργάνωσης — δεν αποτελεί νομική συμβουλή. Σε επείγοντα καλέστε 112."
            else "Private organizational tool — not legal advice. For emergencies dial 112.",
            left,
            820f,
            smallPaint
        )

        doc.finishPage(page)
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        return file
    }

    private fun wrapText(text: String, maxChars: Int): List<String> {
        val out = mutableListOf<String>()
        text.split("\n").forEach { para ->
            if (para.length <= maxChars) {
                out.add(para)
            } else {
                var remaining = para
                while (remaining.length > maxChars) {
                    val splitAt = remaining.lastIndexOf(' ', maxChars).takeIf { it > 0 } ?: maxChars
                    out.add(remaining.substring(0, splitAt))
                    remaining = remaining.substring(splitAt).trimStart()
                }
                if (remaining.isNotEmpty()) out.add(remaining)
            }
        }
        return out
    }
}
