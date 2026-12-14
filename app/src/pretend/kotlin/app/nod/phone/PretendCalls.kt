package app.nod.phone

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.provider.Settings
import android.telecom.Call
import android.telecom.CallAudioState
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.nod.App
import app.nod.call.normalize
import app.nod.ui.Card
import app.nod.ui.Nod
import app.nod.ui.PillButton
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

// Its text is never shipped or translated.
@Composable
fun PretendCalls(app: App) {
    val context = LocalContext.current
    if (!context.isPhoneApp) return
    Card(Modifier.padding(top = 12.dp)) {
        Column(Modifier.padding(horizontal = 4.dp, vertical = 16.dp), Arrangement.spacedBy(12.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Give me a call", fontWeight = FontWeight.SemiBold)
                Text("A pretend call from one of your contacts. Only in this test app.", color = Nod.colors.secondary, style = Nod.type.small)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton("With photo", { app.pretendCall(photo = true) }, Modifier.weight(1f), strong = false)
                PillButton("Without photo", { app.pretendCall(photo = false) }, Modifier.weight(1f), strong = false)
            }
        }
    }
}

private fun App.pretendCall(photo: Boolean) {
    scope.launch {
        val contact = people.contacts.filterNotNull().first().filter { (it.photo != null) == photo && it.name.isNotBlank() && it.numbers.isNotEmpty() }.randomOrNull()
        if (contact == null) {
            val missing = if (photo) "No contact with a photo" else "No contact without a photo"
            return@launch Toast.makeText(this@pretendCall, missing, Toast.LENGTH_SHORT).show()
        }
        // A real call always goes first.
        if (line.calls.isNotEmpty()) return@launch
        val call = PretendCall(this@pretendCall, contact)
        line.add(call)
        startActivity(CallActivity.intent(this@pretendCall))
        call.ring()
        snapshotFlow { line.calls.any { it !== call } || call !in line.calls }.first { it }
        call.hangUp()
    }
}

// Rings and talks to nobody, and never reaches Android's calls or call log.
private class PretendCall(private val app: App, caller: Contact) : LiveCall(Call.STATE_RINGING), Sound {
    private val line = app.line
    private val ringtone = RingtoneManager.getRingtone(app, Settings.System.DEFAULT_RINGTONE_URI)?.apply {
        audioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE).build()
    }
    // Android silences real calls when the power button is pressed, but doesn't know about this one.
    private val screenOff = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            ringtone?.stop()
        }
    }
    override val number = normalize(caller.numbers[0])
    override val startedAt = System.currentTimeMillis()
    override var connectedAt by mutableLongStateOf(0)
    override val canHold get() = state == Call.STATE_ACTIVE

    init {
        contact = caller
    }

    fun ring() {
        ringtone?.play()
        app.registerReceiver(screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF))
        line.sound = this
        line.routes = listOf(CallAudioState.ROUTE_EARPIECE, CallAudioState.ROUTE_SPEAKER).map { CallRoute(it.toString(), it) }
        line.route = line.routes[0]
    }

    override fun answer() {
        ringtone?.stop()
        connectedAt = System.currentTimeMillis()
        state = Call.STATE_ACTIVE
    }

    override fun hangUp() {
        if (over) return
        ringtone?.stop()
        app.unregisterReceiver(screenOff)
        state = Call.STATE_DISCONNECTED
        // A real call that has just arrived has its own sound.
        if (line.sound === this) {
            line.sound = null
            line.routes = emptyList()
            line.route = null
            line.muted = false
        }
        line.remove(this)
    }

    override fun hold(on: Boolean) {
        state = if (on) Call.STATE_HOLDING else Call.STATE_ACTIVE
    }

    override fun setMuted(muted: Boolean) {
        line.muted = muted
    }

    override fun routeTo(route: CallRoute) {
        line.route = route
    }
}
