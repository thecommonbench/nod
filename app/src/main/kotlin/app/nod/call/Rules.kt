package app.nod.call

import app.nod.Extra
import app.nod.Level

enum class Verdict { LikelyScam, Suspicious, Verified, Promotion, Unknown, Urgent, Safe, Blocked }

enum class Handling { Ring, Mute, Block }

// What the user said after a call. Deliveries keep ringing, because people want those calls.
enum class Tag(val blocks: Boolean) { Scam(true), Telemarketer(true), LoanAgent(true), Delivery(false), Fine(false) }

data class Decision(val verdict: Verdict, val handling: Handling)

const val RepeatWindow = 3 * 60_000L

// One spelling per number, so history and tags match however the network writes it: "+44…" abroad, bare national digits in India.
fun normalize(raw: String): String {
    val digits = raw.filter { it.isDigit() }
    return when {
        raw.trim().startsWith("+") -> if (digits.startsWith("91")) digits.drop(2) else "+$digits"
        digits.startsWith("00") -> normalize("+" + digits.drop(2))
        digits.length == 12 && digits.startsWith("91") -> digits.drop(2)
        digits.length == 11 && digits.startsWith("0") -> digits.drop(1)
        else -> digits
    }
}

// People type numbers with or without +91 or a leading zero, so each spelling counts. The number is normalized.
fun searchForms(number: String) = if (number.startsWith("+")) listOf(number, "00" + number.drop(1)) else listOf("0$number", "91$number")

// Times are minutes after midnight, and the night may run past it. Equal times mean no night at all.
fun isNight(minute: Int, from: Int, until: Int) = (minute - from).mod(1440) < (until - from).mod(1440)

// The number is normalized, or null when the caller hid it.
fun decide(
    number: String?,
    reported: Boolean,
    tag: Tag?,
    calledJustNow: Boolean,
    level: Level,
    extras: Set<Extra>,
    night: Boolean,
    expecting: Boolean,
    verified: List<String>,
    promotion: List<String>,
): Decision {
    if (tag != null) return if (tag.blocks) Decision(Verdict.Blocked, Handling.Block) else Decision(Verdict.Safe, Handling.Ring)
    val verdict = when {
        number == null -> Verdict.Unknown
        // Checked before reports, because TRAI doesn't allow these series to be marked as spam.
        number.length == 10 && verified.any(number::startsWith) -> Verdict.Verified
        number.length == 10 && promotion.any(number::startsWith) -> Verdict.Promotion
        reported -> Verdict.LikelyScam
        number.startsWith("+") -> Verdict.Suspicious
        else -> Verdict.Unknown
    }
    if (calledJustNow && Extra.RingTwice in extras) {
        // A warning stays visible on repeat calls, because scammers redial too.
        return Decision(if (verdict == Verdict.Unknown) Verdict.Urgent else verdict, Handling.Ring)
    }
    // The user is waiting for a call and said so, which outranks every way of muting.
    if (expecting) return Decision(verdict, Handling.Ring)
    val mute = when (verdict) {
        // TRAI doesn't allow apps to treat these as spam, and a bank's fraud alert can come at any hour.
        Verdict.Verified -> false
        Verdict.LikelyScam -> night || level != Level.Label
        Verdict.Suspicious -> night || Extra.RingAbroad !in extras
        Verdict.Promotion -> night || Extra.MutePromo in extras
        else -> night || level == Level.MuteUnknowns
    }
    return Decision(verdict, if (mute) Handling.Mute else Handling.Ring)
}
