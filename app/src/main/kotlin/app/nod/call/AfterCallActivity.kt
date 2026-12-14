package app.nod.call

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.telecom.DisconnectCause
import android.telecom.TelecomManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.IntentCompat
import androidx.core.net.toUri
import androidx.lifecycle.lifecycleScope
import app.nod.app
import app.nod.localized
import app.nod.phone.isPhoneApp
import app.nod.tag
import app.nod.ui.NodTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Android opens this when a call Nod checked ends. It asks about answered calls and leaves a notice for muted ones that weren't.
// The call details it reads are plain text keys, so naming them is safe on Android 10, which never opens this.
@SuppressLint("InlinedApi")
class AfterCallActivity : ComponentActivity() {
    override fun attachBaseContext(base: Context) = super.attachBaseContext(base.app.localized(base))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val fromNotice = intent.action != TelecomManager.ACTION_POST_CALL
        val cause = if (fromNotice) DisconnectCause.UNKNOWN else intent.getIntExtra(TelecomManager.EXTRA_DISCONNECT_CAUSE, DisconnectCause.UNKNOWN)
        val dialer = app.isPhoneApp
        val answered = fromNotice || cause == DisconnectCause.LOCAL || cause == DisconnectCause.REMOTE
        // In dialer mode the call screen and service own the choices after an unanswered call.
        if (dialer && !answered) return finish()
        app.card.hide()
        enableEdgeToEdge()
        val handle = if (fromNotice) intent.data else IntentCompat.getParcelableExtra(intent, TelecomManager.EXTRA_HANDLE, Uri::class.java)
        val number = handle?.schemeSpecificPart?.let(::normalize)
        lifecycleScope.launch {
            // Any app can open this screen, so only numbers Nod really checked count.
            val call = number?.let { app.calls.latest(it) } ?: return@launch finish()
            // Saved since it was checked, so there is nothing left to ask.
            if (withContext(Dispatchers.IO) { app.people.find(number) } != null) return@launch finish()
            if (!answered && call.handling == Handling.Mute) app.notices.silenced(call)
            // TRAI doesn't allow spam tags on the 140, 1600 and 1601 series.
            val taggable = call.verdict in setOf(Verdict.Unknown, Verdict.Urgent, Verdict.Suspicious, Verdict.LikelyScam)
            if (!answered || !taggable || (app.prefs.paused && !fromNotice)) return@launch finish()
            setContent {
                NodTheme(app.prefs.theme) {
                    AfterCallCard(call, number, app.prefs.sharing, fromNotice, onTag = { app.tag(number, it) }, onSkip = {
                        app.notices.whoWasThat(number)
                        finish()
                    }, onDone = ::finish)
                }
            }
        }
    }

    companion object {
        fun intent(context: Context, number: String) = Intent(context, AfterCallActivity::class.java).setData("tel:$number".toUri())
    }
}
