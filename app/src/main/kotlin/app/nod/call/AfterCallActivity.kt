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
import app.nod.ui.NodTheme
import kotlinx.coroutines.launch

// Android opens this when a call Nod checked ends. It asks about answered calls and leaves a notice for muted ones that weren't.
// The call details it reads are plain text keys, so naming them is safe on Android 10, which never opens this.
@SuppressLint("InlinedApi")
class AfterCallActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        app.card.hide()
        enableEdgeToEdge()
        val fromNotice = intent.action != TelecomManager.ACTION_POST_CALL
        val handle = if (fromNotice) intent.data else IntentCompat.getParcelableExtra(intent, TelecomManager.EXTRA_HANDLE, Uri::class.java)
        val number = handle?.schemeSpecificPart?.let(::normalize)
        lifecycleScope.launch {
            // Any app can open this screen, so only numbers Nod really checked count.
            val call = number?.let { app.calls.latest(it) } ?: return@launch finish()
            val answered = fromNotice || intent.getIntExtra(TelecomManager.EXTRA_DISCONNECT_CAUSE, 0).let { it == DisconnectCause.LOCAL || it == DisconnectCause.REMOTE }
            if (!answered && call.handling == Handling.Mute) app.notices.silenced(call)
            // TRAI doesn't allow spam tags on the 140, 1600 and 1601 series.
            val taggable = call.verdict in setOf(Verdict.Unknown, Verdict.Urgent, Verdict.Suspicious, Verdict.LikelyScam)
            if (!answered || !taggable) return@launch finish()
            setContent {
                NodTheme(app.prefs.theme) {
                    AfterCallCard(call, number, fromNotice, onTag = { save(number, it) }, onSkip = {
                        app.notices.whoWasThat(number)
                        finish()
                    }, onDone = ::finish)
                }
            }
        }
    }

    private fun save(number: String, tag: Tag?) {
        app.notices.clear(number)
        app.scope.launch {
            if (tag == null) app.calls.untag(number) else app.calls.tag(TaggedNumber(number, tag, System.currentTimeMillis()))
        }
    }

    companion object {
        fun intent(context: Context, number: String) = Intent(context, AfterCallActivity::class.java).setData("tel:$number".toUri())
    }
}
