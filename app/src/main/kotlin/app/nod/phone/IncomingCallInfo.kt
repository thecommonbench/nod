package app.nod.phone

import android.Manifest.permission.READ_CALL_LOG
import android.Manifest.permission.READ_CONTACTS
import android.content.Context
import android.graphics.ImageDecoder
import android.net.Uri
import android.provider.CallLog.Calls
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.PhoneLookup
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.scale
import app.nod.App
import app.nod.R
import app.nod.call.normalize
import app.nod.ui.RingColors
import com.google.i18n.phonenumbers.NumberParseException
import com.google.i18n.phonenumbers.PhoneNumberUtil
import java.util.Locale

// Enough to tell a photo's colours.
private const val Sample = 32

internal data class RingingInfo(
    val country: Locale? = null,
    val anyPreviousCall: Boolean? = null,
    val lastConversation: Pair<Long, Long>? = null,
    val mobile: Boolean = false,
    val photo: RingingPhoto? = null,
)

internal data class RingingPhoto(val image: ImageBitmap, val poster: Boolean, val colors: RingColors)

internal fun ringingInfo(context: Context, app: App, number: String, at: Long, contact: Contact?, photoSize: Int): RingingInfo {
    if (!app.isPhoneApp) return RingingInfo()
    val history = if (context.may(READ_CALL_LOG)) app.people.read(
        Uri.withAppendedPath(Calls.CONTENT_FILTER_URI, Uri.encode(number)),
        arrayOf(Calls.NUMBER, Calls.DATE, Calls.DURATION),
        "${Calls.DATE} < $at AND ${Calls.NUMBER_PRESENTATION} = ${Calls.PRESENTATION_ALLOWED}",
        "${Calls.DATE} DESC",
    ) {
        if (getString(0)?.let(::normalize) == number) getLong(1) to getLong(2) else null
    }.filterNotNull() else null
    val savedNumber = contact?.numbers?.firstOrNull { normalize(it) == number }
    val mobile = contact != null && savedNumber != null && context.may(READ_CONTACTS) && app.people.read(
        Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(savedNumber)),
        arrayOf(PhoneLookup.CONTACT_ID, PhoneLookup.NUMBER, PhoneLookup.TYPE),
    ) {
        getLong(0) == contact.id && getString(1)?.let(::normalize) == number && getInt(2) == Phone.TYPE_MOBILE
    }.any { it }
    val photo = (contact?.photo ?: contact?.thumb)?.let { uri ->
        runCatching {
            var poster = false
            val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                val shortSide = minOf(info.size.width, info.size.height)
                poster = shortSide >= 720
                // Its colours can't be read from a bitmap kept in graphics memory.
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.setTargetSampleSize((maxOf(info.size.width, info.size.height) / photoSize).coerceAtLeast(1))
            }
            val pixels = IntArray(Sample * Sample)
            bitmap.scale(Sample, Sample).getPixels(pixels, 0, Sample, 0, 0, Sample, Sample)
            RingingPhoto(bitmap.asImageBitmap(), poster, photoColors(pixels, Sample))
        }.getOrNull()
    }
    return RingingInfo(
        anyPreviousCall = history?.isNotEmpty(),
        lastConversation = history?.firstOrNull { it.second > 0 },
        mobile = mobile,
        photo = photo,
    )
}

internal fun countryOf(number: String): Locale? {
    if (!number.startsWith("+")) return null
    val regions = PhoneNumberUtil.getInstance()
    return try {
        val region = regions.getRegionCodeForNumber(regions.parse(number, "IN"))
        region?.takeIf { it.length == 2 }?.let { Locale.Builder().setRegion(it).build() }
    } catch (_: NumberParseException) {
        null
    }
}

private val Police = Regex("""\b(?:police|cop)\b|காவல்""", RegexOption.IGNORE_CASE)
private val Cbi = Regex("""\bcbi\b|சிபிஐ""", RegexOption.IGNORE_CASE)
private val Trai = Regex("""\btrai\b|டிராய்""", RegexOption.IGNORE_CASE)
private val Bank = Regex("""\bbank\b|வங்கி""", RegexOption.IGNORE_CASE)

internal fun callerClaim(name: String?) = when {
    name == null -> null
    Cbi.containsMatchIn(name) -> R.string.ring_claim_cbi
    Police.containsMatchIn(name) -> R.string.ring_claim_police
    Trai.containsMatchIn(name) -> R.string.ring_claim_trai
    Bank.containsMatchIn(name) -> R.string.ring_claim_bank
    else -> null
}
