package app.nod.call

import android.app.KeyguardManager
import android.graphics.PixelFormat
import android.media.AudioManager
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import app.nod.App
import app.nod.Extra
import app.nod.MainActivity
import app.nod.localized
import app.nod.phone.isPhoneApp
import app.nod.ui.NodTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private const val PopupHeight = 136

// Shows the call card above the phone app while a call rings.
class CardWindow(private val app: App) {
    private val windows = app.getSystemService(WindowManager::class.java)
    private val audio = app.getSystemService(AudioManager::class.java)
    private var shown: Pair<ComposeView, CardOwner>? = null
    private var watch: Job? = null

    // Deprecated for activities, but still the only way for an overlay to appear above the lock screen.
    @Suppress("DEPRECATION")
    fun show(call: CallRecord, sample: Boolean = false) {
        hide()
        // Nod's own call screen fills a locked phone and carries the label itself.
        if (call.verdict == Verdict.Safe || !Settings.canDrawOverlays(app) || (!sample && app.isPhoneApp && fullScreen())) return
        val owner = CardOwner()
        // A sample call has no details to show.
        val onHow = if (sample) null else {
            {
                hide()
                app.startActivity(MainActivity.intent(app, call.number))
            }
        }
        val view = ComposeView(app.localized(app)).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setContent { NodTheme(app.prefs.theme) { CallCard(call, large = Extra.BigLabels in app.prefs.extras, onHow) } }
        }
        val flags = LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_SHOW_WHEN_LOCKED
        val params = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, LayoutParams.TYPE_APPLICATION_OVERLAY, flags, PixelFormat.TRANSLUCENT)
        params.gravity = Gravity.TOP
        params.y = if (sample) 0 else top()
        windows.addView(view, params)
        shown = view to owner
        watch = app.scope.launch {
            withTimeoutOrNull(if (sample) 6_000 else 60_000) { ringingOver() }
            hide()
        }
    }

    fun hide() {
        watch?.cancel()
        shown?.let { (view, owner) ->
            owner.lifecycle.currentState = Lifecycle.State.DESTROYED
            windows.removeView(view)
        }
        shown = null
    }

    // A locked phone rings full screen. An unlocked one shows a popup at the top, and the card must sit below its Answer button.
    private fun top() = if (fullScreen()) 0 else (PopupHeight * app.resources.displayMetrics.density).toInt()

    private fun fullScreen() = app.getSystemService(KeyguardManager::class.java).isKeyguardLocked || !app.getSystemService(PowerManager::class.java).isInteractive

    // Reading the call state needs a phone permission, but the audio mode is open to all: it changes when a call is answered or stops ringing.
    // A muted call that is declined changes nothing here; AfterCallActivity covers that.
    private suspend fun ringingOver() {
        var last = audio.mode
        while (true) {
            delay(300)
            val now = audio.mode
            if (now != last && now != AudioManager.MODE_RINGTONE) return
            last = now
        }
    }
}

// Compose needs these owners, which an activity would normally provide.
private class CardOwner : SavedStateRegistryOwner {
    override val lifecycle = LifecycleRegistry(this)
    private val controller = SavedStateRegistryController.create(this).apply { performRestore(Bundle()) }
    override val savedStateRegistry = controller.savedStateRegistry

    init {
        lifecycle.currentState = Lifecycle.State.RESUMED
    }
}
