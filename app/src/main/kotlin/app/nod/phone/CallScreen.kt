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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nod.App
import app.nod.MainActivity
import app.nod.R
import app.nod.call.look
import app.nod.home.risky
import app.nod.ui.Nod
import app.nod.ui.PillButton
import app.nod.ui.RingDecline
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay

// Buttons let the colour behind them through.
private val Glass = Color.White.copy(alpha = .14f)

@Composable
fun CallScreen(app: App, dialpadRequest: Int, onOver: () -> Unit) {
    val line = app.line
    val now = line.main
    val ringing = line.ringing
    val review = line.declinedScam?.takeIf { now == null || now.over }
    var transition by remember { mutableStateOf<LiveCall?>(null) }
    // The last connected call stays briefly so the network's end reason can be read.
    var shown by remember { mutableStateOf(now) }
    if (now != null) shown = now
    val live = shown
    // Kept across answering, so the photo doesn't load twice.
    val info = if (live == null) RingingInfo() else callInfo(app, live)
    val finished = now == null && review == null && transition == null
    LaunchedEffect(finished) {
        if (finished) {
            if (shown?.wasIncoming != true || (shown?.connectedAt ?: 0L) > 0L) delay(1_200)
            onOver()
        }
    }
    var keys by rememberSaveable(now?.id) { mutableStateOf(false) }
    LaunchedEffect(dialpadRequest) { if (dialpadRequest > 0) keys = true }
    val sliding = ringing ?: transition
    LaunchedEffect(ringing?.id) {
        if (ringing != null && transition !== ringing) transition = null
    }
    Box(Modifier.fillMaxSize()) {
        if (review != null) {
            DeclinedScamScreen(app, review) {
                line.declinedScam = null
                onOver()
            }
        } else if (ringing == null) {
            val unanswered = live?.wasIncoming == true && live.connectedAt <= 0L && (live.over || now == null)
            if (live == null || unanswered) Box(Modifier.fillMaxSize().background(Nod.colors.background))
            else OngoingCall(app, live, info, live.over || now == null, keys, onKeys = { keys = it })
        }
        if (sliding != null) key(sliding.id) {
            IncomingCall(app, sliding, info, committed = transition === sliding, onCommit = { answer ->
                if (transition === sliding || line.ringing !== sliding || !sliding.ringing) {
                    false
                } else {
                    transition = sliding
                    if (answer) sliding.answer() else sliding.hangUp()
                    true
                }
            }, onAnimationDone = { transition = null })
        }
    }
}

// The call being made or spoken on. It keeps the look of the ringing screen, with buttons where Nod was.
@Composable
private fun OngoingCall(app: App, live: LiveCall, info: RingingInfo, over: Boolean, keys: Boolean, onKeys: (Boolean) -> Unit) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val line = app.line
    val palette = live.palette(app, info)
    val poster = info.photo?.takeIf { it.poster }
    val reduced by reducedCallMotion()
    // Only a call still waiting for an answer breathes.
    val pulse by if (live.calling) ringPulse(reduced) else remember { mutableFloatStateOf(1f) }
    val sim = remember(live.sim) { sims(context).takeIf { it.size > 1 }?.find { it.handle == live.sim }?.name }
    // A warning stays for the whole call, because that is when a scam happens. Calmer labels go once the call is answered.
    val warning = live.label(app)?.takeIf { it.risky }
    var controls by remember { mutableIntStateOf(0) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // The buttons take more room than Nod did, so the picture shrinks sooner than on the ringing screen.
        val compact = keys || maxHeight < 780.dp
        CallBackdrop(poster, palette, { pulse }, 0f to .35f, .16f to if (keys) .6f else .1f, .42f to .72f, 1f to .88f)
        Column(Modifier.fillMaxSize().safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            val other = line.calls.find { it != live && !it.over }
            if (other != null) OtherCall(other)
            Box(Modifier.weight(1f).fillMaxWidth(), if (poster != null) Alignment.BottomStart else Alignment.TopStart) {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(start = 28.dp, end = 28.dp, top = if (compact || poster != null) 12.dp else if (live.contact != null) 64.dp else 40.dp)) {
                    CallerInfo(live, info, listOfNotNull(status(live), sim).joinToString(" · "), warning?.verdict, null, warning?.firstCall == true, palette, { pulse },
                        if (keys) 0.dp else if (compact) 76.dp else 132.dp, app.reported.available)
                }
            }
            // The space stays after the call ends, so the name doesn't jump.
            if (over) Box(Modifier.height(with(density) { controls.toDp() }))
            else Column(Modifier.onSizeChanged { controls = it.height }, horizontalAlignment = Alignment.CenterHorizontally) {
                if (live.state == Call.STATE_SELECT_PHONE_ACCOUNT) PickSim(live) else Talking(line, live, other, keys, onKeys)
            }
        }
    }
}

