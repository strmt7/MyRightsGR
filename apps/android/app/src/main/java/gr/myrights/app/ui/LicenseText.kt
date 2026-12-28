package gr.myrights.app.ui

internal data class LicenseBlock(val text: String, val heading: Boolean = false, val library: LicenseComponent? = null)
internal data class LicenseComponent(val group: String, val name: String, val version: String, val license: String)

internal fun parseLicenseComponent(line: String): LicenseComponent? {
    val fields = line.trim().split(Regex("\\s+"), limit = 2)
    if (fields.size != 2) return null
    val parts = fields[0].split(':')
    if (parts.size != 3 || parts.any { it.isBlank() }) return null
    return LicenseComponent(parts[0], parts[1], parts[2], fields[1])
}

private val sectionNumber = Regex("""\d+\.\s+\p{Lu}.*""")
private val newClause = Regex("""(?:\d+(?:\.\d+)*\.?|\([a-zA-Z0-9]+\)|[-*•])\s+.*""")

// Publisher files are byte-verified separately. Only reflow whitespace for
// display, keeping headings, numbered clauses and links on separate lines.
internal fun licenseBlocks(lines: Sequence<String>, inventory: Boolean = false): List<LicenseBlock> = buildList {
    val paragraph = StringBuilder()
    var lineCount = 0
    fun flush() {
        if (paragraph.isEmpty()) return
        val text = paragraph.toString()
        // Some notices wrap whole uppercase warranty paragraphs at column 76.
        // Look at the whole paragraph before deciding whether it is a heading.
        val heading = lineCount == 1 && text.length <= 110 && (
            (text.endsWith(':') && text.first().isUpperCase()) ||
                (text.any(Char::isLetter) && text.none(Char::isLowerCase) && !text.endsWith('.')) ||
                text == "Terms and Conditions")
        add(LicenseBlock(text, heading))
        paragraph.clear()
        lineCount = 0
    }
    for (raw in lines) {
        val line = raw.trim()
        if (line.isEmpty()) {
            flush()
            continue
        }
        if (inventory) {
            val entry = parseLicenseComponent(line)
            if (entry != null) {
                flush()
                add(LicenseBlock(line, library = entry))
                continue
            }
        }
        val link = line.startsWith("http://") || line.startsWith("https://")
        val title = line == "Apache License" || line == "The MIT License" ||
            (line.length <= 110 && sectionNumber.matches(line))
        if (title || link || newClause.matches(line) || paragraph.length > 2000) flush()
        if (title || link) {
            add(LicenseBlock(line, title))
        } else {
            if (paragraph.isNotEmpty()) paragraph.append(' ')
            paragraph.append(line)
            lineCount++
        }
    }
    flush()
}
