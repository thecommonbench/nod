package app.nod.phone

import android.annotation.SuppressLint
import android.os.Build
import android.os.OutcomeReceiver
import android.os.PowerManager
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.CallEndpoint
import android.telecom.CallEndpointException
import android.telecom.DisconnectCause
import android.telecom.InCallService
import androidx.annotation.RequiresApi
import app.nod.app
import app.nod.call.Handling
import app.nod.call.Verdict
import app.nod.call.displayNumber
import app.nod.localized
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

// Android binds this while Nod is the phone app and there is a call. Android itself rings, vibrates and handles emergency calls.
class CallService : InCallService(), Sound {
    private val line by lazy { app.line }
    private val notices by lazy { CallNotices(app) }
    private val lookups = mutableMapOf<Call, Job>()
    private val callbacks = mutableMapOf<Call, Call.Callback>()
    private var endpoints = emptyList<CallEndpoint>()
    // Turns the screen off at the ear, so a cheek can't press buttons.
    private val near by lazy { getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "nod:call") }

    override fun onCreate() {
        super.onCreate()
        line.sound = this
    }

    override fun onCallAdded(call: Call) {
        val live = TelecomCall(call)
        val incoming = live.wasIncoming
        line.add(live)
        val callback = Follow(live)
        callbacks[call] = callback
        call.registerCallback(callback)
        lookups[call] = app.scope.launch {
            live.contact = live.number?.let { withContext(Dispatchers.IO) { app.people.find(it) } }
            refresh()
            if (!incoming) return@launch
            app.calls.checked(live.startedAt, live.number).collect {
                live.checked = it
                refresh()
            }
        }
        // An incoming call opens the screen through its notice, which Android turns into a banner while the phone is in use.
        if (!incoming) startActivity(CallActivity.intent(this))
        refresh()
    }

    override fun onCallRemoved(call: Call) {
        lookups.remove(call)?.cancel()
        callbacks.remove(call)?.let(call::unregisterCallback)
        val live = line.find(call)
        if (live != null) line.remove(live)
        refresh()
        if (live != null) afterRinging(live, call.details)
    }

    private fun afterRinging(live: TelecomCall, details: Call.Details) {
        if (!live.wasIncoming || details.connectTimeMillis > 0 || app.prefs.paused || live.contact != null) return
        val number = live.number
        val cause = details.disconnectCause?.code
        val declined = cause == DisconnectCause.REJECTED || (live.declineRequested && cause == DisconnectCause.LOCAL)
        val missed = cause == DisconnectCause.MISSED
        if ((!declined && !missed) || live.outcomeHandled) return
        live.outcomeHandled = true
        val name = live.networkName ?: displayNumber(app.localized(app), number)
        val checked = live.checked
        if (declined && number != null && checked?.verdict == Verdict.LikelyScam && line.onScreen && line.main?.over != false) {
            line.declinedScam = DeclinedScam(number, name)
            return
        }
        app.scope.launch {
            val result = checked ?: withTimeoutOrNull(3_000) {
                app.calls.checked(details.creationTimeMillis, number).first { it != null }
            } ?: return@launch
            if (app.prefs.paused) return@launch
            when {
                declined && number != null && result.verdict == Verdict.LikelyScam -> app.notices.offerScamBlock(number, name, declined = true)
                missed && number != null && result.handling == Handling.Mute && result.verdict == Verdict.LikelyScam ->
                    app.notices.offerScamBlock(number, name, declined = false)
                missed && result.handling == Handling.Mute -> app.notices.silenced(result)
            }
        }
    }

    override fun onBringToForeground(showDialpad: Boolean) {
        startActivity(CallActivity.intent(this).putExtra(CallActivity.ShowDialpad, showDialpad))
    }

    @Deprecated("The newer calls need Android 14")
    @Suppress("DEPRECATION")
    override fun onCallAudioStateChanged(state: CallAudioState) {
        line.muted = state.isMuted
        // Android 14 has newer calls for this, but may only make them once the sound moves, so a call needs this one to start from.
        if (endpoints.isEmpty()) line.routes = listOf(CallAudioState.ROUTE_EARPIECE, CallAudioState.ROUTE_WIRED_HEADSET, CallAudioState.ROUTE_BLUETOOTH, CallAudioState.ROUTE_SPEAKER)
            .filter { state.supportedRouteMask and it != 0 }.map { CallRoute(it.toString(), it) }
        if (line.route?.type != state.route) line.route = line.routes.firstOrNull { it.type == state.route } ?: line.route
        refresh()
    }

    @RequiresApi(34)
    override fun onCallEndpointChanged(callEndpoint: CallEndpoint) {
        line.route = callEndpoint.toRoute()
        refresh()
    }

    @RequiresApi(34)
    override fun onAvailableCallEndpointsChanged(availableEndpoints: List<CallEndpoint>) {
        endpoints = availableEndpoints
        line.routes = endpoints.map { it.toRoute() }
        line.route = line.routes.find { it.id == line.route?.id } ?: line.routes.find { it.type == line.route?.type } ?: line.route
        refresh()
    }

    override fun onMuteStateChanged(isMuted: Boolean) {
        line.muted = isMuted
    }

    @RequiresApi(34)
    private fun CallEndpoint.toRoute(): CallRoute {
        val type = when (endpointType) {
            CallEndpoint.TYPE_EARPIECE -> CallAudioState.ROUTE_EARPIECE
            CallEndpoint.TYPE_WIRED_HEADSET -> CallAudioState.ROUTE_WIRED_HEADSET
            CallEndpoint.TYPE_BLUETOOTH -> CallAudioState.ROUTE_BLUETOOTH
            CallEndpoint.TYPE_SPEAKER -> CallAudioState.ROUTE_SPEAKER
            else -> 0
        }
        return CallRoute(identifier.toString(), type, endpointName)
    }

    @Suppress("DEPRECATION")
    override fun routeTo(route: CallRoute) {
        val endpoint = endpoints.firstOrNull { Build.VERSION.SDK_INT >= 34 && it.identifier.toString() == route.id }
        if (Build.VERSION.SDK_INT < 34 || endpoint == null) {
            setAudioRoute(route.type)
        } else {
            requestCallEndpointChange(endpoint, mainExecutor, object : OutcomeReceiver<Void, CallEndpointException> {
                override fun onResult(result: Void?) {}
                override fun onError(error: CallEndpointException) {}
            })
        }
    }

    override fun onDestroy() {
        lookups.values.forEach { it.cancel() }
        callbacks.forEach { (call, callback) -> call.unregisterCallback(callback) }
        line.route = null
        line.routes = emptyList()
        line.muted = false
        line.clear()
        line.sound = null
        refresh()
        super.onDestroy()
    }

    // The lock is held for a whole call, however long, and refresh always lets it go.
    @SuppressLint("Wakelock", "WakelockTimeout")
    @Suppress("DEPRECATION")
    private fun refresh() {
        notices.show(line)
        // A call nobody has placed elsewhere is at the ear.
        val atEar = line.ongoing != null && (line.route == null || line.route?.type == CallAudioState.ROUTE_EARPIECE)
        if (atEar && !near.isHeld) near.acquire()
        if (!atEar && near.isHeld) near.release(PowerManager.RELEASE_FLAG_WAIT_FOR_NO_PROXIMITY)
    }

    private inner class Follow(private val live: TelecomCall) : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) {
            live.state = state
            if (state == Call.STATE_DISCONNECTED) afterRinging(live, call.details)
            refresh()
        }

        override fun onDetailsChanged(call: Call, details: Call.Details) {
            live.details = details
            refresh()
        }

        override fun onPostDialWait(call: Call, remaining: String) {
            live.waiting = remaining
        }

        override fun onParentChanged(call: Call, parent: Call?) {
            live.inConference = parent != null
            refresh()
        }

        override fun onConferenceableCallsChanged(call: Call, others: List<Call>) {
            live.hasOthers = others.isNotEmpty()
        }
    }
}
