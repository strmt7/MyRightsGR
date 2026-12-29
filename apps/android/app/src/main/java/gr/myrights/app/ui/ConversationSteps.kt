package gr.myrights.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import gr.myrights.domain.CatalogPackage
import gr.myrights.domain.ProcedureRecord
import gr.myrights.domain.Walkthrough
import gr.myrights.retrieval.GreekTextNormalizer

// Guide controls are navigation only. They never confirm eligibility, mark a
// task done, store a case fact or tell a language model that something happened.
internal sealed interface StepMove {
    data object Next : StepMove
    data object Back : StepMove
    data object Last : StepMove
    data object All : StepMove
    data class Number(val number: Int) : StepMove
}

private val stepNumber = Regex(
    """(?:βημα|vima|bhma|step|hapi|pasul|стъпка|корак|korak|adim) ([0-9]{1,3})"""
)

// Match an entire utterance. A time sequence in a story or a request about
// the next deadline must never advance a guide.
internal fun stepCommand(raw: String): StepMove? {
    val text = GreekTextNormalizer.normalize(raw).replace('ı', 'i')
    return when (text) {
        "και μετα", "μετα τι", "και επειτα", "τι κανω μετα", "τι ακολουθει", "επομενο βημα", "το επομενο βημα",
        "ποιο ειναι το επομενο βημα", "συνεχισε", "επομενο", "kai meta", "meta ti", "kai epeita",
        "ti kano meta", "ti kanw meta", "epomeno vima", "epomeno bhma", "epomeno", "synehise", "sinexise",
        "and then", "then what", "and then what", "what comes next", "what next", "what s next",
        "what is the next step", "what do i do next", "what happens next", "next", "next step", "go on",
        "po pastaj", "hapi tjeter", "hapi i radhes", "ce urmeaza", "pasul urmator", "urmatorul pas",
        "какво следва", "следваща стъпка", "напред", "шта даље", "следећи корак", "sta dalje",
        "sledeci korak", "sonra ne", "sonraki adim" -> StepMove.Next
        "προηγουμενο", "προηγουμενο βημα", "το προηγουμενο βημα", "δειξε μου το προηγουμενο βημα",
        "proigoumeno vima", "prohgoumeno bhma", "proigoumeno", "go back a step", "previous step", "one step back",
        "hapi i meparshem", "pasul anterior", "предишна стъпка", "претходни корак", "prethodni korak",
        "onceki adim" -> StepMove.Back
        "απο την αρχη", "πρωτο βημα", "το πρωτο βημα", "τι κανω πρωτα", "απο που ξεκιναω",
        "apo tin arxi", "proto vima", "prwto bhma", "ti kano prota", "τι πρεπει να κανω πρωτα",
        "first step", "what do i do first", "where do i start", "start from the beginning", "hapi i pare",
        "primul pas", "първа стъпка", "први корак", "prvi korak", "ilk adim" -> StepMove.Number(1)
        "τελευταιο βημα", "το τελευταιο βημα", "teleftaio vima", "last step", "final step",
        "hapi i fundit", "ultimul pas", "последна стъпка", "последњи корак", "poslednji korak",
        "son adim" -> StepMove.Last
        "ολα τα βηματα", "δειξε μου ολα τα βηματα", "δειξε μου τα βηματα", "ποια ειναι τα βηματα",
        "ola ta vimata", "ola ta bhmata", "show all steps", "all steps", "what are the steps", "show me the steps",
        "te gjithe hapat", "toti pasii", "всички стъпки", "сви кораци", "svi koraci", "tum adimlar" -> StepMove.All
        else -> stepNumber.matchEntire(text)?.takeUnless {
            raw.any { char -> char in "-−+" }
        }?.let { StepMove.Number(it.groupValues[1].toInt()) }
    }
}

// Bind the position to the same edition, route and confirmed answers. Asking
// for sources in the middle of a sequence leaves a bookmark for “and then?”.
internal data class GuideKey(val edition: String, val procedureId: String, val facts: Map<String, String>)
internal enum class StepBoundary { Start, End, Missing }
internal data class StepPosition(
    val key: GuideKey,
    val index: Int,
    val all: Boolean = false,
    val boundary: StepBoundary? = null
)

internal class GuideSequence(private val key: GuideKey, val walk: Walkthrough) {
    init { require(!walk.alternatives && walk.items.isNotEmpty()) }

    fun current(saved: StepPosition?): StepPosition? = saved?.takeIf {
        it.key == key && it.index in walk.items.indices
    }

