package app.nod.phone

import android.content.Intent
import android.telecom.Call
import android.telecom.CallAudioState
import android.text.format.DateUtils
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.nod.App
import app.nod.Extra
import app.nod.MainActivity
import app.nod.R
import app.nod.call.CallCard
import app.nod.call.Verdict
import app.nod.call.displayNumber
import app.nod.call.look
import app.nod.home.risky
import app.nod.ui.Nod
import app.nod.ui.PillButton
import app.nod.ui.Symbol
import app.nod.ui.Tone
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun CallScreen(app: App, onOver: () -> Unit) {
    val now = app.line.main
    // The last call stays up for a moment, so the user sees that it ended and why.
    var shown by remember { mutableStateOf(now) }
    if (now != null) shown = now
    LaunchedEffect(now == null) {
        if (now == null) {
            delay(1_200)
            onOver()
        }
    }
    var keys by rememberSaveable { mutableStateOf(false) }
    val live = shown
    Column(Modifier.fillMaxSize().background(Nod.colors.background).safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (live == null) return@Column
        val other = app.line.calls.find { it != live && !it.over }
        if (other != null) OtherCall(other)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = if (keys) 16.dp else 32.dp), horizontalAlignment = Alignment.CenterHorizontally) { Caller(app, live, compact = keys) }
        when {
            live.over || now == null -> {}
            live.ringing -> Answering(live)
            live.state == Call.STATE_SELECT_PHONE_ACCOUNT -> PickSim(live)
            else -> Talking(app.line, live, other, keys, onKeys = { keys = it })
        }
    }
}

@Composable
private fun OtherCall(call: LiveCall) = Row(
    Modifier.padding(start = 12.dp, top = 8.dp, end = 12.dp).fillMaxWidth().background(Nod.colors.surface, RoundedCornerShape(20.dp)).padding(horizontal = 16.dp, vertical = 12.dp),
    Arrangement.spacedBy(12.dp),
    Alignment.CenterVertically,
) {
    Icon(painterResource(R.drawable.ic_phone), null, Modifier.size(18.dp), Nod.colors.secondary)
    Text(call.name(LocalContext.current), Modifier.weight(1f), style = Nod.type.small, fontWeight = FontWeight.SemiBold)
    Text(status(call), color = Nod.colors.secondary, style = Nod.type.small)
}

@Composable
private fun ColumnScope.Caller(app: App, live: LiveCall, compact: Boolean) {
    val context = LocalContext.current
    val sim = remember(live.details.accountHandle) { sims(context).takeIf { it.size > 1 }?.find { it.handle == live.details.accountHandle }?.name }
    Text(listOfNotNull(status(live), sim).joinToString(" · "), color = Nod.colors.secondary, fontWeight = FontWeight.SemiBold)
    val contact = live.contact
    val look = live.checked?.verdict?.look()
    // The keypad needs the room, and the warning matters more than the picture.
    if (compact) Box(Modifier.size(8.dp)) else Box(Modifier.padding(top = 24.dp, bottom = 16.dp)) {
        if (contact != null) Avatar(contact, 96.dp) else Symbol(look?.icon ?: if (live.isConference) R.drawable.ic_users else R.drawable.ic_user_fill, look?.tone ?: Tone.Neutral, 96.dp)
    }
    Text(live.name(context), Modifier.padding(horizontal = 24.dp).semantics { heading() }, textAlign = TextAlign.Center, style = Nod.type.display)
    val below = if (contact != null) displayNumber(live.number) else live.networkName?.let { stringResource(R.string.network_name, it) }
    if (below != null) Text(below, Modifier.padding(start = 24.dp, top = 4.dp, end = 24.dp), Nod.colors.secondary, textAlign = TextAlign.Center)
    // A warning stays for the whole call, because that is when a scam happens. Calmer labels go once the call is answered.
    val checked = live.checked?.takeIf { it.verdict != Verdict.Safe && (live.ringing || it.risky) } ?: return
    Box(Modifier.padding(top = if (compact) 8.dp else 24.dp)) { CallCard(checked, Extra.BigLabels in app.prefs.extras, null) }
}

