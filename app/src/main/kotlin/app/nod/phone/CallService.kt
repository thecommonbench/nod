package app.nod.phone

import android.annotation.SuppressLint
import android.os.PowerManager
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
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
    // Turns the screen off at the ear, so a cheek can't press buttons.
    private val near by lazy { getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "nod:call") }

    override fun onCreate() {
        super.onCreate()
        line.service = this
    }

    override fun onCallAdded(call: Call) {
        val live = LiveCall(call)
        line.add(live)
        call.registerCallback(Follow(live))
        lookups[call] = app.scope.launch {
            live.contact = live.number?.let { withContext(Dispatchers.IO) { app.people.find(it) } }
            refresh()
            if (!live.ringing) return@launch
            app.calls.checked(live.details.creationTimeMillis).collect {
                val first = live.checked == null
                live.checked = it
                refresh()
                // After the notice, because drawing the card takes time and the Answer button must not wait for it.
                if (it != null && first && live.ringing && !line.onScreen) app.card.show(it)
            }
        }
        // An incoming call opens the screen through its notice, which Android turns into a banner while the phone is in use.
        if (!live.ringing) startActivity(CallActivity.intent(this))
        refresh()
    }

    override fun onCallRemoved(call: Call) {
        lookups.remove(call)?.cancel()
        line.remove(call)
        refresh()
    }

    @Deprecated("The newer calls need Android 14")
    @Suppress("DEPRECATION")
    override fun onCallAudioStateChanged(state: CallAudioState) {
        line.audio = state
        refresh()
    }

    override fun onDestroy() {
        lookups.values.forEach { it.cancel() }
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
        val atEar = line.main?.let { !it.ringing && !it.over } == true && line.audio?.route == CallAudioState.ROUTE_EARPIECE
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