@Composable
private fun OtherCall(call: LiveCall) = Row(
    Modifier.padding(start = 12.dp, top = 8.dp, end = 12.dp).fillMaxWidth().background(Glass, RoundedCornerShape(20.dp)).padding(horizontal = 16.dp, vertical = 12.dp),
    Arrangement.spacedBy(12.dp),
    Alignment.CenterVertically,
) {
    Icon(painterResource(R.drawable.ic_phone), null, Modifier.size(18.dp), Nod.colors.secondary)
    Text(call.name(LocalContext.current), Modifier.weight(1f), style = Nod.type.small, fontWeight = FontWeight.SemiBold)
    Text(status(call), color = Nod.colors.secondary, style = Nod.type.small)
}

@Composable
private fun status(live: LiveCall): String {
    val since = live.connectedAt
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
        Call.STATE_DISCONNECTED -> live.endReason ?: stringResource(R.string.call_ended)
        Call.STATE_DISCONNECTING -> stringResource(R.string.call_ended)
        else -> stringResource(R.string.calling)
    }
}

@Composable
private fun Choice(text: String, picked: Boolean = false, @DrawableRes icon: Int? = null, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 56.dp).padding(horizontal = 24.dp, vertical = 12.dp),
    Arrangement.spacedBy(16.dp),
    Alignment.CenterVertically,
) {
    if (icon != null) Icon(painterResource(icon), null, Modifier.size(22.dp))
    Text(text, Modifier.weight(1f), fontWeight = if (picked) FontWeight.SemiBold else null)
    if (picked) Icon(painterResource(R.drawable.ic_check_bold), stringResource(R.string.in_use), Modifier.size(16.dp))
}

@Composable
private fun PickSim(live: LiveCall) {
    val context = LocalContext.current
    Column(Modifier.padding(horizontal = 12.dp).fillMaxWidth().background(Glass, RoundedCornerShape(20.dp))) {
        remember { sims(context) }.forEach { sim -> Choice(sim.name) { live.pickSim(sim) } }
    }
    Box(Modifier.padding(vertical = 32.dp)) { BigButton(R.drawable.ic_phone_disconnect, stringResource(R.string.cancel), RingDecline, Color.White, live::hangUp) }
}

@Composable
private fun Talking(line: Line, live: LiveCall, other: LiveCall?, keys: Boolean, onKeys: (Boolean) -> Unit) {
    val context = LocalContext.current
    var typed by rememberSaveable(live.id) { mutableStateOf("") }
    var routes by remember(live.id) { mutableStateOf(false) }
    val waiting = live.waiting
    if (waiting != null) {
        PillButton(stringResource(R.string.send_digits, waiting), live::sendWaiting)
    }
    Column(Modifier.padding(horizontal = 24.dp, vertical = 24.dp), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
        if (keys) {
            val tones = remember(live) { Channel<Char>(Channel.UNLIMITED) }
            LaunchedEffect(tones) {
                for (digit in tones) {
                    live.tone(digit)
                    try {
                        delay(150)
                    } finally {
                        live.tone(null)
                    }
                    delay(70)
                }
            }
            Text(typed, style = Nod.type.title)
            Dialpad(international = false, fill = Glass) {
                typed = (typed + it).takeLast(16)
                tones.trySend(it)
            }
            PillButton(stringResource(R.string.hide_keypad), { onKeys(false) }, strong = false, fill = Glass)
        } else {
            val held = live.state == Call.STATE_HOLDING
            Row(Modifier.fillMaxWidth()) {
                val muted = line.muted
                Control(R.drawable.ic_microphone_slash, stringResource(R.string.mute), on = muted) { line.sound?.setMuted(!muted) }
                Control(R.drawable.ic_numpad, stringResource(R.string.keypad)) { onKeys(true) }
                Sound(line) { routes = true }
            }
            Row(Modifier.fillMaxWidth()) {
                Control(R.drawable.ic_pause, stringResource(R.string.hold), on = held, enabled = held || live.canHold) { live.hold(!held) }
                if (other == null) {
                    Control(R.drawable.ic_plus, stringResource(R.string.add_call)) { context.startActivity(Intent(Intent.ACTION_DIAL).setClass(context, MainActivity::class.java)) }
                } else {
                    // Android puts the other call on hold by itself.
                    Control(R.drawable.ic_swap, stringResource(R.string.swap)) { other.hold(false) }
                }
                Control(R.drawable.ic_arrows_merge, stringResource(R.string.merge), enabled = live.canMerge) { live.merge() }
            }
        }
        BigButton(R.drawable.ic_phone_disconnect, stringResource(R.string.hang_up), RingDecline, Color.White, live::hangUp)
    }
    if (routes) Routes(line) { routes = false }
}

