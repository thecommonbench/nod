package app.nod

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.nod.setup.Onboarding
import app.nod.ui.NodTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val prefs = Prefs(this)
        // Finishing closes the app until Home exists.
        setContent { NodTheme(prefs.theme) { Onboarding(prefs, onFinish = ::finish) } }
    }
}
