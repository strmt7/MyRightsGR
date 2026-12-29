package gr.myrights.app.ui

import gr.myrights.app.data.CatalogVerifier
import gr.myrights.domain.CatalogPackage
import gr.myrights.retrieval.LocalBm25Retriever
import gr.myrights.rules.RightsGraphEngine
import java.io.File
import org.junit.Assert.*
import org.junit.Test

class TopicRankingTest {
    private val catalog = CatalogVerifier.json.decodeFromString<CatalogPackage>(
        File("src/main/assets/catalog.json").readText()
    )
    private val engine = RightsGraphEngine(catalog)
    private val retriever = LocalBm25Retriever(catalog)

    @Test fun everyGuideHasAReachableTopicAndPackagedReadingDestination() {
        val reachable = sectors.flatMap { sector ->
            val guides = topicGuides(sector.key, catalog, engine)
            assertTrue(sector.key, guides.isNotEmpty())
            val fields = relevantQuestions(sector.key, catalog, engine).map { it.key }.toSet()
            for (p in guides) {
                val asked = p.predicates.filter { it.factKey != "sector" }.map { it.factKey }
                assertTrue(p.id + " " + (asked - fields), fields.containsAll(asked))
            }
            guides
        }.map { it.id }.toSet()
        assertEquals(catalog.procedures.filterNot { it.channel.channelType == "phone_emergency" }
            .map { it.id }.toSet(), reachable)
        for (p in catalog.procedures) {
            assertTrue(p.id, p.readingSourceId in p.sourceIds)
            assertTrue(p.id, !p.nextStepEl.isNullOrBlank() && !p.nextStepEn.isNullOrBlank())
            assertTrue(p.id, p.sourceIds.any { catalog.sourceById(it)?.reuseStatus == "public_domain_statute_reference" })
            assertTrue(p.id, p.evidenceChecklistEn.isNotEmpty() && p.evidenceChecklistEl.isNotEmpty())
            for (id in p.sourceIds) {
                val source = checkNotNull(catalog.sourceById(id))
                assertNotNull(id, CatalogVerifier.readingLink(source, catalog))
                assertTrue(id, source.legalReference.isNotBlank() && !source.legalReferenceEn.isNullOrBlank())
            }
        }
    }

