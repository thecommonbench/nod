package app.nod.phone

import android.annotation.SuppressLint
import android.os.Build
import android.os.OutcomeReceiver
import android.os.PowerManager
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.CallEndpoint
import android.telecom.CallEndpointException
import android.telecom.InCallService
import androidx.annotation.RequiresApi
import app.nod.app
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Android binds this while Nod is the phone app and there is a call. Android itself rings, vibrates and handles emergency calls.
class CallService : InCallService() {
    private val line by lazy { app.line }
    private val notices by lazy { CallNotices(app) }
    private val lookups = mutableMapOf<Call, Job>()
    private val callbacks = mutableMapOf<Call, Call.Callback>()
    private var endpoints = emptyList<CallEndpoint>()
    // Turns the screen off at the ear, so a cheek can't press buttons.
    private val near by lazy { getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "nod:call") }

    override fun onCreate() {
        super.onCreate()
        line.service = this
    }

    override fun onCallAdded(call: Call) {
        val live = LiveCall(call)
        val incoming = live.ringing
        line.add(live)
        val callback = Follow(live)
        callbacks[call] = callback
        call.registerCallback(callback)
        lookups[call] = app.scope.launch {
            live.contact = live.number?.let { withContext(Dispatchers.IO) { app.people.find(it) } }
            refresh()
            if (!incoming) return@launch
            app.calls.checked(live.details.creationTimeMillis).collect {
                val first = live.checked == null
                live.checked = it
                refresh()
                // After the notice, because drawing the card takes time and the Answer button must not wait for it.
                if (it != null && first && live.ringing && !line.onScreen) app.card.show(it)
            }
        }
        // An incoming call opens the screen through its notice, which Android turns into a banner while the phone is in use.
        if (!incoming) startActivity(CallActivity.intent(this))
        refresh()
    }

    override fun onCallRemoved(call: Call) {
        lookups.remove(call)?.cancel()
        callbacks.remove(call)?.let(call::unregisterCallback)
        line.remove(call)
        refresh()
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
        if (endpoints.isEmpty() || line.route == null) line.route = line.routes.firstOrNull { it.type == state.route }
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
    fun routeTo(route: CallRoute) {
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
        line.service = null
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

    private inner class Follow(private val live: LiveCall) : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) {
            live.state = state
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
            live.canMerge = others.isNotEmpty()
        }
    }
}
