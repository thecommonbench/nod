package app.nod.phone

import android.content.Context
import android.text.format.DateUtils
import app.nod.call.CallRecord
import app.nod.call.Verdict
import app.nod.call.displayNumber
import app.nod.call.searchForms
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

// The call list as one flat run of headings and rows, with every text ready, so scrolling only has to draw.
sealed interface CallItem

data class CallDay(val at: Long) : CallItem

// One or more calls in a row with the same person. First and last round off the day's card.
data class CallRow(
    val id: Long,
    val title: String,
    val detail: String,
    val number: String?,
    val dialString: String?,
    val kind: Kind,
    val at: Long,
    val day: LocalDate,
    val count: Int,
    val saved: Boolean,
    val contact: Contact?,
    val verdict: Verdict?,
    val searchNumbers: List<String>,
    val first: Boolean = false,
    val last: Boolean = false,
) : CallItem

// Whole once no older calls are left to read.
class CallList(val rows: List<CallRow>, val whole: Boolean) {
    val items = rows.byDay()
}

fun List<CallRow>.byDay(): List<CallItem> = flatMapIndexed { i, row ->
    val first = getOrNull(i - 1)?.day != row.day
    val shown = row.copy(first = first, last = getOrNull(i + 1)?.day != row.day)
    if (first) listOf(CallDay(row.at), shown) else listOf(shown)
}

// Until the contacts are read, the name Android kept with the call stands in. The newest checked call decides the label.
fun callList(words: Context, log: List<LoggedCall>, people: Map<String, Contact>?, checked: List<CallRecord>, whole: Boolean): CallList {
    val zone = ZoneId.systemDefault()
    val day = { at: Long -> Instant.ofEpochMilli(at).atZone(zone).toLocalDate() }
    val verdicts = checked.asReversed().associate { it.number to it.verdict }
    return CallList(log.inRows(day).map { calls ->
        val call = calls[0]
        val contact = people?.get(call.number)
        val name = if (people == null) call.cachedName else contact?.name
        CallRow(
            call.id, name ?: displayNumber(words, call.number),
            "${words.getString(call.kind.label)} · ${DateUtils.formatDateTime(words, call.at, DateUtils.FORMAT_SHOW_TIME)}",
            call.number, call.dialString, call.kind, call.at, day(call.at), calls.size, name != null, contact, verdicts[call.number].takeIf { name == null },
            call.number?.let(::searchForms).orEmpty(),
        )
    }, whole)
}

// What was typed, cleaned up once and then checked against everyone.
class Search(typed: String) {
    private val words = typed.trim()

    // Letters mean a name, so the 2 in "Flat 2B" doesn't bring up every number with a 2.
    private val digits = if (typed.any { it.isLetter() }) "" else typed.filter { it.isDigit() }
    private val keys = if (typed.any { it in "*#,;" }) "" else digits

    fun finds(call: CallRow) = matches(call.title, call.searchNumbers)

    fun finds(contact: Contact) = matches(contact.name, contact.searchNumbers)

    // On the keypad a name can be spelled too: 7284 finds Ravi.
    fun findsByKeys(contact: Contact) = keys.isNotEmpty() && contact.numbers.isNotEmpty() &&
        (contact.keys.any { it.startsWith(keys) } || contact.searchNumbers.any { keys in it })

    private fun matches(name: String, numbers: List<String>) =
        name.contains(words, ignoreCase = true) || digits.isNotEmpty() && numbers.any { digits in it }
}

// Which part of the title was searched for. Numbers are shown with spaces that nobody types.
fun matchIn(title: String, typed: String): IntRange? {
    val words = typed.trim()
    if (words.isEmpty()) return null
    val at = title.indexOf(words, ignoreCase = true)
    if (at >= 0) return at until at + words.length
    val digits = typed.filter { it.isDigit() }.trimStart('0')
    if (digits.isEmpty() || typed.any { it.isLetter() }) return null
    val places = title.indices.filter { title[it].isDigit() }
    val start = places.map { title[it] }.joinToString("").indexOf(digits)
    return if (start < 0) null else places[start]..places[start + digits.length - 1]
}