    @Test fun everydayDescriptionsRankTheRightTopicButNeverSupplyFacts() {
        // Synthetic examples use the actual packaged catalog and UI ordering.
        val examples = mapOf(
            "consumer" to listOf("Αγόρασα ακουστικά που χάλασαν", "pariggeila ena proion", "The store refused my refund"),
            "courier" to listOf("Δεν ήρθε ακόμα το πακέτο μου", "xathike to demataki", "My package arrived damaged"),
            "telecom" to listOf("Πέφτει συνέχεια η σύνδεση του ίντερνετ", "logariasmos kinitis", "My broadband keeps dropping"),
            "energy" to listOf("Μου έκοψαν το ρεύμα", "fouskomenos logariasmos reymatos", "Our electricity bill doubled"),
            "water" to listOf("Ήρθε φουσκωμένος ο λογαριασμός νερού", "kopi nerou", "The water meter is wrong"),
            "banking" to listOf("Χρεώθηκε δύο φορές η κάρτα μου", "xreosi kartas", "My debit card was charged twice"),
            "labour" to listOf("Ο εργοδότης μου χρωστάει δεδουλευμένα", "me apolysan xthes", "My boss hasn't paid me"),
            "privacy" to listOf(
                "Θέλω αντίγραφο των προσωπικών μου δεδομένων", "prosopika dedomena", "They leaked my personal data",
                "Μου στέλνουν διαφημιστικά SMS", "anepithimites kliseis", "I want my Eurodac record",
                "Με παίρνουν τηλέφωνο για διαφημίσεις", "Someone published my data", "Με τραβάει η κάμερα του γείτονα"
            ),
            "digital_services" to listOf(
                "Η πλατφόρμα αφαίρεσε την ανάρτησή μου", "katevasan tin anartisi",
                "The platform suspended my account", "How do I report illegal content?"
            ),
            "insurance" to listOf("Δεν με αποζημιώνει η ασφαλιστική", "asfalistirio aftokinitou", "My insurer won't pay"),
            "flight" to listOf("Ακύρωσαν την πτήση μας", "kathysterisi ptisis", "My plane was late"),
            "public_admin" to listOf("Η δημόσια υπηρεσία δεν απαντά", "dimosia ypiresia", "My local council ignored me"),
            "tax" to listOf("Διαφωνώ με τον φόρο", "lathos ston foro", "They calculated my taxes incorrectly"),
            "social_security" to listOf("Καθυστερεί η καταβολή της σύνταξης", "lathos sti syntaksi", "My pension was reduced"),
            "food_health" to listOf("Μου πούλησαν ληγμένο γάλα", "ligmena trofima", "The food was spoiled"),
            "property_environment" to listOf("Έχτισαν αυθαίρετα δίπλα μας", "poleodomia kai authaireto", "Illegal construction next door"),
            "fraud_criminal" to listOf("Με εξαπάτησαν στο διαδίκτυο", "me eksapatisan", "I was scammed online"),
            "ferry" to listOf("Ακύρωσαν το δρομολόγιο του πλοίου", "kathysterisi karaviou", "The ferry never sailed"),
            "rail" to listOf("Ματαίωση δρομολογίου του τρένου", "akirothike to traino", "I missed my train connection"),
            "bus" to listOf("Καθυστέρηση του λεωφορείου", "to leoforio efyge noris", "The coach left too early"),
            "tour" to listOf("Άλλαξε η τιμή του πακέτου διακοπών", "taxidiotiko paketo", "My holiday package changed"),
            "lease" to listOf("Ο ιδιοκτήτης κράτησε την εγγύηση του ενοικίου", "o spitonoikokyris anevase to enoikio", "My landlord kept the deposit"),
            "health" to listOf("Πώς κάνω παράπονο στο νοσοκομείο", "dikaiomata astheni", "The hospital refused to see me"),
            "terms" to listOf("Άλλαξαν τους όρους της σύμβασης", "oroi symvasis", "My contract renewed automatically"),
            "geo" to listOf("Γεωγραφικός αποκλεισμός στο ηλεκτρονικό κατάστημα", "geografikos apokleismos", "The website uses geo-blocking"),
            "debt" to listOf("Με παίρνουν από εισπρακτικές κάθε μέρα", "tilefona gia ofeiles", "Debt collectors keep calling"),
            "bank_supervision" to listOf("Εποπτεία των τραπεζών", "epopteia trapezon", "Bank oversight")
        )
        assertEquals(sectors.map { it.key }.toSet(), examples.keys)
        for ((key, queries) in examples) {
            for (query in queries) {
                val scores = retriever.search(query)
                val topics = suggestions(query, retriever, catalog, engine)
                assertEquals(query, key, topics.firstOrNull()?.key)
                val result = engine.route(emptyMap(), scores)
                assertTrue(query, result.abstained && result.eligible.isEmpty())
                assertFalse(query, result.emergencyTriggered)
            }
        }
    }

    @Test fun theSubjectOfAComplaintMattersEvenWhenDifferentServicesShareARegulator() {
        for ((key, phrases) in mapOf(
            "insurance" to listOf("Ο ασφαλιστής δεν απάντησε στην αιτίαση", "έλεγχος ασφαλιστικής",
                "I want to report my insurer", "Η ασφαλιστική απέρριψε το αίτημά μου"),
            "bank_supervision" to listOf("Τραπεζική εποπτεία", "εποπτεία τραπεζών", "bank supervision"),
            "banking" to listOf("Ανάλυση της οφειλής από τον διαχειριστή του δανείου",
                "Θέλω αναλυτική κατάσταση για το δάνειο", "loan servicer", "ypoloipo daneiou"),
            "debt" to listOf("Με παίρνουν από εισπρακτική για ξένο χρέος", "debt calls")
        )) {
            for (phrase in phrases) {
                val topics = suggestions(phrase, retriever, catalog, engine)
                assertEquals(phrase, key, topics.firstOrNull()?.key)
                assertTrue(engine.route(emptyMap(), retriever.search(phrase)).abstained)
            }
        }
        assertFalse(suggestions("ζημιά", retriever, catalog, engine).any { it.key == "insurance" })
    }

