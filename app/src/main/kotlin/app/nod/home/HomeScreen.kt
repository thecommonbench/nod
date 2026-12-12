package app.nod.home

import android.content.Context
import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.nod.App
import app.nod.R
import app.nod.call.CallRecord
import app.nod.call.Handling
import app.nod.call.Tag
import app.nod.call.Verdict
import app.nod.call.displayNumber
import app.nod.call.inSentence
import app.nod.call.look
import app.nod.setup.title
import app.nod.ui.CallRow
import app.nod.ui.Mood
import app.nod.ui.Nod
import app.nod.ui.NodFace
import app.nod.ui.Tone
import app.nod.ui.rise
import java.time.LocalDate
import java.time.ZoneId

@Composable
fun HomeScreen(app: App, onSettings: () -> Unit, onAsk: () -> Unit) {
    val context = LocalContext.current
    val all by app.calls.all().collectAsState(null)
    val tags by app.calls.tags().collectAsState(emptyList())
    var days by rememberSaveable { mutableIntStateOf(7) }
    var filter by rememberSaveable { mutableStateOf(Filter.All) }
    // Refreshed on every return, so "Today" is right after midnight.
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LifecycleResumeEffect(Unit) {
        now = System.currentTimeMillis()
        onPauseOrDispose {}
    }
    // Null means still loading; drawing the empty state then would flash it on every open.
    val history = all ?: return
    val recent = history.inLast(days, now)
    val tagOf = tags.associate { it.number to it.tag }
    val list = rememberLazyListState()
    Box(Modifier.fillMaxSize().safeDrawingPadding()) {
        Column {
            Header(stringResource(app.prefs.level.title()), if (history.isEmpty()) Mood.Suspicious else Mood.Calm, onSettings)
            // The bottom space lets the last call scroll clear of Ask Nod.
            LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(bottom = 96.dp)) {
                item { SummaryCard(recent, days, onDays = { days = it }) }
                item { WaitingCard(app.prefs) }
                if (history.isEmpty()) {
                    item { NoCalls(onSample = { app.card.show(CallRecord("+447700900123", now, Verdict.Suspicious, Handling.Mute, firstCall = true), sample = true) }) }
                } else {
                    item { Filters(recent, filter, onPick = { filter = it }) }
                    val shown = recent.filter(filter::matches)
                    if (shown.isEmpty()) item { NoMatches(days) }
                    shown.byDay(ZoneId.systemDefault()).forEach { (day, calls) -> day(context, day, calls, tagOf) }
                }
            }
        }
        AskNod(list, caughtToday = history.any { it.risky && it.at > now - DateUtils.DAY_IN_MILLIS }, onAsk, Modifier.align(Alignment.BottomEnd))
    }
}

@Composable
private fun Header(level: String, mood: Mood, onSettings: () -> Unit) = Row(
    Modifier.heightIn(min = 64.dp).padding(start = 20.dp, top = 8.dp, end = 8.dp),
    Arrangement.spacedBy(10.dp),
    Alignment.CenterVertically,
) {
    NodFace(mood, 40.dp)
    Column(Modifier.weight(1f)) {
        Text(stringResource(R.string.app_name), Modifier.semantics { heading() }, style = Nod.type.title)
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
            val on = Nod.colors.tone(Tone.Verified)
            Box(Modifier.border(3.dp, on.tint, CircleShape).padding(3.dp).size(7.dp).background(on.icon, CircleShape))
            Text(stringResource(R.string.protection_on, level), color = Nod.colors.secondary, style = Nod.type.caption)
        }
    }
    IconButton(onSettings, Modifier.size(48.dp)) { Icon(painterResource(R.drawable.ic_gear_six), stringResource(R.string.settings), Modifier.size(22.dp)) }
}

@Composable
private fun Filters(calls: List<CallRecord>, picked: Filter, onPick: (Filter) -> Unit) = Row(
    Modifier.rise(3).horizontalScroll(rememberScrollState()).padding(start = 16.dp, top = 16.dp, end = 16.dp),
    Arrangement.spacedBy(6.dp),
) {
    Filter.entries.forEach { FilterChip(it, calls.count(it::matches), it == picked) { onPick(it) } }
}

@Composable
private fun NoMatches(days: Int) = Text(
    stringResource(R.string.no_matches, days),
    Modifier.fillMaxWidth().padding(24.dp),
    Nod.colors.secondary,
    textAlign = TextAlign.Center,
    style = Nod.type.small,
)

// Each call is its own list item so long histories stay smooth; the first and last ones round off the card.
private fun LazyListScope.day(context: Context, day: LocalDate, calls: List<CallRecord>, tagOf: Map<String, Tag>) {
    item(day.toString()) {
        val today = LocalDate.now()
        val name = when (day) {
            today -> stringResource(R.string.today)
            today.minusDays(1) -> stringResource(R.string.yesterday)
            else -> DateUtils.formatDateTime(context, calls[0].at, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_ALL)
        }
        Text(name, Modifier.padding(start = 20.dp, top = 16.dp, end = 20.dp, bottom = 8.dp).semantics { heading() }, Nod.colors.secondary, style = Nod.type.caption, fontWeight = FontWeight.SemiBold)
    }
    itemsIndexed(calls, { _, call -> call.id }) { i, call ->
        val top = if (i == 0) 20.dp else 0.dp
        val bottom = if (i == calls.lastIndex) 20.dp else 0.dp
        Column(Modifier.rise(4).padding(horizontal = 12.dp).background(Nod.colors.surface, RoundedCornerShape(top, top, bottom, bottom)).padding(horizontal = 12.dp)) {
            val look = call.verdict.look()
            CallRow(look.icon, look.tone, displayNumber(call.number), stringResource(look.name), detail(call, tagOf[call.number]), symbol = 44.dp) { TimeAndHandling(call) }
            if (i < calls.lastIndex) HorizontalDivider(color = Nod.colors.divider)
        }
    }
}

@Composable
private fun TimeAndHandling(call: CallRecord) = Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Text(DateUtils.formatDateTime(LocalContext.current, call.at, DateUtils.FORMAT_SHOW_TIME), color = Nod.colors.secondary, style = Nod.type.caption)
    when (call.handling) {
        Handling.Ring -> {}
        Handling.Mute -> Icon(painterResource(R.drawable.ic_bell_slash), stringResource(R.string.muted), Modifier.size(14.dp), Nod.colors.secondary)
        Handling.Block -> Icon(painterResource(R.drawable.ic_prohibit), stringResource(R.string.blocked), Modifier.size(14.dp), Nod.colors.secondary)
    }
}

// Shorter than the call card's wording, so a row stays on one line. The user's own tag says more than Nod's guess.
@Composable
private fun detail(call: CallRecord, tag: Tag?) = when {
    tag == Tag.Fine -> stringResource(R.string.detail_safe)
    tag != null -> stringResource(R.string.you_tagged, stringResource(tag.inSentence()))
    else -> when (call.verdict) {
        Verdict.LikelyScam -> stringResource(R.string.detail_reported)
        Verdict.Suspicious -> stringResource(R.string.international_number)
        Verdict.Verified -> stringResource(R.string.detail_verified, call.number.orEmpty().take(4))
        Verdict.Promotion -> stringResource(R.string.detail_promotion)
        Verdict.Urgent -> stringResource(R.string.card_urgent)
        Verdict.Safe -> stringResource(R.string.detail_safe)
        Verdict.Blocked -> stringResource(R.string.detail_blocked)
        Verdict.Unknown -> stringResource(if (call.firstCall) R.string.short_first_call else R.string.short_called_before)
    }
}
