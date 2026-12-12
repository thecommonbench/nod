package app.nod.phone

import android.Manifest.permission.READ_CALL_LOG
import android.Manifest.permission.READ_CONTACTS
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.provider.ContactsContract
import android.telecom.TelecomManager
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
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
import app.nod.ui.GroupTitle
import app.nod.ui.Nod
import app.nod.ui.PillButton
import app.nod.ui.Symbol
import app.nod.ui.Tone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

enum class Tab(@DrawableRes val icon: Int, @StringRes val label: Int) {
    Calls(R.drawable.ic_phone, R.string.tab_calls),
    Contacts(R.drawable.ic_address_book, R.string.tab_contacts),
    Keypad(R.drawable.ic_numpad, R.string.keypad),
    Shield(R.drawable.ic_shield_check, R.string.tab_shield),
}

// What Home becomes while Nod is the phone app. The shield's own Home is the last tab.
@Composable
fun PhoneTabs(app: App, go: (Page) -> Unit, dialled: String?) = Column(Modifier.fillMaxSize()) {
    var tab by rememberSaveable { mutableStateOf(if (dialled == null) Tab.Calls else Tab.Keypad) }
    var typed by rememberSaveable { mutableStateOf(dialled.orEmpty()) }
    val kept = rememberSaveableStateHolder()
    Box(Modifier.weight(1f).consumeWindowInsets(WindowInsets.navigationBars)) {
        kept.SaveableStateProvider(tab) {
            when (tab) {
                Tab.Calls -> Calls(app, go)
                Tab.Contacts -> Contacts(app, go)
                Tab.Keypad -> Keypad(app, typed) { typed = it }
                Tab.Shield -> HomeScreen(app, go)
            }
        }
    }
    Row(Modifier.fillMaxWidth().background(Nod.colors.surface).navigationBarsPadding().selectableGroup()) {
        Tab.entries.forEach {
            val ink = if (it == tab) Nod.colors.text else Nod.colors.secondary
            Column(
                Modifier.weight(1f).selectable(it == tab, null, null, role = Role.Tab) { tab = it }.heightIn(min = 64.dp).padding(vertical = 8.dp),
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

@Composable
private fun Title(@StringRes text: Int, end: @Composable () -> Unit = {}) =
    Row(Modifier.heightIn(min = 64.dp).padding(start = 20.dp, top = 8.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(text), Modifier.weight(1f).semantics { heading() }, style = Nod.type.display)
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
        return@Column CallItems(calls.items, "", scroll, go)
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
private fun CallItems(items: List<CallItem>, typed: String, scroll: LazyListState, go: (Page) -> Unit) {
    val context = LocalContext.current
    LazyColumn(Modifier.fillMaxSize(), scroll, PaddingValues(bottom = 24.dp)) {
        items(items, { if (it is CallRow) it.id else "day ${(it as CallDay).at}" }, { it is CallRow }) {
            when (it) {
                is CallDay -> GroupTitle(dayName(context, it.at))
                is CallRow -> CardRow(it.first, it.last) { LoggedRow(it, typed, go) }
            }
        }
    }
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
    Title(R.string.tab_contacts) {
        SmallButton(R.drawable.ic_user_plus, stringResource(R.string.new_contact)) { context.startActivity(Intent(Intent.ACTION_INSERT, ContactsContract.Contacts.CONTENT_URI)) }
    }
    if (!context.may(READ_CONTACTS)) return@Column NeedsAccess(R.string.contacts_access) { context.startActivity(context.appSettings()) }
    SearchField(query)
    val all by app.people.contacts.collectAsStateWithLifecycle()
    val contacts = all ?: return@Column
    if (contacts.isEmpty()) return@Column Note(R.string.contacts_none)
    val typed = query.text.toString()
    if (typed.isNotBlank()) {
        val found = remember(contacts, typed) { contacts.filter(Search(typed)::finds) }
        if (found.isEmpty()) return@Column Note(R.string.contacts_unmatched)
        return@Column LazyColumn(Modifier.fillMaxSize(), rememberResults(typed), PaddingValues(bottom = 24.dp)) { cardRows(found, { it.id }) { ContactRow(it, typed, go) } }
    }
    val starred = remember(contacts) { contacts.filter { it.starred } }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        if (starred.isNotEmpty()) {
            item("starred", "title") { GroupTitle(stringResource(R.string.favourites)) }
            cardRows(starred, { "starred ${it.id}" }) { ContactRow(it, "", go) }
            item("all", "title") { GroupTitle(stringResource(R.string.all_contacts)) }
        }
        cardRows(contacts, { it.id }) { ContactRow(it, "", go) }
    }
}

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

@Composable
private fun Keypad(app: App, typed: String, onType: (String) -> Unit) = Column(Modifier.fillMaxSize().safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
    val context = LocalContext.current
    val contacts by app.people.contacts.collectAsStateWithLifecycle()
    val found = remember(contacts, typed) { contacts.orEmpty().filter(Search(typed)::findsByKeys) }
    LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(vertical = 12.dp)) {
        cardRows(found, { it.id }) { contact ->
            val number = contact.numbers.find { normalize(typed) in normalize(it) } ?: contact.numbers.firstOrNull().orEmpty()
            PhoneRow(AnnotatedString(contact.name), AnnotatedString(displayNumber(normalize(number))), { context.call(number) }) { Avatar(contact.name, contact, 44.dp) }
        }
    }
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (typed.isEmpty()) {
            Box(Modifier.weight(1f), Alignment.Center) { PillButton(stringResource(R.string.paste_number), { onType(context.copiedNumber()) }, strong = false) }
        } else {
            Box(Modifier.size(48.dp))
            Text(typed, Modifier.weight(1f), textAlign = TextAlign.Center, style = Nod.type.display, maxLines = 1, overflow = TextOverflow.StartEllipsis)
            Box(Modifier.size(48.dp).combinedClickable(onLongClick = { onType("") }, role = Role.Button) { onType(typed.dropLast(1)) }, Alignment.Center) {
                Icon(painterResource(R.drawable.ic_backspace), stringResource(R.string.delete), Modifier.size(24.dp))
            }
        }
    }
    Dialpad(Modifier.padding(horizontal = 24.dp)) { onType(typed + it) }
    Box(Modifier.padding(vertical = 16.dp)) { BigButton(R.drawable.ic_phone, stringResource(R.string.call), Tone.Verified) { if (typed.isNotEmpty()) context.call(typed) } }
}

private fun Context.copiedNumber() = getSystemService(ClipboardManager::class.java).primaryClip?.getItemAt(0)?.coerceToText(this)?.filter { it in "0123456789+*#,;" }?.toString().orEmpty()
