package app.nod.call

import android.content.Context
import android.telephony.PhoneNumberUtils
import android.util.LruCache
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.nod.R
import app.nod.ui.Mood
import app.nod.ui.Tone

class VerdictLook(@DrawableRes val icon: Int, val tone: Tone, @StringRes val name: Int, val mood: Mood = Mood.Calm)

fun Verdict.look() = when (this) {
    Verdict.LikelyScam -> VerdictLook(R.drawable.ic_police_car_fill, Tone.Scam, R.string.likely_scam, Mood.OnGuard)
    Verdict.Suspicious -> VerdictLook(R.drawable.ic_airplane_tilt_fill, Tone.Suspicious, R.string.suspicious, Mood.Suspicious)
    Verdict.Verified -> VerdictLook(R.drawable.ic_bank_fill, Tone.Verified, R.string.verified_line)
    Verdict.Promotion -> VerdictLook(R.drawable.ic_megaphone_simple_fill, Tone.Neutral, R.string.promotion)
    Verdict.Unknown -> VerdictLook(R.drawable.ic_user_fill, Tone.Neutral, R.string.unknown, Mood.Suspicious)
    Verdict.Urgent -> VerdictLook(R.drawable.ic_user_fill, Tone.Urgent, R.string.may_be_urgent)
    Verdict.Safe -> VerdictLook(R.drawable.ic_user_fill, Tone.Verified, R.string.safe)
    Verdict.Blocked -> VerdictLook(R.drawable.ic_prohibit_fill, Tone.Blocked, R.string.blocked)
}

@Composable
fun displayNumber(number: String?) = displayNumber(LocalContext.current, number)

// Android's own formatting is slow, and lists ask for the same numbers again and again.
private val formatted = LruCache<String, String>(500)

private fun format(number: String) = formatted[number] ?: (PhoneNumberUtils.formatNumber(number, "IN") ?: number).also { formatted.put(number, it) }

fun displayNumber(context: Context, number: String?): String = when {
    number == null -> context.getString(R.string.number_hidden)
    number.startsWith("+") -> format(number)
    number.length != 10 -> number
    number[0] in '6'..'9' -> "+91 ${number.take(5)} ${number.drop(5)}"
    number.startsWith("160") -> "${number.take(4)} ${number.substring(4, 7)} ${number.drop(7)}"
    number[0] == '1' -> "${number.take(3)} ${number.substring(3, 6)} ${number.drop(6)}"
    // A landline, which is written with the 0 that normalizing took off.
    else -> format("0$number")
}

// Shorter than the call card's wording, so a row stays on one line. The user's own tag says more than Nod's guess.
@Composable
fun shortDetail(call: CallRecord, tag: Tag?) = when {
    tag == Tag.Fine -> stringResource(R.string.detail_safe)
    tag != null -> stringResource(R.string.you_tagged, stringResource(tag.inSentence()))
    else -> when (call.verdict) {
        Verdict.LikelyScam -> stringResource(R.string.detail_reported)
        Verdict.Suspicious -> stringResource(R.string.international_number)
        Verdict.Verified -> stringResource(R.string.detail_verified, call.number.orEmpty().take(4))
        Verdict.Promotion -> stringResource(R.string.detail_promotion)
        Verdict.Urgent -> stringResource(R.string.card_urgent)
        Verdict.Safe -> stringResource(R.string.detail_safe)
        Verdict.Blocked -> stringResource(R.string.detail_blocked)
        Verdict.Unknown -> stringResource(if (call.firstCall) R.string.short_first_call else R.string.short_called_before)
    }
}
