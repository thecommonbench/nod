package app.nod.home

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

fun List<CallRecord>.inLast(days: Int, now: Long) = filter { it.at > now - days * 86_400_000L }

fun List<CallRecord>.byDay(zone: ZoneId): Map<LocalDate, List<CallRecord>> = groupBy { Instant.ofEpochMilli(it.at).atZone(zone).toLocalDate() }
