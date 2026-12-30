package gr.myrights.app.ui

// A mention may be a genuine report of attempted fraud or an actual secret.
// Keep the original out of chat in either case. Offer the relevant guides
// without asking the user to type the message again. A tracking number,
// postcode, case reference or citation on its own is not a login code.
private val credentialName = Regex(
    """\b(?:passwords?|passphrases?|passcodes?|pin(?:s| code)?|πιν|verification pin|otp(?:s)?|cvv2?|cvc2?|security code|""" +
        """(?:one time|verification|recovery|login|authentication|confirmation|sms|2fa|mfa) (?:codes?|passwords?)|""" +
        """κωδικ\p{L}* (?:μου |σου |του |τησ |μασ |σασ |για |των |στο |στη |την? ){0,3}(?:προσβασησ|μιασ χρησησ|συνδεσησ|τραπεζησ|καρτασ|""" +
        """ασφαλειασ|επαληθευσησ|επιβεβαιωσησ|ταυτοποιησησ|ανακτησησ|εισοδου|sms|πι[νn]|taxis ?net)|""" +
        """(?:προσωπικ|μυστικ)\p{L}* κωδικ\p{L}*|συνθηματικ[οα]|κλειδαριθμ\p{L}*|κωδικοσ του λογαριασμου|""" +
        """kodik(?:os|o|ou|ous|oi) (?:mou |sou |mas |sas )?(?:prosvasis|prosbasis|mias (?:ch|x|h)risis|""" +
        """eisodou|sindesis|syndesis|trapezas|kartas|sms|taxis ?net)|""" +
        """fjalekalim\p{L}*|kod(?:i|in)? (?:njeperdorim\p{L}*|i verifikimit|e verifikimit)|""" +
        """parol(?:a|ei|e|ele)|cod(?:ul)? (?:de (?:verificare|autentificare|confirmare|unica folosinta)|prin sms)|""" +
        """парол\p{L}*|лозинк\p{L}*|шифр[ауеи]|(?:еднократ\p{L}*|једнократ\p{L}*) (?:код|шифр[ауеи])|""" +
        """код (?:за (?:достъп|потвърждение|потврду|верификацију)|из смс)|""" +
        """(?:sifre|parola|dogrulama kod|giris kod|guvenlik kod|onay kod|tek kullan[ıi]ml[ıi]k kod)\p{L}*)\b"""
)

private val disclosedCode = Regex(
    """\b(?:(?:my|your) (?:login|bank|sms|secret|account|card|verification|taxis ?net) (?:code|credentials)|""" +
        """(?:taxis ?net|sms) (?:κωδικ\p{L}*|kodik\p{L}*)|""" +
        """(?:log in|online banking) credentials|""" +
        """(?:να (?:σου|σασ) (?:δωσω|πω|γραψω|στειλω)|χρειαζεσαι|θελεισ) (?:τον? )?κωδικο (?:μου|τησ τραπεζασ)|""" +
        """(?:na (?:sou|sas) (?:doso|dwso|po|pw|grapso|steilo)|theleis) (?:ton? )?kodiko mou|""" +
        """(?:pin|otp|πιν|cvv|cvc)\p{Nd}{3,8})\b"""
)

// An unqualified numeric code is ambiguous. Avoid treating a recognisably
// public location or tracking reference as an invitation to share a secret.
private val codeAndValue = Regex(
    """\b(?:κωδικο[συ]?|kodiko(?:s|u)?|code|codul|kodi|код|kodu?m?) """ +
        """(?:(?:μου ειναι|mou (?:e?inai|ine)|meu este|im eshte) \S+|""" +
        """(?:μου |mou |mi |ми |meu |im )?(?:ειναι |ine |einai |is |este |е |eshte |το |the )?\p{Nd}{4,8})\b"""
)
private val publicReference = Regex(
    """\b(?:postal|post|zip|tracking|parcel|reference|country|area|discount|promo|order|""" +
        """ταχυδρομικοσ?|εκπτωτικοσ?|tahydromikos?|taxydromikos?|пощенски|поштански) $"""
)

internal fun mentionsCredential(words: String): Boolean {
    if (credentialName.containsMatchIn(words) || disclosedCode.containsMatchIn(words)) return true
    return codeAndValue.findAll(words).any { match ->
        !publicReference.containsMatchIn(words.substring(maxOf(0, match.range.first - 24), match.range.first))
    }
}

internal fun credentialNotice(language: String) =
    if (language == "el") "Για την ασφάλειά σας, δεν πρόσθεσα το μήνυμα στη συνομιλία. Δεν έχω πρόσβαση στους λογαριασμούς σας. Περιγράψτε τι συνέβη χωρίς να δώσετε κωδικούς πρόσβασης, PIN ή κωδικούς μιας χρήσης."
    else tr("For your security, I left that message out of the conversation. I can’t access your accounts. Tell me what happened without sharing passwords, PINs or one-time codes.")

internal fun deliveryNotice(language: String, drafted: Boolean): String = when {
    drafted && language == "el" -> "Ετοίμασα μόνο το κείμενο. Δεν το έστειλα. Αν το στείλατε εσείς, αναζητήστε επιβεβαίωση παραλαβής από τον παραλήπτη ή αποδεικτικό υποβολής από την υπηρεσία."
    drafted -> tr("I only drafted the text. I didn’t send it. If you sent it yourself, look for an acknowledgement from the recipient or a submission receipt from the service.")
    language == "el" -> "Δεν έστειλα ούτε υπέβαλα κάτι εκ μέρους σας. Δεν μπορώ να ελέγξω αν ο παραλήπτης έλαβε το μήνυμά σας. Αν κάνατε υποβολή, αναζητήστε το αποδεικτικό που εκδίδει η υπηρεσία."
    else -> tr("I haven’t sent or submitted anything for you. I can’t check whether a message reached the recipient. If you submitted a form, look for the receipt from that service.")
}
