package gr.myrights.adapters

/**
 * Saved drafts can outlive a language change. Keep previous field labels
 * readable when changing the copy, and match only known fields so citations
 * and ordinary bracketed notes remain valid.
 */
object DraftFields {
    private val labels = setOf(
        "[ΟΝΟΜΑΤΕΠΩΝΥΜΟ]",
        "[EMAIL Ή ΤΗΛΕΦΩΝΟ]",
        "[ΕΠΩΝΥΜΙΑ Ή ΟΝΟΜΑ]",
        "[ΑΡΙΘΜΟΣ ΠΑΡΑΓΓΕΛΙΑΣ Ή ΑΝΑΦΟΡΑΣ]",
        "[ΗΜΕΡΟΜΗΝΙΑ]",
        "[ΤΙ ΖΗΤΑΤΕ]",
        "[FULL NAME]",
        "[EMAIL OR PHONE]",
        "[NAME OR ORGANISATION]",
        "[ORDER OR REFERENCE NUMBER]",
        "[DATE]",
        "[WHAT YOU ARE ASKING FOR]",
        "[EMRI DHE MBIEMRI]",
        "[EMAIL OSE TELEFON]",
        "[EMRI OSE ORGANIZATA]",
        "[NUMRI I POROSISË OSE I REFERENCËS]",
        "[DATA]",
        "[ÇFARË KËRKONI]",
        "[NUMELE COMPLET]",
        "[E-MAIL SAU TELEFON]",
        "[NUMELE SAU ORGANIZAȚIA]",
        "[NUMĂRUL COMENZII SAU AL SESIZĂRII]",
        "[CE SOLICITAȚI]",
        "[ТРИТЕ ИМЕНА]",
        "[ИМЕЙЛ ИЛИ ТЕЛЕФОН]",
        "[ИМЕ ИЛИ ОРГАНИЗАЦИЯ]",
        "[НОМЕР НА ПОРЪЧКАТА ИЛИ ВХОДЯЩ НОМЕР]",
        "[ДАТА]",
        "[КАКВО ИСКАТЕ]",
        "[ИМЕ И ПРЕЗИМЕ]",
        "[ИМЕЈЛ ИЛИ ТЕЛЕФОН]",
        "[ИМЕ ИЛИ ОРГАНИЗАЦИЈА]",
        "[БРОЈ ПОРУЏБИНЕ ИЛИ ПРЕДМЕТА]",
        "[ДАТУМ]",
        "[ШТА ТРАЖИТЕ]",
        "[AD SOYAD]",
        "[E-POSTA VEYA TELEFON]",
        "[KİŞİ VEYA KURUM ADI]",
        "[SİPARİŞ VEYA BAŞVURU NUMARASI]",
        "[TARİH]",
        "[TALEBİNİZ]",
    )
    private val keys = setOf(
        "sender_name", "sender_contact", "recipient_name", "order_ref",
        "event_date", "desired_remedy", "summary", "today"
    )
    private val raw = keys.flatMap { listOf("{{$it}}", "[$it]") }

    fun unfinished(text: String): Boolean {
        if ('[' !in text && "{{" !in text) return false
        return labels.any { it in text } || raw.any { it in text }
    }

    fun readyForEmail(text: String): Boolean = text.isNotBlank() && !unfinished(text)
}
