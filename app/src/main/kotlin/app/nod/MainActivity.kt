package app.nod

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.nod.call.CallerScreen
import app.nod.call.normalize
import app.nod.guide.AskScreen
import app.nod.guide.GuideScreen
import app.nod.home.HomeScreen
import app.nod.phone.EditContactScreen
import app.nod.phone.NewContactScreen
import app.nod.phone.PersonScreen
import app.nod.phone.PhoneTabs
import app.nod.phone.isPhoneApp
import app.nod.settings.NumbersScreen
import app.nod.settings.SettingsScreen
import app.nod.setup.Onboarding
import app.nod.setup.PermissionScreen
import app.nod.setup.nextPermission
import app.nod.sync.Sync
import app.nod.ui.Nod
import app.nod.ui.NodTheme
import app.nod.ui.push
import java.io.Serializable

// Serializable so the open screens survive rotation and Android closing the app in the background.
sealed interface Page : Serializable {
    data object Home : Page
    data object Settings : Page
    data object Numbers : Page
    data object Ask : Page
    data class Read(val guide: String) : Page
    data class Caller(val number: String) : Page
    data class Person(val id: Long) : Page
    data class EditContact(val id: Long) : Page
    data class NewContact(val number: String = "") : Page
}

open class MainActivity : ComponentActivity() {
    override fun attachBaseContext(base: Context) = super.attachBaseContext(base.app.localized(base))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        app.people.open()
        val number = intent.data?.schemeSpecificPart
        // Other apps ask the phone app to show its keypad, with or without a number filled in.
        val dialled = if (intent.action == Intent.ACTION_DIAL || (intent.action == Intent.ACTION_VIEW && number != null && intent.type == null)) number.orEmpty() else null
        val caller = number?.takeIf { intent.action == null }?.let { Page.Caller(normalize(it)) }
        setContent { NodTheme(app.prefs.theme) { Root(app, listOfNotNull(Page.Home, caller), dialled) } }
        if (app.isPhoneApp) holdLogo()
    }

    override fun onResume() {
        super.onResume()
        Sync.catchUp(this)
    }

    // The logo stays until the calls are ready, so it never gives way to an empty list. The limit is for phones that read slowly.
    private fun holdLogo() {
        val content = findViewById<View>(android.R.id.content)
        val limit = SystemClock.uptimeMillis() + 500
        content.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                val ready = app.people.calls.value != null || SystemClock.uptimeMillis() > limit
                if (ready) content.viewTreeObserver.removeOnPreDrawListener(this)
                return ready
            }
        })
    }

    companion object {
        // Starts afresh, so the details open on top of Home whatever was on screen before.
        fun intent(context: Context, number: String?) = Intent(context, MainActivity::class.java)
            .setData(number?.let { "tel:$it".toUri() }).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    }
}

// Setup runs once. After that only a missing permission stands between opening the app and Home.
@Composable
private fun Root(app: App, start: List<Page>, dialled: String?) {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(nextPermission(context) == null) }
    var phone by remember { mutableStateOf(context.isPhoneApp) }
    LifecycleResumeEffect(Unit) {
        allowed = nextPermission(context) == null
        phone = context.isPhoneApp
        onPauseOrDispose {}
    }
    Box(Modifier.fillMaxSize().background(Nod.colors.background)) {
        when {
            !app.prefs.setupDone -> Onboarding(app.prefs, onFinish = { app.prefs.setupDone = true })
            !allowed -> PermissionScreen(onDone = { allowed = true })
            else -> Pages(app, start, phone, dialled)
        }
    }
}

@Composable
private fun Pages(app: App, start: List<Page>, phone: Boolean, dialled: String?) {
    var open by rememberSaveable { mutableStateOf(start) }
    // Keeps each screen's scroll position while another one covers it.
    val kept = rememberSaveableStateHolder()
    val go = { page: Page -> open += page }
    val back = {
        kept.removeState(open.last().toString())
        open = open.dropLast(1)
    }
    BackHandler(open.size > 1, back)
    val distance = with(LocalDensity.current) { 24.dp.roundToPx() }
    AnimatedContent(open, transitionSpec = { push(targetState.size > initialState.size, distance) }, contentKey = { it.last() }) { pages ->
        val page = pages.last()
        kept.SaveableStateProvider(page.toString()) {
            when (page) {
                Page.Home -> if (phone) PhoneTabs(app, go, dialled) else HomeScreen(app, go)
                Page.Settings -> SettingsScreen(app, go, back)
                Page.Numbers -> NumbersScreen(app, go, back)
                Page.Ask -> AskScreen(app.content, go, back)
                is Page.Read -> GuideScreen(app.content.guide(page.guide), back)
                is Page.Person -> if (phone) PersonScreen(app, page.id, go, back) else HomeScreen(app, go)
                is Page.EditContact -> if (phone) EditContactScreen(app, page.id, go, back) else HomeScreen(app, go)
                is Page.NewContact -> if (phone) NewContactScreen(app, page.number, go, back) else HomeScreen(app, go)
                is Page.Caller -> CallerScreen(app, page.number, go, back)
            }
        }
    }
}
