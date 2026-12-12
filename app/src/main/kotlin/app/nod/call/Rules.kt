package app.nod.call

import app.nod.Extra
import app.nod.Level

enum class Verdict { LikelyScam, Suspicious, Verified, Promotion, Unknown, Urgent, Safe, Blocked }

enum class Handling { Ring, Mute, Block }

// What the user said after a call. Everything except Fine blocks the number.
enum class Tag { Scam, Telemarketer, LoanAgent, Delivery, Fine }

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

// The number is normalized, or null when the caller hid it.
fun decide(
    number: String?,
    reported: Boolean,
    tag: Tag?,
    calledJustNow: Boolean,
    level: Level,
    extras: Set<Extra>,
    hour: Int,
    expecting: Boolean,
): Decision {
    if (tag == Tag.Fine) return Decision(Verdict.Safe, Handling.Ring)
    if (tag != null) return Decision(Verdict.Blocked, Handling.Block)
    val verdict = when {
        number == null -> Verdict.Unknown
        reported -> Verdict.LikelyScam
        number.startsWith("+") -> Verdict.Suspicious
        number.length == 10 && (number.startsWith("1600") || number.startsWith("1601")) -> Verdict.Verified
        number.length == 10 && number.startsWith("140") -> Verdict.Promotion
        else -> Verdict.Unknown
    }
    if (calledJustNow && Extra.RingTwice in extras) {
        // A warning stays visible on repeat calls, because scammers redial too.
        return Decision(if (verdict == Verdict.Unknown) Verdict.Urgent else verdict, Handling.Ring)
    }
    // The user is waiting for a call and said so, which outranks every way of muting.
    if (expecting) return Decision(verdict, Handling.Ring)
    val night = Extra.QuietNights in extras && (hour >= 22 || hour < 7)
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
