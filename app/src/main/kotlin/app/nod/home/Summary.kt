package app.nod.home

import android.content.Context
import android.text.format.DateUtils
import app.nod.R
import app.nod.call.CallRecord
import app.nod.call.Handling
import app.nod.call.Verdict
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

enum class Filter { All, Scams, Muted, Blocked }

val CallRecord.risky get() = verdict == Verdict.LikelyScam || verdict == Verdict.Suspicious

fun Filter.matches(call: CallRecord) = when (this) {
    Filter.All -> true
    Filter.Scams -> call.risky
    Filter.Muted -> call.handling == Handling.Mute
    Filter.Blocked -> call.handling == Handling.Block
}

// People type numbers with or without +91 or a leading zero, so each spelling counts.
fun CallRecord.hasNumber(query: String): Boolean {
    val digits = query.filter { it.isDigit() }
    if (number == null || digits.isEmpty()) return false
    val spellings = if (number.startsWith("+")) listOf(number, "00" + number.drop(1)) else listOf("0$number", "91$number")
    return spellings.any { digits in it }
}

fun List<CallRecord>.inLast(days: Int, now: Long) = filter { it.at > now - days * 86_400_000L }

fun List<CallRecord>.byDay(zone: ZoneId): Map<LocalDate, List<CallRecord>> = groupBy { Instant.ofEpochMilli(it.at).atZone(zone).toLocalDate() }

fun dayName(context: Context, at: Long): String {
    val day = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate()
    return when (day) {
        LocalDate.now() -> context.getString(R.string.today)
        LocalDate.now().minusDays(1) -> context.getString(R.string.yesterday)
        else -> DateUtils.formatDateTime(context, at, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_ALL)
    }
}