private val CallRoute.look get() = when (type) {
    CallAudioState.ROUTE_WIRED_HEADSET -> R.drawable.ic_headphones to R.string.sound_wired
    CallAudioState.ROUTE_BLUETOOTH -> R.drawable.ic_bluetooth to R.string.sound_bluetooth
    CallAudioState.ROUTE_SPEAKER -> R.drawable.ic_speaker_high to R.string.speaker
    else -> R.drawable.ic_phone to R.string.sound_phone
}

// With only the phone itself to choose from, one tap switches the speaker. Otherwise the button shows where the sound is and opens the list.
@Composable
private fun RowScope.Sound(line: Line, onChoose: () -> Unit) {
    val route = line.route?.type
    val choose = line.routes.any { it.type == CallAudioState.ROUTE_BLUETOOTH || it.type == 0 }
    val next = if (route == CallAudioState.ROUTE_SPEAKER) {
        line.routes.find { it.type == CallAudioState.ROUTE_WIRED_HEADSET } ?: line.routes.find { it.type == CallAudioState.ROUTE_EARPIECE }
    } else {
        line.routes.find { it.type == CallAudioState.ROUTE_SPEAKER }
    }
    val (icon, label) = line.route?.takeIf { choose }?.look ?: (R.drawable.ic_speaker_high to R.string.speaker)
    val active = route == CallAudioState.ROUTE_SPEAKER || route == CallAudioState.ROUTE_BLUETOOTH
    Control(icon, stringResource(label), on = active, enabled = choose || next != null) {
        if (choose) onChoose() else if (next != null) line.sound?.routeTo(next)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Routes(line: Line, onClose: () -> Unit) = ModalBottomSheet(onClose, containerColor = Nod.colors.surface) {
    Column(Modifier.navigationBarsPadding().padding(bottom = 16.dp)) {
        line.routes.forEach { route ->
            val label = when (route.type) {
                CallAudioState.ROUTE_BLUETOOTH, 0 -> route.name?.toString()
                else -> null
            } ?: stringResource(route.look.second)
            Choice(label, route.id == line.route?.id, route.look.first) {
                line.sound?.routeTo(route)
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
        Box(Modifier.size(64.dp).background(if (on) Color.White else Glass, CircleShape), Alignment.Center) {
            Icon(painterResource(icon), null, Modifier.size(26.dp), if (on) Nod.colors.background else Color.White)
        }
        Text(label, textAlign = TextAlign.Center, style = Nod.type.body.copy(fontSize = 15.sp), fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun BigButton(@DrawableRes icon: Int, label: String, fill: Color, ink: Color, onClick: () -> Unit) = Column(
    Modifier.clickable(null, null, role = Role.Button, onClick = onClick),
    Arrangement.spacedBy(8.dp),
    Alignment.CenterHorizontally,
) {
    Box(Modifier.size(72.dp).background(fill, CircleShape), Alignment.Center) {
        Icon(painterResource(icon), null, Modifier.size(30.dp), ink)
    }
    Text(label, style = Nod.type.small, fontWeight = FontWeight.SemiBold)
}
