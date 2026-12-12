package app.nod

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.nod.home.HomeScreen
import app.nod.setup.Onboarding
import app.nod.setup.PermissionScreen
import app.nod.setup.nextPermission
import app.nod.ui.Nod
import app.nod.ui.NodTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { NodTheme(app.prefs.theme) { Root(app) } }
    }
}

// Setup runs once. After that only a missing permission stands between opening the app and Home.
@Composable
private fun Root(app: App) {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(nextPermission(context) == null) }
    LifecycleResumeEffect(Unit) {
        allowed = nextPermission(context) == null
        onPauseOrDispose {}
    }
    Box(Modifier.fillMaxSize().background(Nod.colors.background)) {
        when {
            !app.prefs.setupDone -> Onboarding(app.prefs, onFinish = { app.prefs.setupDone = true })
            !allowed -> PermissionScreen(onDone = { allowed = true })
            // Milestone 5 adds the Settings and "Is it a scam?" screens behind these.
            else -> HomeScreen(app, onSettings = {}, onAsk = {})
        }
    }
}
