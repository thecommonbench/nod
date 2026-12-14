package app.nod.home

import android.content.Context
import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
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
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.nod.App
import app.nod.Page
import app.nod.Prefs
import app.nod.R
import app.nod.call.CallRecord
import app.nod.call.Handling
import app.nod.call.Tag
import app.nod.call.Verdict
import app.nod.call.displayNumber
import app.nod.call.look
import app.nod.call.shortDetail
import app.nod.setup.title
import app.nod.ui.CallRow
import app.nod.ui.FastScroll
import app.nod.ui.Field
import app.nod.ui.GroupTitle
import app.nod.ui.Nod
import app.nod.ui.NodLogo
import app.nod.ui.Tone
import app.nod.ui.rise
import java.time.ZoneId

@Composable
fun HomeScreen(app: App, go: (Page) -> Unit) {
    val context = LocalContext.current
    val prefs = app.prefs
    val all by app.calls.all().collectAsState(null)
    val tags by app.calls.tags().collectAsState(emptyList())
    var period by rememberSaveable { mutableIntStateOf(7) }
    var filter by rememberSaveable { mutableStateOf(Filter.All) }
    var searching by rememberSaveable { mutableStateOf(false) }
    val query = rememberTextFieldState()
    val closeSearch = {
        searching = false
        query.clearText()
    }
    // Refreshed on every return, so "Today" is right after midnight.
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LifecycleResumeEffect(Unit) {
        now = System.currentTimeMillis()
        onPauseOrDispose {}
    }
    BackHandler(searching, closeSearch)
    // Null means still loading; drawing the empty state then would flash it on every open.
    val history = all ?: return
    val recent = history.inLast(period, now)
    val tagOf = tags.associate { it.number to it.tag }
    Box(Modifier.fillMaxSize().safeDrawingPadding()) {
        Column {
            if (searching) SearchBar(query, closeSearch) else Header(prefs, onSearch = { searching = true }, onSettings = { go(Page.Settings) })
            val typed = query.text.toString()
            // Search covers the whole history, not just the chosen period.
            val shown = if (searching) history.filter { typed.isEmpty() || it.hasNumber(typed) } else recent.filter(filter::matches)
            val days = shown.byDay(ZoneId.systemDefault()).map { (_, group) -> group }
            // One entry for each heading and call, as in the list.
            val times = days.flatMap { group -> listOf(group[0].at) + group.map { it.at } }
            val scroll = rememberLazyListState()
            // The bottom space lets the last call, and the handle, stay clear of Ask Nod.
            FastScroll(scroll, { left -> times.getOrNull(times.size - left)?.let { dayName(context, it) } }, bottom = 96.dp) { LazyColumn(Modifier.fillMaxSize(), scroll, PaddingValues(bottom = 96.dp)) {
                if (searching) {
                    if (shown.isEmpty()) item { Note(stringResource(R.string.search_none)) }
                    return@LazyColumn days.forEach { day(context, it, tagOf, go) }
                }
                if (prefs.paused) item { PausedCard(onResume = { prefs.paused = false }) }
                item { SummaryCard(recent, period, onDays = { period = it }) }
                item { WaitingCard(prefs) }
                if (history.isEmpty()) {
                    item { NoCalls(onSample = { app.card.show(CallRecord("+447700900123", now, Verdict.Suspicious, Handling.Mute, firstCall = true), sample = true) }) }
                } else {
                    item { Filters(recent, filter, onPick = { filter = it }) }
                    if (shown.isEmpty()) item { Note(stringResource(R.string.no_matches, period)) }
                    days.forEach { day(context, it, tagOf, go) }
                }
            } }
        }
        if (!searching) AskNod({ go(Page.Ask) }, Modifier.align(Alignment.BottomEnd))
    }
}

