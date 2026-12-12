package app.nod.home

import android.text.format.DateUtils
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.nod.Prefs
import app.nod.R
import app.nod.call.CallRecord
import app.nod.call.Verdict
import app.nod.ui.Mood
import app.nod.ui.Nod
import app.nod.ui.NodFace
import app.nod.ui.Settle
import app.nod.ui.SwitchLook
import app.nod.ui.Symbol
import app.nod.ui.Tone
import app.nod.ui.rise
import app.nod.ui.shrinkOnPress
import app.nod.ui.softShadow
import kotlinx.coroutines.delay

private const val WaitMillis = 2 * DateUtils.HOUR_IN_MILLIS
private val Card = RoundedCornerShape(20.dp)

@Composable
fun SummaryCard(calls: List<CallRecord>, days: Int, onDays: (Int) -> Unit) = Column(
    Modifier.rise(1).padding(start = 12.dp, top = 8.dp, end = 12.dp).background(Nod.colors.surface, Card).fillMaxWidth().padding(16.dp),
    Arrangement.spacedBy(10.dp),
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.checked_title), Modifier.weight(1f), Nod.colors.secondary, style = Nod.type.small, fontWeight = FontWeight.SemiBold)
        Row(Modifier.background(Nod.colors.fill, RoundedCornerShape(10.dp)).padding(2.dp).selectableGroup()) {
            Period(R.string.days_7, days == 7) { onDays(7) }
            Period(R.string.days_30, days == 30) { onDays(30) }
        }
    }
    val scams = calls.count { it.verdict == Verdict.LikelyScam }
    val suspicious = calls.count { it.verdict == Verdict.Suspicious }
    val risky = scams + suspicious
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(if (risky == 0) stringResource(R.string.all_quiet) else pluralStringResource(R.plurals.risky_calls, risky, risky), style = Nod.type.title)
        val scamPart = pluralStringResource(R.plurals.likely_scams, scams, scams)
        val suspiciousPart = stringResource(R.string.suspicious_count, suspicious)
        // A zero would read oddly ("0 likely scams and 2 suspicious"), so only the kinds that happened are named.
        val kinds = if (scams == 0) suspiciousPart else if (suspicious == 0) scamPart else stringResource(R.string.and, scamPart, suspiciousPart)
        val detail = when {
            calls.isEmpty() -> stringResource(R.string.all_quiet_text)
            risky == 0 -> pluralStringResource(R.plurals.none_risky, calls.size, calls.size, days)
            else -> pluralStringResource(R.plurals.risky_detail, calls.size, calls.size, kinds, days)
        }
        Text(detail, color = Nod.colors.secondary, style = Nod.type.small)
    }
}

@Composable
private fun Period(@StringRes label: Int, on: Boolean, onPick: () -> Unit) = Text(
    stringResource(label),
    Modifier.background(if (on) Nod.colors.surface else Nod.colors.fill, RoundedCornerShape(8.dp))
        .selectable(on, null, null, role = Role.RadioButton, onClick = onPick).padding(horizontal = 10.dp, vertical = 5.dp),
    if (on) Nod.colors.text else Nod.colors.secondary,
    style = Nod.type.caption,
    fontWeight = FontWeight.SemiBold,
)

@Composable
fun WaitingCard(prefs: Prefs) {
    val on = prefs.ringUntil > System.currentTimeMillis()
    // Clearing the time redraws the card the moment the two hours are up.
    LaunchedEffect(prefs.ringUntil) {
        if (on) {
            delay(prefs.ringUntil - System.currentTimeMillis())
            prefs.ringUntil = 0
        }
    }
    Row(
        Modifier.rise(2).padding(start = 12.dp, top = 8.dp, end = 12.dp).background(Nod.colors.surface, Card)
            .toggleable(on, null, null, role = Role.Switch) { prefs.ringUntil = if (it) System.currentTimeMillis() + WaitMillis else 0 }
            .fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).background(Nod.colors.divider, RoundedCornerShape(14.dp)), Alignment.Center) {
            Icon(painterResource(R.drawable.ic_phone_call), null, Modifier.size(20.dp))
        }
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Text(stringResource(if (on) R.string.waiting_on_title else R.string.waiting_title), fontWeight = FontWeight.SemiBold)
            val until = DateUtils.formatDateTime(LocalContext.current, prefs.ringUntil, DateUtils.FORMAT_SHOW_TIME)
            Text(if (on) stringResource(R.string.waiting_on_text, until) else stringResource(R.string.waiting_text), color = Nod.colors.secondary, style = Nod.type.small)
        }
        SwitchLook(on)
    }
}