@Composable
private fun status(live: LiveCall): String {
    val since = live.details.connectTimeMillis
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    if (live.state == Call.STATE_ACTIVE) LaunchedEffect(since) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1_000)
        }
    }
    return when (live.state) {
        Call.STATE_RINGING -> stringResource(R.string.incoming_call)
        Call.STATE_ACTIVE -> DateUtils.formatElapsedTime(maxOf(0, now - since) / 1_000)
        Call.STATE_HOLDING -> stringResource(R.string.on_hold)
        Call.STATE_SELECT_PHONE_ACCOUNT -> stringResource(R.string.which_sim)
        // The network's reason, such as "busy", says more than "ended".
        Call.STATE_DISCONNECTED -> live.details.disconnectCause?.label?.toString()?.ifEmpty { null } ?: stringResource(R.string.call_ended)
        Call.STATE_DISCONNECTING -> stringResource(R.string.call_ended)
        else -> stringResource(R.string.calling)
    }
}

@Composable
private fun Answering(live: LiveCall) {
    var replying by rememberSaveable { mutableStateOf(false) }
    // A reply tells a scammer that the number is in use.
    val canReply = live.details.can(Call.Details.CAPABILITY_RESPOND_VIA_TEXT) && live.checked?.risky != true
    if (canReply) PillButton(stringResource(R.string.reply), { replying = true }, strong = false, icon = R.drawable.ic_chat_text)
    Row(Modifier.fillMaxWidth().padding(start = 40.dp, top = 24.dp, end = 40.dp, bottom = 40.dp), Arrangement.SpaceBetween) {
        BigButton(R.drawable.ic_phone_disconnect, stringResource(R.string.decline), Tone.Scam, live::hangUp)
        BigButton(R.drawable.ic_phone, stringResource(R.string.answer), Tone.Verified, live::answer)
    }
    if (replying) Replies(onClose = { replying = false }) { live.call.reject(true, it) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Replies(onClose: () -> Unit, onPick: (String) -> Unit) = ModalBottomSheet(onClose, containerColor = Nod.colors.surface) {
    Column(Modifier.navigationBarsPadding().padding(bottom = 16.dp)) { stringArrayResource(R.array.replies).forEach { Choice(it) { onPick(it) } } }
}

@Composable
private fun Choice(text: String, picked: Boolean = false, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 56.dp).padding(horizontal = 24.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Text(text, Modifier.weight(1f), fontWeight = if (picked) FontWeight.SemiBold else null)
    if (picked) Icon(painterResource(R.drawable.ic_check_bold), stringResource(R.string.in_use), Modifier.size(16.dp))
}

@Composable
private fun PickSim(live: LiveCall) {
    val context = LocalContext.current
    Column(Modifier.padding(horizontal = 12.dp).fillMaxWidth().background(Nod.colors.surface, RoundedCornerShape(20.dp))) {
        remember { sims(context) }.forEach { sim -> Choice(sim.name) { live.call.phoneAccountSelected(sim.handle, false) } }
    }
    Box(Modifier.padding(vertical = 32.dp)) { BigButton(R.drawable.ic_phone_disconnect, stringResource(R.string.cancel), Tone.Scam, live::hangUp) }
}

@Composable
private fun Talking(line: Line, live: LiveCall, other: LiveCall?, keys: Boolean, onKeys: (Boolean) -> Unit) {
    val context = LocalContext.current
    var typed by rememberSaveable { mutableStateOf("") }
    var routes by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val waiting = live.waiting
    if (waiting != null) {
        PillButton(stringResource(R.string.send_digits, waiting), {
            live.call.postDialContinue(true)
            live.waiting = null
        })
    }
    Column(Modifier.padding(horizontal = 24.dp, vertical = 24.dp), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
        if (keys) {
            Text(typed.takeLast(16), style = Nod.type.title)
            Dialpad {
                typed += it
                scope.launch {
                    live.call.playDtmfTone(it)
                    delay(150)
                    live.call.stopDtmfTone()
                }
            }
            PillButton(stringResource(R.string.hide_keypad), { onKeys(false) }, strong = false)
        } else {
            val held = live.state == Call.STATE_HOLDING
            Row(Modifier.fillMaxWidth()) {
                val muted = line.audio?.isMuted == true
                Control(R.drawable.ic_microphone_slash, stringResource(R.string.mute), on = muted) { line.service?.setMuted(!muted) }
                Control(R.drawable.ic_numpad, stringResource(R.string.keypad)) { onKeys(true) }
                Sound(line) { routes = true }
            }
            Row(Modifier.fillMaxWidth()) {
                Control(R.drawable.ic_pause, stringResource(R.string.hold), on = held, enabled = held || live.details.can(Call.Details.CAPABILITY_HOLD)) { if (held) live.call.unhold() else live.call.hold() }
                if (other == null) {
                    Control(R.drawable.ic_plus, stringResource(R.string.add_call)) { context.startActivity(Intent(Intent.ACTION_DIAL).setClass(context, MainActivity::class.java)) }
                } else {
                    // Android puts the other call on hold by itself.
                    Control(R.drawable.ic_swap, stringResource(R.string.swap)) { other.call.unhold() }
                }
                Control(R.drawable.ic_arrows_merge, stringResource(R.string.merge), enabled = live.canMerge || live.details.can(Call.Details.CAPABILITY_MERGE_CONFERENCE)) { live.merge() }
            }
        }
        BigButton(R.drawable.ic_phone_disconnect, stringResource(R.string.hang_up), Tone.Scam, live::hangUp)
    }
    if (routes) Routes(line) { routes = false }
}

private val RouteNames = listOf(
    CallAudioState.ROUTE_EARPIECE to R.string.sound_phone,
    CallAudioState.ROUTE_WIRED_HEADSET to R.string.sound_wired,
    CallAudioState.ROUTE_BLUETOOTH to R.string.sound_bluetooth,
    CallAudioState.ROUTE_SPEAKER to R.string.speaker,
)

// With only the phone itself to choose from, one tap switches the speaker. Bluetooth makes it a choice of three.
@Suppress("DEPRECATION")
@Composable
private fun RowScope.Sound(line: Line, onChoose: () -> Unit) {
    val audio = line.audio
    val route = audio?.route ?: CallAudioState.ROUTE_EARPIECE
    val bluetooth = audio != null && audio.supportedRouteMask and CallAudioState.ROUTE_BLUETOOTH != 0
    val label = if (route == CallAudioState.ROUTE_BLUETOOTH) R.string.sound_bluetooth else R.string.speaker
    Control(R.drawable.ic_speaker_high, stringResource(label), on = route == CallAudioState.ROUTE_SPEAKER || route == CallAudioState.ROUTE_BLUETOOTH) {
        if (bluetooth) onChoose() else line.service?.setAudioRoute(if (route == CallAudioState.ROUTE_SPEAKER) CallAudioState.ROUTE_WIRED_OR_EARPIECE else CallAudioState.ROUTE_SPEAKER)
    }
}

@Suppress("DEPRECATION")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Routes(line: Line, onClose: () -> Unit) = ModalBottomSheet(onClose, containerColor = Nod.colors.surface) {
    val audio = line.audio ?: return@ModalBottomSheet
    Column(Modifier.navigationBarsPadding().padding(bottom = 16.dp)) {
        RouteNames.filter { (route) -> audio.supportedRouteMask and route != 0 }.forEach { (route, name) ->
            Choice(stringResource(name), route == audio.route) {
                line.service?.setAudioRoute(route)
                onClose()
            }
        }
    }
}

@Composable
private fun RowScope.Control(@DrawableRes icon: Int, label: String, on: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val state = stringResource(if (on) R.string.on else R.string.off)
    Column(
        Modifier.weight(1f).alpha(if (enabled) 1f else .4f).semantics { stateDescription = state }.clickable(null, null, enabled, role = Role.Button, onClick = onClick),
        Arrangement.spacedBy(6.dp),
        Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(64.dp).background(if (on) Nod.colors.accent else Nod.colors.surface, CircleShape), Alignment.Center) {
            Icon(painterResource(icon), null, Modifier.size(26.dp), if (on) Nod.colors.surface else Nod.colors.text)
        }
        Text(label, textAlign = TextAlign.Center, style = Nod.type.caption, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun BigButton(@DrawableRes icon: Int, label: String, tone: Tone, onClick: () -> Unit) = Column(
    Modifier.clickable(null, null, role = Role.Button, onClick = onClick),
    Arrangement.spacedBy(8.dp),
    Alignment.CenterHorizontally,
) {
    Box(Modifier.size(72.dp).background(Nod.colors.tone(tone).icon, CircleShape), Alignment.Center) {
        Icon(painterResource(icon), null, Modifier.size(30.dp), if (Nod.colors.dark) Nod.colors.background else Color.White)
    }
    Text(label, style = Nod.type.small, fontWeight = FontWeight.SemiBold)
}