    @Test fun eitherLanguageOfEveryTopicLabelFindsItsOwnCategory() {
        for (sector in sectors) {
            for (label in listOf(sector.el, sector.en)) {
                val topics = suggestions(label, retriever, catalog, engine)
                assertEquals(label, sector.key, topics.firstOrNull()?.key)
            }
        }
    }

    @Test fun genericComplaintsDoNotHighlightUnrelatedTopics() {
        for (query in listOf(
            "Δεν ξέρω τι να κάνω", "Θέλω να κάνω καταγγελία για μια εταιρεία",
            "Έχω μια αόριστη διαφορά", "Καθυστέρηση", "thelo na kano kataggelia",
            "Something went wrong", "I have a problem with a company", "My bill is wrong", "100 €"
        )) {
            assertTrue(query, suggestions(query, retriever, catalog, engine).isEmpty())
        }
    }

    @Test fun mixedTopicsRemainAvailableForConfirmation() {
        val query = "Η τράπεζα χρέωσε την κάρτα μου και χάθηκε το δέμα"
        val scores = retriever.search(query)
        val keys = suggestions(query, retriever, catalog, engine).map { it.key }
        assertTrue(keys.containsAll(listOf("banking", "courier")))
        val facts = mapOf("sector" to "courier", "event_date" to "2026-03-01", "prior_company_contact" to "false")
        fun matches(scores: Map<String, Double>) = engine.route(facts, scores).eligible.map { it.procedure.id }.toSet()
        assertTrue(matches(scores).isNotEmpty())
        assertEquals(matches(emptyMap()), matches(scores))
    }

    @Test fun modelGuessCannotDisplaceGreeklishParcelOrSupplyFacts() {
        val lexical = suggestions("xathike to dema mou", retriever, catalog, engine)
        assertEquals("courier", lexical.first().key)
        assertEquals(lexical, proposedTopics(lexical, "social_security"))
        assertTrue(proposedTopics(emptyList(), "submit").isEmpty())
        assertEquals("labour", proposedTopics(emptyList(), "labour").single().key)
        listOf("Τι χαρτιά χρειάζομαι;", "ti xartia xreiazomai", "which documents?")
            .forEach { assertEquals(Request.Evidence, requestFor(it)) }
        assertEquals(Request.Urgent, requestFor("κινδυνεύω τώρα"))
        assertEquals(Request.Deadline, requestFor("pote ligei i prothesmia"))
        val chat = ConversationState()
        repeat(55) { chat.add("turn $it", true) }
        assertEquals(48, chat.turns.size)
        chat.draft = "unsent"
        chat.proposals = lexical
        assertTrue(chat.intake.facts().isEmpty())
        chat.clear()
        assertTrue(chat.turns.isEmpty() && chat.draft.isEmpty() && chat.proposals.isEmpty())
    }
    @Test fun localizedHomeExamplesSuggestParcelsButDoNotOverrideGreeklish() {
        for ((language, query) in mapOf("sq" to "Pakoja më erdhi e dëmtuar", "ro" to "Coletul a ajuns deteriorat",
            "bg" to "Пратката ми пристигна повредена", "sr" to "Пакет ми је стигао оштећен",
            "tr" to "Kargom hasarlı geldi")) {
            assertEquals(query, "courier", suggestions(query, retriever, catalog, engine, language = language).first().key)
            assertEquals("tour", suggestions("taxidiotiko paketo", retriever, catalog, engine, language = language).first().key)
        }
    }
}
