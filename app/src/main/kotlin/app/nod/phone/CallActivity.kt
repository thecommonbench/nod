package app.nod.phone

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.nod.app
import app.nod.localized
import app.nod.ui.NodTheme

// The call itself. It also shows above the lock screen.
class CallActivity : ComponentActivity() {
    override fun attachBaseContext(base: Context) = super.attachBaseContext(base.app.localized(base))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) act(intent)
        setContent { NodTheme(app.prefs.theme) { CallScreen(app, onOver = ::finishAndRemoveTask) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        act(intent)
    }

    // This screen carries the label itself, so the card isn't needed on top.
    override fun onStart() {
        super.onStart()
        app.line.onScreen = true
        app.card.hide()
    }

    override fun onStop() {
        super.onStop()
        app.line.onScreen = false
    }

    private fun act(intent: Intent) {
        if (intent.action == Answer) app.line.ringing?.answer()
    }

    companion object {
        const val Answer = "answer"
        fun intent(context: Context) = Intent(context, CallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
