package app.nod.setup

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.nod.Prefs
import app.nod.R
import app.nod.ui.Nod
import app.nod.ui.TopBar
import app.nod.ui.push

private enum class Page { Welcome, Permissions, Preset, Ready }

@Composable
fun Onboarding(prefs: Prefs, onFinish: () -> Unit) {
    val context = LocalContext.current
    val distance = with(LocalDensity.current) { 32.dp.roundToPx() }
    var page by rememberSaveable { mutableStateOf(Page.Welcome) }
    // Back skips Permissions because it moves forward by itself once everything is allowed.
    val back = { page = if (page == Page.Ready) Page.Preset else Page.Welcome }
    BackHandler(page != Page.Welcome, back)
    AnimatedContent(
        page,
        Modifier.fillMaxSize().background(Nod.colors.background),
        transitionSpec = { push(targetState > initialState, distance) },
    ) { shown ->
        when (shown) {
            Page.Welcome -> WelcomeScreen(prefs) { page = if (nextPermission(context) == null) Page.Preset else Page.Permissions }
            Page.Permissions -> PermissionScreen(back) { page = Page.Preset }
            Page.Preset -> PresetScreen(prefs, back) { page = Page.Ready }
            Page.Ready -> ReadyScreen(onFinish)
        }
    }
}

@Composable
fun SetupHeader(step: Int, onBack: () -> Unit) = TopBar(onBack) {
    val description = stringResource(R.string.setup_step, step)
    Row(Modifier.padding(end = 12.dp).width(88.dp).semantics { contentDescription = description }, Arrangement.spacedBy(4.dp)) {
        repeat(3) { Box(Modifier.weight(1f).height(4.dp).background(if (it < step) Nod.colors.accent else Nod.colors.off, CircleShape)) }
    }
}