    fun move(saved: StepPosition?, move: StepMove): StepPosition {
        val page = current(saved)
        val index = page?.index ?: 0
        val last = walk.items.lastIndex
        return when (move) {
            StepMove.All -> StepPosition(key, index, all = true)
            StepMove.Last -> StepPosition(key, last)
            StepMove.Back -> if (index > 0) StepPosition(key, index - 1)
                else StepPosition(key, 0, boundary = StepBoundary.Start)
            StepMove.Next -> when {
                page == null -> StepPosition(key, 0)
                index < last -> StepPosition(key, index + 1)
                else -> StepPosition(key, last, boundary = StepBoundary.End)
            }
            is StepMove.Number -> if (move.number in 1..walk.items.size) StepPosition(key, move.number - 1)
                else StepPosition(key, index, boundary = StepBoundary.Missing)
        }
    }

    fun heading(position: StepPosition, greek: Boolean): String {
        val number = position.index + 1
        val count = walk.items.size
        return if (greek) "Βήμα $number από $count" else tr("Step {0} of {1}", number, count)
    }

    fun explanation(position: StepPosition, greek: Boolean): String? = when (position.boundary) {
        StepBoundary.Start -> if (greek) "Είστε ήδη στο πρώτο βήμα." else tr("You’re already at the first step.")
        StepBoundary.End -> if (greek) "Αυτό είναι το τελευταίο βήμα του οδηγού."
            else tr("This is the last step in the guide.")
        StepBoundary.Missing -> if (greek) "Επιλέξτε βήμα από το 1 έως το ${walk.items.size}."
            else tr("Choose a step from 1 to {0}.", walk.items.size)
        null -> null
    }

    fun reply(position: StepPosition, greek: Boolean): String {
        if (position.all) return walk.asReply(greek)
        val item = walk.items[position.index]
        return listOfNotNull(heading(position, greek), explanation(position, greek),
            if (greek) item.textEl else tr(item.textEn)).joinToString("\n")
    }
}

internal fun guideSequence(
    choice: ProcedureRecord, catalog: CatalogPackage, facts: Map<String, String>,
    now: java.time.Instant = java.time.Instant.now()
): GuideSequence? = currentWalkthrough(choice, catalog, now)?.takeUnless { it.alternatives }?.let {
    GuideSequence(GuideKey(catalog.catalogVersion, choice.id, facts.toMap()), it)
}

@Composable
internal fun GuidedStep(
    sequence: GuideSequence, position: StepPosition, catalog: CatalogPackage, greek: Boolean,
    navigate: (StepMove, String) -> Unit
) {
    val index = position.index
    val walk = sequence.walk
    if (position.all) {
        val label = if (greek) "Ένα βήμα τη φορά" else tr("One step at a time")
        OutlinedButton({ navigate(StepMove.Number(index + 1), label) }, Modifier.testTag("chat-steps-single")) {
            Text(label)
        }
        GuideSteps(walk, catalog, greek)
        return
    }
    val item = walk.items[index]
    val caption = sequence.heading(position, greek)
    val explanation = sequence.explanation(position, greek)
    Column(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(caption, Modifier.testTag("chat-step-" + (index + 1)).semantics { heading() },
            style = fonts.titleSmall, color = colors.primary)
        if (explanation != null) Text(explanation, style = fonts.bodyMedium, color = colors.onSurfaceVariant)
        Text(if (greek) item.textEl else tr(item.textEn))
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (index > 0) {
            val label = if (greek) "Προηγούμενο βήμα" else tr("Previous step")
            OutlinedButton({ navigate(StepMove.Back, label) }, Modifier.testTag("chat-step-back")) { Text(label) }
        }
        if (index < walk.items.lastIndex) {
            val label = if (greek) "Επόμενο βήμα" else tr("Next step")
            Button({ navigate(StepMove.Next, label) }, Modifier.testTag("chat-step-next")) { Text(label) }
        }
        val label = if (greek) "Όλα τα βήματα" else tr("All steps")
        TextButton({ navigate(StepMove.All, label) }, Modifier.testTag("chat-step-all")) { Text(label) }
    }
    StepLinks(item.sourceIds, catalog, greek)
}

@Composable
internal fun StepLinks(ids: List<String>, catalog: CatalogPackage, greek: Boolean) {
    ids.forEach { id ->
        catalog.sourceById(id)?.let { source ->
            ReferenceLink(id, catalog, greek, if (greek) source.titleEl else tr(source.titleEn))
        }
    }
}
