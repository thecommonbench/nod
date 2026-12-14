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

// One call in progress, kept in Compose state so the screen follows it. Test builds also have pretend calls.
abstract class LiveCall(state: Int) {
    // A notification action can arrive after the next call starts.
    val id: String = UUID.randomUUID().toString()
    var state by mutableIntStateOf(state)
    val wasIncoming = state == Call.STATE_RINGING
    var contact by mutableStateOf<Contact?>(null)
    // What Nod made of it, for incoming calls from unsaved numbers.
    var checked by mutableStateOf<CallRecord?>(null)
    // Digits saved after a pause, such as an extension. They wait for the user's yes.
    var waiting by mutableStateOf<String?>(null)
    var inConference by mutableStateOf(false)

    abstract val number: String?
    abstract val startedAt: Long
    // Zero until someone answers.
    abstract val connectedAt: Long
    abstract val canHold: Boolean
    open val canMerge get() = false
    open val isConference get() = false
    open val networkName: String? get() = null
    open val sim: PhoneAccountHandle? get() = null
    open val endReason: String? get() = null

    val ringing get() = state == Call.STATE_RINGING
    val over get() = state == Call.STATE_DISCONNECTED || state == Call.STATE_DISCONNECTING
    val calling get() = !wasIncoming && connectedAt <= 0 && !over && state != Call.STATE_SELECT_PHONE_ACCOUNT

    abstract fun answer()
    abstract fun hangUp()
    abstract fun hold(on: Boolean)
    open fun merge() {}
    open fun pickSim(sim: Sim) {}
    open fun sendWaiting() {}
    // Null ends the tone.
    open fun tone(digit: Char?) {}
}

// Mirrors Android's own object.
@Suppress("DEPRECATION")
class TelecomCall(val call: Call) : LiveCall(call.state) {
    var declineRequested = false
    internal var outcomeHandled = false
    var details: Call.Details by mutableStateOf(call.details)
    var hasOthers by mutableStateOf(call.conferenceableCalls.isNotEmpty())

    init {
        inConference = call.parent != null
    }

    override val number get() = details.handle?.schemeSpecificPart?.let(::normalize)?.ifEmpty { null }
        ?.takeUnless { wasIncoming && details.handlePresentation != TelecomManager.PRESENTATION_ALLOWED }
    override val startedAt get() = details.creationTimeMillis
    override val connectedAt get() = details.connectTimeMillis
    override val canHold get() = details.can(Call.Details.CAPABILITY_HOLD)
    override val canMerge get() = hasOthers || details.can(Call.Details.CAPABILITY_MERGE_CONFERENCE)
    override val isConference get() = details.hasProperty(Call.Details.PROPERTY_CONFERENCE)
    override val sim: PhoneAccountHandle? get() = details.accountHandle
    override val endReason get() = details.disconnectCause?.label?.toString()?.ifEmpty { null }
    // Some networks send the caller's registered name (CNAP). Nobody checks it, so it is shown only for unsaved numbers.
    override val networkName get() = details.callerDisplayName?.trim()?.ifEmpty { null }
        ?.takeIf { details.callerDisplayNamePresentation == TelecomManager.PRESENTATION_ALLOWED }
        ?.takeIf { contact == null && (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || details.contactDisplayName == null) && normalize(it) != number }

    override fun answer() = call.answer(VideoProfile.STATE_AUDIO_ONLY)
    override fun hangUp() {
        if (ringing) {
            declineRequested = true
            call.reject(false, null)
        } else if (!over) {
            call.disconnect()
        }
    }
    override fun hold(on: Boolean) = if (on) call.hold() else call.unhold()
    override fun merge() = call.conferenceableCalls.firstOrNull()?.let { call.conference(it) } ?: call.mergeConference()
    override fun pickSim(sim: Sim) = call.phoneAccountSelected(sim.handle, false)
    override fun sendWaiting() {
        call.postDialContinue(true)
        waiting = null
    }
    override fun tone(digit: Char?) = if (digit == null) call.stopDtmfTone() else call.playDtmfTone(digit)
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
    var sound: Sound? = null
    internal var declinedScam by mutableStateOf<DeclinedScam?>(null)
    // While the call screen is open, it shows the label itself.
    var onScreen = false

    fun add(call: LiveCall) = all.add(call)
    fun find(call: Call) = all.filterIsInstance<TelecomCall>().find { it.call == call }
    fun remove(call: LiveCall) = all.remove(call)
    fun clear() = all.clear()
}

internal data class DeclinedScam(val number: String, val name: String)

// Where the sound of a call goes and whether the microphone is on.
interface Sound {
    fun setMuted(muted: Boolean)
    fun routeTo(route: CallRoute)
}

data class CallRoute(val id: String, val type: Int, val name: CharSequence? = null)

class Sim(val handle: PhoneAccountHandle, val name: String)

// Android grants the phone app this access along with the role.
@Suppress("MissingPermission")
fun sims(context: Context): List<Sim> = runCatching {
    val telecom = context.getSystemService(TelecomManager::class.java)
    telecom.callCapablePhoneAccounts.map { Sim(it, telecom.getPhoneAccount(it)?.label?.toString().orEmpty()) }
}.getOrDefault(emptyList())
