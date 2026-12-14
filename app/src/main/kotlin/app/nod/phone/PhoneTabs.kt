package app.nod.phone

import android.Manifest.permission.READ_CALL_LOG
import android.Manifest.permission.READ_CONTACTS
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.telecom.TelecomManager
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.nod.App
import app.nod.BuildConfig
import app.nod.Page
import app.nod.R
import app.nod.call.displayNumber
import app.nod.call.look
import app.nod.call.normalize
import app.nod.home.HomeScreen
import app.nod.home.dayName
import app.nod.ui.Card
import app.nod.ui.FastScroll
import app.nod.ui.GroupTitle
import app.nod.ui.Nod
import app.nod.ui.PillButton
import app.nod.ui.Symbol
import app.nod.ui.Tone
import app.nod.ui.shrinkOnPress
import app.nod.ui.softShadow
import java.text.NumberFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

enum class Tab(@DrawableRes val icon: Int, @StringRes val label: Int) {
    Calls(R.drawable.ic_phone, R.string.tab_calls),
    Contacts(R.drawable.ic_address_book, R.string.tab_contacts),
    Shield(R.drawable.ic_shield_check, R.string.tab_shield),
}

// What Home becomes while Nod is the phone app. The shield's own Home is the last tab.
@Composable
fun PhoneTabs(app: App, go: (Page) -> Unit, dialled: String?) = Column(Modifier.fillMaxSize()) {
    // The tabs to step back through. Calls is always the first, so going back leaves the app only from there.
    var visited by rememberSaveable { mutableStateOf(listOf(Tab.Calls)) }
    val tab = visited.last()
    BackHandler(visited.size > 1) { visited = visited.dropLast(1) }
    var typed by rememberSaveable { mutableStateOf(dialled.orEmpty()) }
    var dialling by rememberSaveable { mutableStateOf(dialled != null) }
    var barHeight by remember { mutableIntStateOf(0) }
    val kept = rememberSaveableStateHolder()
    // The keyboard covers the tab bar, so a tab makes room only for the part of the keyboard above it.
    Box(Modifier.weight(1f).consumeWindowInsets(WindowInsets.navigationBars).consumeWindowInsets(WindowInsets(bottom = barHeight))) {
        kept.SaveableStateProvider(tab) {
            when (tab) {
                Tab.Calls -> Calls(app, go)
                Tab.Contacts -> Contacts(app, go)
                Tab.Shield -> HomeScreen(app, go)
            }
        }
        // The shield has Ask Nod in this place.
        if (tab != Tab.Shield) KeypadButton(Modifier.align(Alignment.BottomCenter)) { dialling = true }
    }
    if (dialling) Keypad(app, typed, { typed = it }) { dialling = false }
    Row(Modifier.onSizeChanged { barHeight = it.height }.fillMaxWidth().background(Nod.colors.surface).navigationBarsPadding().selectableGroup()) {
        Tab.entries.forEach {
            val ink = if (it == tab) Nod.colors.text else Nod.colors.secondary
            Column(
                Modifier.weight(1f).selectable(it == tab, null, null, role = Role.Tab) { visited = if (it == Tab.Calls) listOf(it) else visited - it + it }.heightIn(min = 64.dp).padding(vertical = 8.dp),
                Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                Alignment.CenterHorizontally,
            ) {
                Box(Modifier.background(if (it == tab) Nod.colors.fill else Nod.colors.surface, CircleShape).padding(horizontal = 16.dp, vertical = 4.dp)) {
                    Icon(painterResource(it.icon), null, Modifier.size(22.dp), ink)
                }
                Text(stringResource(it.label), color = ink, style = Nod.type.caption, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

// Lets the end of a list scroll clear of the keypad button.
val KeypadSpace = 96.dp

@Composable
private fun KeypadButton(modifier: Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Box(
        modifier.padding(bottom = 16.dp).shrinkOnPress(source).softShadow(CircleShape, 8.dp).size(64.dp).background(Nod.colors.raised, CircleShape)
            .clickable(source, null, role = Role.Button, onClick = onClick),
        Alignment.Center,
    ) { Icon(painterResource(R.drawable.ic_numpad), stringResource(R.string.keypad), Modifier.size(28.dp), Nod.colors.onRaised) }
}

@Composable
private fun Title(@StringRes text: Int, count: Int = 0, end: @Composable () -> Unit = {}) =
    Row(Modifier.heightIn(min = 64.dp).padding(start = 20.dp, top = 8.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        val title = buildAnnotatedString {
            append(stringResource(text))
            if (count > 0) withStyle(Nod.type.body.toSpanStyle().copy(Nod.colors.secondary)) { append("  ${NumberFormat.getInstance().format(count)}") }
        }
        Text(title, Modifier.weight(1f).semantics { heading() }, style = Nod.type.display)
        end()
    }

// Each row is its own list item so long lists stay smooth; the first and last ones round off the card.
fun <T> LazyListScope.cardRows(rows: List<T>, key: (T) -> Any, row: @Composable (T) -> Unit) = itemsIndexed(rows, { _, it -> key(it) }, { _, _ -> "row" }) { i, it ->
    CardRow(first = i == 0, last = i == rows.lastIndex) { row(it) }
}

@Composable
private fun CardRow(first: Boolean, last: Boolean, content: @Composable () -> Unit) {
    val top = if (first) 20.dp else 0.dp
    val bottom = if (last) 20.dp else 0.dp
    val shape = if (first || last) RoundedCornerShape(top, top, bottom, bottom) else RectangleShape
    Column(Modifier.padding(horizontal = 12.dp).background(Nod.colors.surface, shape).padding(start = 12.dp, end = 4.dp)) {
        content()
        if (!last) HorizontalDivider(Modifier.padding(end = 8.dp), color = Nod.colors.divider)
    }
}

// A new search starts from its first match.
@Composable
private fun rememberResults(typed: String) = rememberLazyListState().also { LaunchedEffect(typed) { it.scrollToItem(0) } }

@Composable
private fun Note(@StringRes text: Int) = Text(stringResource(text), Modifier.fillMaxWidth().padding(24.dp), Nod.colors.secondary, textAlign = TextAlign.Center)

@Composable
private fun Calls(app: App, go: (Page) -> Unit) = Column(Modifier.fillMaxSize().safeDrawingPadding()) {
    val context = LocalContext.current
    val query = rememberTextFieldState()
    Title(R.string.tab_calls)
    if (!context.may(READ_CALL_LOG)) return@Column NeedsAccess(R.string.calls_access) { context.startActivity(context.appSettings()) }
    SearchField(query)
    val list by app.people.calls.collectAsStateWithLifecycle()
    val calls = list ?: return@Column
    // Seeing this list is what the "missed call" notice was for, so a list hidden behind another app doesn't count.
    LifecycleResumeEffect(calls.rows.firstOrNull()?.id) {
        context.seenMissedCalls()
        onPauseOrDispose {}
    }
    if (calls.rows.isEmpty()) return@Column Note(R.string.calls_none)
    val typed = query.text.toString()
    // A long history takes a while to search, so that happens away from the thread that draws. What is on screen stays until the results are ready.
    val results by produceState<Pair<String, List<CallItem>>?>(null, calls, typed) {
        value = if (typed.isBlank()) null else withContext(Dispatchers.Default) {
            val search = Search(typed)
            // Typing on cancels this, and the check makes it stop at once.
            typed to calls.rows.filter { ensureActive(); search.finds(it) }.byDay()
        }
    }
    val scroll = rememberLazyListState()
    val (searched, found) = results?.takeIf { typed.isNotBlank() } ?: run {
        LaunchedEffect(scroll) {
            snapshotFlow { scroll.layoutInfo.run { totalItemsCount - (visibleItemsInfo.lastOrNull()?.index ?: 0) } }.collect { if (it < 40) app.people.readMore() }
        }
        // The handle stands for the whole history, so grabbing it reads the rest.
        return@Column CallItems(calls.items, "", scroll, go, onGrab = app.people::readAll)
    }
    // Search covers the whole history, not just what has been scrolled to.
    LaunchedEffect(Unit) { app.people.readAll() }
    if (found.isEmpty()) {
        if (calls.whole) Note(R.string.calls_unmatched)
        return@Column
    }
    CallItems(found, searched, rememberResults(searched), go)
}

@Composable
private fun CallItems(items: List<CallItem>, typed: String, scroll: LazyListState, go: (Page) -> Unit, onGrab: () -> Unit = {}) {
    val context = LocalContext.current
    val day = { left: Int -> items.getOrNull(items.size - left)?.let { dayName(context, if (it is CallRow) it.at else (it as CallDay).at) } }
    FastScroll(scroll, day, onGrab = onGrab) { LazyColumn(Modifier.fillMaxSize(), scroll, PaddingValues(bottom = KeypadSpace)) {
        items(items, { if (it is CallRow) it.id else "day ${(it as CallDay).at}" }, { it is CallRow }) {
            when (it) {
                is CallDay -> GroupTitle(dayName(context, it.at))
                is CallRow -> CardRow(it.first, it.last) { LoggedRow(it, typed, go) }
            }
        }
    } }
}

// Only the phone app may clear this notice.
@Suppress("MissingPermission")
private fun Context.seenMissedCalls() {
    if (isPhoneApp && !BuildConfig.SANDBOX) getSystemService(TelecomManager::class.java).cancelMissedCallsNotification()
}

@Composable
private fun LoggedRow(row: CallRow, typed: String, go: (Page) -> Unit) {
    val context = LocalContext.current
    val look = row.verdict?.look()
    val tone = look?.tone ?: Tone.Neutral
    val line = if (look == null) AnnotatedString(row.detail) else buildAnnotatedString {
        withStyle(SpanStyle(Nod.colors.tone(tone).text, fontWeight = FontWeight.SemiBold)) { append(stringResource(look.name)) }
        append(" · ${row.detail}")
    }
    val page = row.contact?.let { Page.Person(it.id) } ?: row.number?.let { Page.Caller(it) }
    val open = if (page == null) Modifier else Modifier.clickable(null, null, role = Role.Button) { go(page) }
    val title = marked(row.title, typed)
    PhoneRow(if (row.count > 1) title + AnnotatedString(" (${row.count})") else title, line, row.dialString?.let { { context.call(it) } }, open) {
        if (row.saved) Avatar(row.title, row.contact, 44.dp) else Symbol(look?.icon ?: row.kind.icon, tone, 44.dp)
    }
}

val Kind.icon get() = when (this) {
    Kind.Incoming -> R.drawable.ic_phone_incoming
    Kind.Outgoing -> R.drawable.ic_phone_outgoing
    Kind.Missed -> R.drawable.ic_phone_x
    Kind.Declined -> R.drawable.ic_phone_disconnect
    Kind.Blocked -> R.drawable.ic_prohibit
}

val Kind.label get() = when (this) {
    Kind.Incoming -> R.string.kind_incoming
    Kind.Outgoing -> R.string.kind_outgoing
    Kind.Missed -> R.string.kind_missed
    Kind.Declined -> R.string.kind_declined
    Kind.Blocked -> R.string.blocked
}

@Composable
private fun Contacts(app: App, go: (Page) -> Unit) = Column(Modifier.fillMaxSize().safeDrawingPadding()) {
    val context = LocalContext.current
    val query = rememberTextFieldState()
    val all by app.people.contacts.collectAsStateWithLifecycle()
    Title(R.string.tab_contacts, all.orEmpty().size) {
        SmallButton(R.drawable.ic_user_plus, stringResource(R.string.new_contact)) { go(Page.NewContact()) }
    }
    if (!context.may(READ_CONTACTS)) return@Column NeedsAccess(R.string.contacts_access) { context.startActivity(context.appSettings()) }
    if (all?.isEmpty() == true) return@Column NoContacts(app)
    SearchField(query)
    val contacts = all ?: return@Column
    val typed = query.text.toString()
    if (typed.isNotBlank()) {
        val found = remember(contacts, typed) { contacts.filter(Search(typed)::finds) }
        if (found.isEmpty()) return@Column Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = KeypadSpace)) {
            Note(R.string.contacts_unmatched)
            GroupTitle(stringResource(R.string.bring_more))
            Card { ContactSources(app) }
        }
        val results = rememberResults(typed)
        return@Column FastScroll(results, found::initialAt) {
            LazyColumn(Modifier.fillMaxSize(), results, PaddingValues(bottom = KeypadSpace)) { cardRows(found, { it.id }) { ContactRow(it, typed, go) } }
        }
    }
    val starred = remember(contacts) { contacts.filter { it.starred } }
    val scroll = rememberLazyListState()
    FastScroll(scroll, contacts::initialAt) { LazyColumn(Modifier.fillMaxSize(), scroll, PaddingValues(bottom = KeypadSpace)) {
        item("offer") { AnimatedVisibility(contacts.size <= app.prefs.offerUpTo) { BringCard(app) } }
        if (starred.isNotEmpty()) {
            item("starred", "title") { GroupTitle(stringResource(R.string.favourites)) }
            cardRows(starred, { "starred ${it.id}" }) { ContactRow(it, "", go) }
            item("all", "title") { GroupTitle(stringResource(R.string.all_contacts)) }
        }
        cardRows(contacts, { it.id }) { ContactRow(it, "", go) }
    } }
}

private fun List<Contact>.initialAt(left: Int) = getOrNull(size - left)?.let { initial(it.name) }

// With several numbers, the user picks one on the contact's own page.
@Composable
private fun ContactRow(contact: Contact, typed: String, go: (Page) -> Unit) {
    val context = LocalContext.current
    val open = { go(Page.Person(contact.id)) }
    val line = if (contact.numbers.size == 1) displayNumber(normalize(contact.numbers[0])) else stringResource(R.string.numbers_saved, contact.numbers.size)
    val call = when (contact.numbers.size) {
        0 -> null
        1 -> ({ context.call(contact.numbers[0]) })
        else -> open
    }
    PhoneRow(marked(contact.name, typed), marked(line, typed), call, Modifier.clickable(null, null, role = Role.Button, onClick = open)) { Avatar(contact.name, contact, 44.dp) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Keypad(app: App, typed: String, onType: (String) -> Unit, onClose: () -> Unit) = ModalBottomSheet(
    onClose,
    sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded)),
    containerColor = Nod.colors.background,
) {
    val context = LocalContext.current
    val contacts by app.people.contacts.collectAsStateWithLifecycle()
    val found = remember(contacts, typed) { contacts.orEmpty().filter(Search(typed)::findsByKeys) }
    val call = { number: String ->
        context.call(number)
        onType("")
        onClose()
    }
    val scroll = rememberResults(typed)
    // Half a row shows at the bottom as a sign that there are more.
    FastScroll(scroll, found::initialAt, Modifier.weight(1f, fill = false).heightIn(max = 232.dp)) { LazyColumn(Modifier.fillMaxWidth(), scroll) {
        cardRows(found, { it.id }) { contact ->
            val number = contact.numbers.find { normalize(typed) in normalize(it) } ?: contact.numbers.firstOrNull().orEmpty()
            PhoneRow(AnnotatedString(contact.name), AnnotatedString(displayNumber(normalize(number))), { call(number) }) { Avatar(contact.name, contact, 44.dp) }
        }
    } }
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (typed.isEmpty()) {
            Box(Modifier.weight(1f), Alignment.Center) { PillButton(stringResource(R.string.paste_number), { onType(context.copiedNumber()) }, strong = false) }
        } else {
            Box(Modifier.size(48.dp))
            val copy = {
                context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(null, typed))
                context.say(R.string.number_copied)
            }
            Text(typed, Modifier.weight(1f).combinedClickable(null, null, onLongClickLabel = stringResource(R.string.copy_number), onLongClick = copy) {}, textAlign = TextAlign.Center, style = Nod.type.display, maxLines = 1, overflow = TextOverflow.StartEllipsis)
            Box(Modifier.size(48.dp).combinedClickable(onLongClick = { onType("") }, role = Role.Button) { onType(typed.dropLast(1)) }, Alignment.Center) {
                Icon(painterResource(R.drawable.ic_backspace), stringResource(R.string.delete), Modifier.size(24.dp))
            }
        }
    }
    Dialpad(Modifier.padding(horizontal = 24.dp)) { onType(typed + it) }
    Box(Modifier.align(Alignment.CenterHorizontally).padding(vertical = 16.dp)) { BigButton(R.drawable.ic_phone, stringResource(R.string.call), Nod.colors.tone(Tone.Verified).icon, if (Nod.colors.dark) Nod.colors.background else Color.White) { if (typed.isNotEmpty()) call(typed) } }
}

private fun Context.copiedNumber() = getSystemService(ClipboardManager::class.java).primaryClip?.getItemAt(0)?.coerceToText(this)?.filter { it in "0123456789+*#,;" }?.toString().orEmpty()
