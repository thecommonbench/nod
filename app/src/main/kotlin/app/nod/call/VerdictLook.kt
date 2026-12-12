package app.nod.call

import android.content.Context
import android.telephony.PhoneNumberUtils
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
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

fun displayNumber(context: Context, number: String?): String = when {
    number == null -> context.getString(R.string.number_hidden)
    number.startsWith("+") -> PhoneNumberUtils.formatNumber(number, "IN") ?: number
    number.length != 10 -> number
    number[0] in '6'..'9' -> "+91 ${number.take(5)} ${number.drop(5)}"
    number.startsWith("160") -> "${number.take(4)} ${number.substring(4, 7)} ${number.drop(7)}"
    else -> "${number.take(3)} ${number.substring(3, 6)} ${number.drop(6)}"
}
