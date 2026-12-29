package gr.myrights.domain

/** Reference numbers from unrelated contexts are never interchangeable. */
enum class DraftField(val key: String) {
    SENDER_NAME("sender_name"),
    SENDER_CONTACT("sender_contact"),
    RECIPIENT_NAME("recipient_name"),
    // Retained only to read previously reviewed catalogues.
    LEGACY_REFERENCE("order_ref"),
    ORDER_NUMBER("order_number"),
    PURCHASE_REF("purchase_ref"),
    COMPLAINT_REF("complaint_ref"),
    LINE_NUMBER("line_number"),
    TRACKING_NUMBER("tracking_number"),
    SUPPLY_NUMBER("supply_number"),
    POLICY_NUMBER("policy_number"),
    POSTAL_ADDRESS("postal_address"),
    CONTACT_EMAIL("contact_email"),
    BANK_REF("bank_ref"),
    BOOKING_REF("booking_ref"),
    FLIGHT_NUMBER("flight_number"),
    CASE_NUMBER("case_number"),
    CORRESPONDENCE_REF("correspondence_ref"),
    REQUEST_DETAILS("request_details"),
    EVENT_DATE("event_date"),
    DESIRED_REMEDY("desired_remedy"),
    SUMMARY("summary"),
    TODAY("today");

    companion object {
        private val byKey = entries.associateBy { it.key }
        // Android uses ICU. Both opening and closing braces must be literal.
        val placeholder = Regex("""\{\{([a-zA-Z0-9_]+)\}\}""")

        /** Parse the template only. Text supplied by the user is always literal. */
        fun parse(body: String): List<DraftField>? {
            if (body.isBlank() || placeholder.replace(body, "").any { it == '{' || it == '}' }) return null
            val fields = mutableListOf<DraftField>()
            for (match in placeholder.findAll(body)) {
                fields += byKey[match.groupValues[1]] ?: return null
            }
            return fields
        }
    }
}

/** Signed updates may introduce fields this version cannot safely render. */
fun LetterTemplate.validatedFields(): Set<DraftField>? {
    val greek = DraftField.parse(bodyEl)?.toSet() ?: return null
    if (greek != DraftField.parse(bodyEn)?.toSet()) return null
    if (!greek.map { it.key }.containsAll(requiredFacts)) return null
    return greek
}
