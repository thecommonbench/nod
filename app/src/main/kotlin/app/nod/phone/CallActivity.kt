package app.nod.phone

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import app.nod.ThemeMode
import app.nod.app
import app.nod.localized
import app.nod.ui.NodTheme

// The call itself. It also shows above the lock screen.
class CallActivity : ComponentActivity() {
    private var dialpadRequest by mutableIntStateOf(0)

    override fun attachBaseContext(base: Context) = super.attachBaseContext(base.app.localized(base))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) act(intent)
        setContent {
            val line = app.line
            val review = line.declinedScam != null && line.main?.over != false
            // Calls keep their own deep colours, whatever the theme.
            NodTheme(ThemeMode.Dark) {
                BackHandler(enabled = review) {
                    line.declinedScam = null
                    finishAndRemoveTask()
                }
                CallScreen(app, dialpadRequest, onOver = ::finishAndRemoveTask)
            }
        }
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
        if (intent.action == Answer) app.line.calls.find { it.id == intent.identifier && it.ringing }?.answer()
        if (intent.getBooleanExtra(ShowDialpad, false)) dialpadRequest++
    }

    companion object {
        const val Answer = "answer"
        const val ShowDialpad = "showDialpad"
        fun intent(context: Context) = Intent(context, CallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