@Composable
fun FilterChip(filter: Filter, count: Int, on: Boolean, onPick: () -> Unit) {
    val label = when (filter) {
        Filter.All -> R.string.filter_all
        Filter.Scams -> R.string.filter_scams
        Filter.Muted -> R.string.muted
        Filter.Blocked -> R.string.blocked
    }
    val source = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(10.dp)
    val scam = Nod.colors.tone(Tone.Scam)
    val ink = if (on) Nod.colors.onRaised else Nod.colors.text
    val (badge, badgeInk) = when {
        on -> Nod.colors.onRaised.copy(alpha = .18f) to ink
        filter == Filter.Scams -> scam.tint to scam.text
        else -> Nod.colors.fill to Nod.colors.secondary
    }
    Row(
        Modifier.shrinkOnPress(source).heightIn(min = 34.dp).background(if (on) Nod.colors.raised else Nod.colors.surface, shape)
            .border(1.dp, if (on) Nod.colors.raised else Nod.colors.off, shape)
            .selectable(on, source, null, role = Role.Tab, onClick = onPick).padding(start = 12.dp, end = 8.dp),
        Arrangement.spacedBy(6.dp),
        Alignment.CenterVertically,
    ) {
        Text(stringResource(label), color = ink, style = Nod.type.small, fontWeight = FontWeight.SemiBold)
        Text(
            "$count",
            Modifier.background(badge, RoundedCornerShape(6.dp)).widthIn(min = 20.dp).padding(horizontal = 6.dp, vertical = 1.dp),
            badgeInk,
            textAlign = TextAlign.Center,
            style = Nod.type.caption,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
fun NoCalls(onSample: () -> Unit) = Column(
    Modifier.rise(3).padding(start = 12.dp, top = 16.dp, end = 12.dp).background(Nod.colors.surface, Card).fillMaxWidth().padding(horizontal = 24.dp, vertical = 32.dp),
    Arrangement.spacedBy(12.dp),
    Alignment.CenterHorizontally,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Symbol(R.drawable.ic_police_car_fill, Tone.Scam)
        Symbol(R.drawable.ic_bank_fill, Tone.Verified)
        Symbol(R.drawable.ic_package_fill, Tone.Neutral)
    }
    Text(stringResource(R.string.no_calls_title), fontWeight = FontWeight.SemiBold)
    Text(stringResource(R.string.no_calls_text), color = Nod.colors.secondary, textAlign = TextAlign.Center, style = Nod.type.small)
    val source = remember { MutableInteractionSource() }
    Row(
        Modifier.padding(top = 4.dp).shrinkOnPress(source).heightIn(min = 48.dp).background(Nod.colors.divider, CircleShape)
            .clickable(source, null, role = Role.Button, onClick = onSample).padding(horizontal = 20.dp),
        Arrangement.spacedBy(6.dp),
        Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_eye), null, Modifier.size(16.dp))
        Text(stringResource(R.string.see_sample), style = Nod.type.small, fontWeight = FontWeight.SemiBold)
    }
}

// Slides up when Home opens, and shrinks to the face while the list scrolls down so it covers less.
@Composable
fun AskNod(list: LazyListState, caughtToday: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val shown = remember { Animatable(0f) }
    LaunchedEffect(shown) { shown.animateTo(1f, tween(500, 350, Settle)) }
    var mood by remember { mutableStateOf(Mood.Calm) }
    LaunchedEffect(caughtToday) {
        if (!caughtToday) return@LaunchedEffect
        delay(1_200)
        mood = Mood.OnGuard
        delay(4_200)
        mood = Mood.Calm
    }
    val source = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(18.dp)
    val label = stringResource(R.string.ask_nod)
    Row(
        modifier.graphicsLayer {
            alpha = shown.value
            translationY = (1 - shown.value) * 28.dp.toPx()
        }.padding(end = 16.dp, bottom = 24.dp).shrinkOnPress(source).softShadow(shape, 8.dp).background(Nod.colors.raised, shape)
            .clickable(source, null, role = Role.Button, onClick = onClick).semantics { contentDescription = label }.padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NodFace(mood, 32.dp, onRaised = true, nods = false)
        AnimatedVisibility(!(list.lastScrolledForward && list.canScrollBackward)) {
            Text(label, Modifier.padding(start = 10.dp, end = 10.dp), Nod.colors.onRaised, fontWeight = FontWeight.SemiBold)
        }
    }
}