@Composable
private fun Header(prefs: Prefs, onSearch: () -> Unit, onSettings: () -> Unit) = Row(
    Modifier.heightIn(min = 64.dp).padding(start = 20.dp, top = 8.dp, end = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f)) {
        // The logo has room at its sides for the letters to move, so it is pulled back into line with the text.
        NodLogo(54.dp, Modifier.offset(x = (-12).dp).semantics { heading() })
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
            val on = Nod.colors.tone(Tone.Verified)
            val (halo, dot) = if (prefs.paused) Nod.colors.off to Nod.colors.ring else on.tint to on.icon
            Box(Modifier.border(3.dp, halo, CircleShape).padding(3.dp).size(7.dp).background(dot, CircleShape))
            val status = if (prefs.paused) stringResource(R.string.paused) else stringResource(R.string.protection_on, stringResource(prefs.level.title()))
            Text(status, color = Nod.colors.secondary, style = Nod.type.caption)
        }
    }
    IconButton(onSearch, Modifier.size(48.dp)) { Icon(painterResource(R.drawable.ic_magnifying_glass), stringResource(R.string.search_calls), Modifier.size(22.dp)) }
    IconButton(onSettings, Modifier.size(48.dp)) { Icon(painterResource(R.drawable.ic_gear_six), stringResource(R.string.settings), Modifier.size(22.dp)) }
}

@Composable
private fun SearchBar(query: TextFieldState, onClose: () -> Unit) = Row(
    Modifier.heightIn(min = 64.dp).padding(start = 8.dp, top = 8.dp, end = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(focus) { focus.requestFocus() }
    IconButton(onClose, Modifier.size(48.dp)) { Icon(painterResource(R.drawable.ic_caret_left), stringResource(R.string.back), Modifier.size(22.dp)) }
    Row(Modifier.weight(1f).background(Nod.colors.surface, RoundedCornerShape(20.dp)).heightIn(min = 48.dp).padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Field(query, R.string.search_hint, Modifier.weight(1f).focusRequester(focus), KeyboardType.Phone) { keyboard?.hide() }
        if (query.text.isNotEmpty()) IconButton({ query.clearText() }, Modifier.size(48.dp)) { Icon(painterResource(R.drawable.ic_x), stringResource(R.string.clear), Modifier.size(16.dp)) }
    }
}

@Composable
private fun Filters(calls: List<CallRecord>, picked: Filter, onPick: (Filter) -> Unit) = Row(
    Modifier.rise(3).horizontalScroll(rememberScrollState()).padding(start = 16.dp, top = 16.dp, end = 16.dp),
    Arrangement.spacedBy(6.dp),
) {
    Filter.entries.forEach { FilterChip(it, calls.count(it::matches), it == picked) { onPick(it) } }
}

@Composable
private fun Note(text: String) = Text(text, Modifier.fillMaxWidth().padding(24.dp), Nod.colors.secondary, textAlign = TextAlign.Center, style = Nod.type.small)

// Each call is its own list item so long histories stay smooth; the first and last ones round off the card.
private fun LazyListScope.day(context: Context, calls: List<CallRecord>, tagOf: Map<String, Tag>, go: (Page) -> Unit) {
    item("day ${calls[0].id}") { GroupTitle(dayName(context, calls[0].at)) }
    itemsIndexed(calls, { _, call -> call.id }, { _, _ -> "call" }) { i, call ->
        val top = if (i == 0) 20.dp else 0.dp
        val bottom = if (i == calls.lastIndex) 20.dp else 0.dp
        Column(Modifier.padding(horizontal = 12.dp).background(Nod.colors.surface, RoundedCornerShape(top, top, bottom, bottom))
            .then(call.number?.let { Modifier.clickable(null, null, role = Role.Button) { go(Page.Caller(it)) } } ?: Modifier).padding(horizontal = 12.dp)) {
            val look = call.verdict.look()
            CallRow(look.icon, look.tone, displayNumber(call.number), stringResource(look.name), shortDetail(call, tagOf[call.number]), symbol = 44.dp) { TimeAndHandling(call) }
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
