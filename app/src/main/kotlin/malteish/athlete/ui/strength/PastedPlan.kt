package malteish.athlete.ui.strength

import androidx.annotation.StringRes
import malteish.athlete.R
import malteish.athlete.plan.Routine
import malteish.athlete.plan.RoutineExchange
import malteish.athlete.strength.Catalogue
import malteish.athlete.strength.checkCatalogue

/** What an import offers for the preview, from a file or from copied text. Throws if anything in it is not valid. */
internal fun readPlan(text: String, catalogue: Catalogue): List<Routine> =
    RoutineExchange.parse(text).routines.onEach { it.checkCatalogue(catalogue) }

internal sealed interface PastedPlan {
    data class Read(val routines: List<Routine>) : PastedPlan

    enum class Problem(@StringRes val message: Int) : PastedPlan {
        EMPTY(R.string.paste_empty), NO_TEXT(R.string.paste_no_text), TOO_LARGE(R.string.paste_too_large), INVALID(R.string.paste_invalid)
    }
}

/** Reads a plan copied from a chat. [copied] is null if the clipboard holds something other than text. */
internal fun readPastedPlan(copied: String?, catalogue: Catalogue): PastedPlan {
    if (copied == null) return PastedPlan.Problem.NO_TEXT
    if (copied.isBlank()) return PastedPlan.Problem.EMPTY
    if (copied.toByteArray().size > RoutineExchange.MAX_BYTES) return PastedPlan.Problem.TOO_LARGE
    return try {
        PastedPlan.Read(readPlan(withoutCodeFence(copied), catalogue))
    } catch (_: Exception) {
        // The message quotes the copied text, so the exception goes no further than this, not into the log either.
        PastedPlan.Problem.INVALID
    }
}

/** Takes off blank space around the text and a code fence on lines of its own. Anything else stays for the parser to refuse. */
private fun withoutCodeFence(copied: String): String {
    val text = copied.trim()
    val opening = text.substringBefore('\n').trimEnd()
    val closing = text.substringAfterLast('\n').trim()
    val fenced = (opening == "```" || opening == "```json") && closing == "```"
    return if (fenced) text.substringAfter('\n').substringBeforeLast('\n') else text
}
