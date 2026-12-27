package gr.myrights.app.ui

import android.content.Context
import kotlinx.serialization.json.Json

/**
 * Only shipped text goes through this lookup. Never translate case notes, typed
 * answers, identifiers, official URLs, receipt labels or the routing catalog.
 */
internal object Translations {
    val languages = setOf("sq", "ro", "bg", "sr", "tr")
    private val slot = Regex("""\{([0-9]+)\}""")
    @Volatile private var lookup: Map<String, String> = emptyMap()

    fun load(context: Context, language: String) {
        lookup = if (language in languages) {
            context.assets.open("languages/$language.json").bufferedReader().use {
                Json.decodeFromString<Map<String, String>>(it.readText())
            }
        } else emptyMap()
    }

    fun render(original: String, args: Array<out Any?>): String {
        val translated = lookup[original] ?: original
        if (args.isEmpty()) return translated
        return slot.replace(translated) { match ->
            match.groupValues[1].toIntOrNull()?.let { args.getOrNull(it) }?.toString() ?: match.value
        }
    }
}

internal fun tr(original: String, vararg args: Any?) = Translations.render(original, args)
internal fun translatedLines(original: String, translate: (String) -> String = { tr(it) }) =
    original.lines().joinToString("\n", transform = translate)
