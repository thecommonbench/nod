package app.nod.phone

import android.content.Context
import android.os.Build
import android.telecom.Call
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telecom.VideoProfile
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.nod.call.CallRecord
import app.nod.call.normalize
import java.util.UUID

// One call in progress. Mirrors Android's own object in Compose state, so the screen follows it.
@Suppress("DEPRECATION")
class LiveCall(val call: Call) {
    // A notification action can arrive after the next call starts.
    val id: String = UUID.randomUUID().toString()
    var state by mutableIntStateOf(call.state)
    var details: Call.Details by mutableStateOf(call.details)
    var contact by mutableStateOf<Contact?>(null)
    // What Nod made of it, for incoming calls from unsaved numbers.
    var checked by mutableStateOf<CallRecord?>(null)
    // Digits saved after a pause, such as an extension. They wait for the user's yes.
    var waiting by mutableStateOf<String?>(null)
    var inConference by mutableStateOf(call.parent != null)
    var canMerge by mutableStateOf(call.conferenceableCalls.isNotEmpty())

    val number get() = details.handle?.schemeSpecificPart?.let(::normalize)?.ifEmpty { null }
    val ringing get() = state == Call.STATE_RINGING
    val over get() = state == Call.STATE_DISCONNECTED || state == Call.STATE_DISCONNECTING
    val isConference get() = details.hasProperty(Call.Details.PROPERTY_CONFERENCE)

    fun answer() = call.answer(VideoProfile.STATE_AUDIO_ONLY)
    fun hangUp() = if (ringing) call.reject(false, null) else call.disconnect()
    fun merge() = call.conferenceableCalls.firstOrNull()?.let { call.conference(it) } ?: call.mergeConference()
}

// The calls Android has handed to Nod as the phone app, shared by the service, the call screen and the notices.
class Line {
    private val all = mutableStateListOf<LiveCall>()
    // People inside a conference are part of it, not calls of their own.
    val calls get() = all.filter { !it.inConference }
    val ringing get() = calls.find { it.ringing }
    val ongoing get() = calls.filter { !it.ringing && !it.over }.let { live ->
        live.firstOrNull { it.state != Call.STATE_HOLDING } ?: live.firstOrNull()
    }
    // The call the buttons act on: one that rings, then the one being spoken on, then one on hold.
    val main get() = ringing ?: ongoing ?: calls.firstOrNull()
    var routes by mutableStateOf(emptyList<CallRoute>())
    var route by mutableStateOf<CallRoute?>(null)
    var muted by mutableStateOf(false)
    var service: CallService? = null
    // While the call screen is open, it shows the label itself.
    var onScreen = false

    fun add(call: LiveCall) = all.add(call)
    fun remove(call: Call) = all.removeAll { it.call == call }
    fun clear() = all.clear()
}

data class CallRoute(val id: String, val type: Int, val name: CharSequence? = null)

class Sim(val handle: PhoneAccountHandle, val name: String)

// Android grants the phone app this access along with the role.
@Suppress("MissingPermission")
fun sims(context: Context): List<Sim> = runCatching {
    val telecom = context.getSystemService(TelecomManager::class.java)
    telecom.callCapablePhoneAccounts.map { Sim(it, telecom.getPhoneAccount(it)?.label?.toString().orEmpty()) }
}.getOrDefault(emptyList())

// Some networks send the caller's registered name (CNAP). Nobody checks it, so it is shown only for unsaved numbers.
val LiveCall.networkName get() = details.callerDisplayName?.trim()?.ifEmpty { null }
    ?.takeIf { contact == null && (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || details.contactDisplayName == null) && normalize(it) != number }
