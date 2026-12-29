package gr.myrights.adapters

import gr.myrights.domain.DraftField
import java.text.Normalizer
import java.util.Locale

/**
 * Field prompts and the outgoing mail check use the same vocabulary. Saved
 * drafts can outlive a language change, so keep former prompts recognisable.
 */
object DraftFields {
    private class Label(
        val el: String, val en: String, val sq: String, val ro: String,
        val bg: String, val sr: String, val tr: String
    ) {
        fun text(language: String) = when (language) {
            "el" -> el
            "sq" -> sq
            "ro" -> ro
            "bg" -> bg
            "sr" -> sr
            "tr" -> tr
            else -> en
        }

        fun all() = listOf(el, en, sq, ro, bg, sr, tr)
    }

    private val prompts = DraftField.entries.associateWith { field ->
        when (field) {
            DraftField.SENDER_NAME -> Label(
                "ΟΝΟΜΑΤΕΠΩΝΥΜΟ", "FULL NAME",
                "EMRI DHE MBIEMRI", "NUMELE COMPLET",
                "ТРИТЕ ИМЕНА", "ИМЕ И ПРЕЗИМЕ",
                "AD SOYAD"
            )
            DraftField.SENDER_CONTACT -> Label(
                "EMAIL Ή ΤΗΛΕΦΩΝΟ", "EMAIL OR PHONE",
                "EMAIL OSE TELEFON", "E-MAIL SAU TELEFON",
                "ИМЕЙЛ ИЛИ ТЕЛЕФОН", "ИМЕЈЛ ИЛИ ТЕЛЕФОН",
                "E-POSTA VEYA TELEFON"
            )
            DraftField.RECIPIENT_NAME -> Label(
                "ΕΠΩΝΥΜΙΑ Ή ΟΝΟΜΑ", "NAME OR ORGANISATION",
                "EMRI OSE ORGANIZATA", "NUMELE SAU ORGANIZAȚIA",
                "ИМЕ ИЛИ ОРГАНИЗАЦИЯ", "ИМЕ ИЛИ ОРГАНИЗАЦИЈА",
                "KİŞİ VEYA KURUM ADI"
            )
            DraftField.LEGACY_REFERENCE -> Label(
                "ΑΡΙΘΜΟΣ ΠΑΡΑΓΓΕΛΙΑΣ Ή ΑΝΑΦΟΡΑΣ", "ORDER OR REFERENCE NUMBER",
                "NUMRI I POROSISË OSE I REFERENCËS", "NUMĂRUL COMENZII SAU AL SESIZĂRII",
                "НОМЕР НА ПОРЪЧКАТА ИЛИ ВХОДЯЩ НОМЕР", "БРОЈ ПОРУЏБИНЕ ИЛИ ПРЕДМЕТА",
                "SİPARİŞ VEYA BAŞVURU NUMARASI"
            )
            DraftField.ORDER_NUMBER -> Label(
                "ΑΡΙΘΜΟΣ ΠΑΡΑΓΓΕΛΙΑΣ", "ORDER NUMBER",
                "NUMRI I POROSISË", "NUMĂRUL COMENZII",
                "НОМЕР НА ПОРЪЧКАТА", "БРОЈ ПОРУЏБИНЕ",
                "SİPARİŞ NUMARASI"
            )
            DraftField.PURCHASE_REF -> Label(
                "ΑΡΙΘΜΟΣ ΑΠΟΔΕΙΞΗΣ Ή ΠΑΡΑΓΓΕΛΙΑΣ", "RECEIPT OR ORDER NUMBER",
                "NUMRI I KUPONIT OSE I POROSISË", "NUMĂRUL BONULUI SAU AL COMENZII",
                "НОМЕР НА КАСОВАТА БЕЛЕЖКА ИЛИ НА ПОРЪЧКАТА", "БРОЈ РАЧУНА ИЛИ ПОРУЏБИНЕ",
                "FİŞ VEYA SİPARİŞ NUMARASI"
            )
            DraftField.COMPLAINT_REF -> Label(
                "ΑΡΙΘΜΟΣ ΑΝΑΦΟΡΑΣ ΠΑΡΑΠΟΝΟΥ", "COMPLAINT REFERENCE",
                "NUMRI I REFERENCËS SË ANKESËS", "NUMĂRUL DE ÎNREGISTRARE AL RECLAMAȚIEI",
                "ВХОДЯЩ НОМЕР НА ЖАЛБАТА", "БРОЈ ПРИГОВОРА",
                "ŞİKÂYET NUMARASI"
            )
            DraftField.LINE_NUMBER -> Label(
                "ΑΡΙΘΜΟΣ ΣΥΝΔΕΣΗΣ", "PHONE OR LINE NUMBER",
                "NUMRI I TELEFONIT OSE I LINJËS", "NUMĂRUL DE TELEFON SAU AL LINIEI",
                "НОМЕР НА ТЕЛЕФОНА ИЛИ НА ЛИНИЯТА", "БРОЈ ТЕЛЕФОНА ИЛИ ЛИНИЈЕ",
                "TELEFON VEYA HAT NUMARASI"
            )
            DraftField.TRACKING_NUMBER -> Label(
                "ΑΡΙΘΜΟΣ ΑΠΟΣΤΟΛΗΣ", "TRACKING NUMBER",
                "NUMRI I GJURMIMIT TË DËRGESËS", "NUMĂRUL DE URMĂRIRE A COLETULUI",
                "НОМЕР ЗА ПРОСЛЕДЯВАНЕ НА ПРАТКАТА", "БРОЈ ЗА ПРАЋЕЊЕ ПОШИЉКЕ",
                "GÖNDERİ TAKİP NUMARASI"
            )
            DraftField.SUPPLY_NUMBER -> Label(
                "ΑΡΙΘΜΟΣ ΠΑΡΟΧΗΣ", "SUPPLY NUMBER ON THE BILL",
                "NUMRI I LIDHJES NË FATURË", "CODUL LOCULUI DE CONSUM DE PE FACTURĂ",
                "НОМЕР НА ПАРТИДАТА ОТ ФАКТУРАТА", "БРОЈ МЕРНОГ МЕСТА СА РАЧУНА",
                "FATURADAKİ TESİSAT NUMARASI"
            )
            DraftField.POLICY_NUMBER -> Label(
                "ΑΡΙΘΜΟΣ ΑΣΦΑΛΙΣΤΗΡΙΟΥ", "POLICY NUMBER",
                "NUMRI I POLICËS SË SIGURIMIT", "NUMĂRUL POLIȚEI",
                "НОМЕР НА ПОЛИЦАТА", "БРОЈ ПОЛИСЕ", "POLİÇE NUMARASI"
            )
            DraftField.POSTAL_ADDRESS -> Label(
                "ΤΑΧΥΔΡΟΜΙΚΗ ΔΙΕΥΘΥΝΣΗ", "POSTAL ADDRESS",
                "ADRESA POSTARE", "ADRESĂ POȘTALĂ",
                "ПОЩЕНСКИ АДРЕС", "ПОШТАНСКА АДРЕСА", "POSTA ADRESİ"
            )
            DraftField.CONTACT_EMAIL -> Label(
                "ΔΙΕΥΘΥΝΣΗ EMAIL", "CONTACT EMAIL",
                "ADRESA E EMAILIT", "ADRESĂ DE E-MAIL",
                "ИМЕЙЛ ЗА КОНТАКТ", "АДРЕСА Е-ПОШТЕ", "E-POSTA ADRESİ"
            )
            DraftField.BANK_REF -> Label(
                "ΑΡΙΘΜΟΣ ΣΥΝΑΛΛΑΓΗΣ Ή ΣΥΜΒΑΣΗΣ", "TRANSACTION OR AGREEMENT NUMBER",
                "NUMRI I TRANSAKSIONIT OSE I KONTRATËS", "NUMĂRUL TRANZACȚIEI SAU AL CONTRACTULUI",
                "НОМЕР НА ТРАНСАКЦИЯТА ИЛИ НА ДОГОВОРА", "БРОЈ ТРАНСАКЦИЈЕ ИЛИ УГОВОРА",
                "İŞLEM VEYA SÖZLEŞME NUMARASI"
            )
            DraftField.BOOKING_REF -> Label(
                "ΚΩΔΙΚΟΣ ΚΡΑΤΗΣΗΣ", "BOOKING REFERENCE",
                "KODI I REZERVIMIT", "CODUL REZERVĂRII",
                "КОД НА РЕЗЕРВАЦИЯТА", "ШИФРА РЕЗЕРВАЦИЈЕ",
                "REZERVASYON KODU"
            )
            DraftField.FLIGHT_NUMBER -> Label(
                "ΑΡΙΘΜΟΣ ΠΤΗΣΗΣ", "FLIGHT NUMBER",
                "NUMRI I FLUTURIMIT", "NUMĂRUL ZBORULUI",
                "НОМЕР НА ПОЛЕТА", "БРОЈ ЛЕТА",
                "UÇUŞ NUMARASI"
            )
            DraftField.CASE_NUMBER -> Label(
                "ΑΡΙΘΜΟΣ ΥΠΟΘΕΣΗΣ", "CASE NUMBER",
                "NUMRI I ÇËSHTJES", "NUMĂRUL DOSARULUI",
                "НОМЕР НА ПРЕПИСКАТА", "БРОЈ ПРЕДМЕТА",
                "DOSYA NUMARASI"
            )
            DraftField.CORRESPONDENCE_REF -> Label(
                "ΑΡΙΘΜΟΣ ΑΝΑΦΟΡΑΣ ΕΠΙΚΟΙΝΩΝΙΑΣ", "CORRESPONDENCE REFERENCE",
                "NUMRI I REFERENCËS SË KORRESPONDENCËS", "NUMĂRUL DE ÎNREGISTRARE A CORESPONDENȚEI",
                "НОМЕР НА КОРЕСПОНДЕНЦИЯТА", "БРОЈ ПРЕПИСКЕ",
                "YAZIŞMA NUMARASI"
            )
            DraftField.REQUEST_DETAILS -> Label(
                "ΠΟΤΕ ΚΑΙ ΤΙ ΖΗΤΗΣΑΤΕ", "WHAT YOU REQUESTED AND WHEN",
                "ÇFARË KËRKUAT DHE KUR", "CE AȚI SOLICITAT ȘI CÂND",
                "КАКВО ПОИСКАХТЕ И КОГА", "ШТА СТЕ ТРАЖИЛИ И КАДА",
                "NE TALEP ETTİNİZ VE NE ZAMAN"
            )
            DraftField.EVENT_DATE -> Label(
                "ΗΜΕΡΟΜΗΝΙΑ", "DATE",
                "DATA", "DATA",
                "ДАТА", "ДАТУМ",
                "TARİH"
            )
            DraftField.DESIRED_REMEDY -> Label(
                "ΤΙ ΖΗΤΑΤΕ", "WHAT YOU ARE ASKING FOR",
                "ÇFARË KËRKONI", "CE SOLICITAȚI",
                "КАКВО ИСКАТЕ", "ШТА ТРАЖИТЕ",
                "TALEBİNİZ"
            )
            DraftField.SUMMARY, DraftField.TODAY -> null
        }
    }

    fun prompt(field: DraftField, language: String): String? =
        prompts[field]?.let { "[${it.text(language)}]" }

    private val spaces = Regex("""[\s\p{Z}]+""")
    private fun canonical(value: String) =
        Normalizer.normalize(spaces.replace(value.trim(), " ").uppercase(Locale.ROOT), Normalizer.Form.NFC)

    private val markers = buildSet {
        for ((field, label) in prompts) {
            add(canonical(field.key))
            label?.all()?.forEach { add(canonical(it)) }
        }
    }
    private val bracket = Regex("""\[([^\[\]]+)\]""")
    private val token = Regex("""\{\{\s*([a-zA-Z0-9_]+)\s*\}\}""")

    fun unfinished(text: String): Boolean {
        if ('[' !in text && "{{" !in text) return false
        return bracket.findAll(text).any { canonical(it.groupValues[1]) in markers } ||
            token.findAll(text).any { canonical(it.groupValues[1]) in markers }
    }

    fun readyForEmail(text: String): Boolean = text.isNotBlank() && !unfinished(text)
}
