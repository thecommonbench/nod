package app.nod.phone

import android.Manifest.permission.READ_CALL_LOG
import android.Manifest.permission.READ_CONTACTS
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.provider.ContactsContract
import android.telecom.TelecomManager
import android.text.format.DateUtils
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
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
import app.nod.App
import app.nod.Page
import app.nod.R
import app.nod.call.Verdict
import app.nod.call.displayNumber
import app.nod.call.look
import app.nod.call.normalize
import app.nod.home.HomeScreen
import app.nod.home.dayName
import app.nod.ui.Field
import app.nod.ui.GroupTitle
import app.nod.ui.Nod
import app.nod.ui.PillButton
import app.nod.ui.Symbol
import app.nod.ui.Tone
import java.time.Instant
import java.time.ZoneId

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
fun <T> LazyListScope.cardRows(rows: List<T>, key: (T) -> Any, row: @Composable (T) -> Unit) = itemsIndexed(rows, { _, it -> key(it) }) { i, it ->
    val top = if (i == 0) 20.dp else 0.dp
    val bottom = if (i == rows.lastIndex) 20.dp else 0.dp
    Column(Modifier.padding(horizontal = 12.dp).background(Nod.colors.surface, RoundedCornerShape(top, top, bottom, bottom)).padding(start = 12.dp, end = 4.dp)) {
        row(it)
        if (i < rows.lastIndex) HorizontalDivider(Modifier.padding(end = 8.dp), color = Nod.colors.divider)
    }
}

@Composable
private fun Note(@StringRes text: Int) = Text(stringResource(text), Modifier.fillMaxWidth().padding(24.dp), Nod.colors.secondary, textAlign = TextAlign.Center)

@Composable
private fun Calls(app: App, go: (Page) -> Unit) = Column(Modifier.fillMaxSize().safeDrawingPadding()) {
    val context = LocalContext.current
    Title(R.string.tab_calls)
    if (!context.may(READ_CALL_LOG)) return@Column NeedsAccess(R.string.calls_access) { context.startActivity(context.appSettings()) }
    val log by app.people.log.collectAsState()
    val contacts by app.people.contacts.collectAsState()
    val checked by app.calls.all().collectAsState(null)
    val calls = log ?: return@Column
    // Seeing this list is what the "missed call" notice was for, so a list hidden behind another app doesn't count.
    LifecycleResumeEffect(calls) {
        context.seenMissedCalls()
        onPauseOrDispose {}
    }
    val people = remember(contacts) { contacts?.byNumber() } ?: return@Column
    val verdicts = remember(checked) { checked.orEmpty().reversed().associate { it.number to it.verdict } }
    val days = remember(calls) {
        val day = { at: Long -> Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate() }
        calls.inRows(day).groupBy { day(it[0].at) }.values.toList()
    }
    if (calls.isEmpty()) return@Column Note(R.string.calls_none)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        days.forEach { rows ->
            item(rows[0][0].at) { GroupTitle(dayName(context, rows[0][0].at)) }
            cardRows(rows, { it[0].id }) { row -> LoggedRow(row, people[row[0].number], verdicts[row[0].number], go) }
        }
    }
}

// Only the phone app may clear this notice.
@Suppress("MissingPermission")
private fun Context.seenMissedCalls() {
    if (isPhoneApp) getSystemService(TelecomManager::class.java).cancelMissedCallsNotification()
}

@Composable
private fun LoggedRow(row: List<LoggedCall>, contact: Contact?, verdict: Verdict?, go: (Page) -> Unit) {
    val context = LocalContext.current
    val call = row[0]
    val number = call.number
    val title = contact?.name ?: displayNumber(number)
    val look = verdict?.look()?.takeIf { contact == null }
    val tone = Nod.colors.tone(look?.tone ?: Tone.Neutral)
    val line = buildAnnotatedString {
        if (look != null) {
            withStyle(SpanStyle(tone.text, fontWeight = FontWeight.SemiBold)) { append(stringResource(look.name)) }
            append(" · ")
        }
        append(stringResource(call.kind.label))
        append(" · " + DateUtils.formatDateTime(context, call.at, DateUtils.FORMAT_SHOW_TIME))
    }
    val open = when {
        contact != null -> Modifier.clickable(null, null, role = Role.Button) { go(Page.Person(contact.id)) }
        number != null -> Modifier.clickable(null, null, role = Role.Button) { go(Page.Caller(number)) }
        else -> Modifier
    }
    PhoneRow(if (row.size > 1) "$title (${row.size})" else title, line, call.dialString?.let { { context.call(it) } }, open) {
        if (contact != null) Avatar(contact, 44.dp) else Symbol(look?.icon ?: call.kind.icon, look?.tone ?: Tone.Neutral, 44.dp)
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
    val keyboard = LocalSoftwareKeyboardController.current
    val query = rememberTextFieldState()
    Title(R.string.tab_contacts) {
        SmallButton(R.drawable.ic_user_plus, stringResource(R.string.new_contact)) { context.startActivity(Intent(Intent.ACTION_INSERT, ContactsContract.Contacts.CONTENT_URI)) }
    }
    if (!context.may(READ_CONTACTS)) return@Column NeedsAccess(R.string.contacts_access) { context.startActivity(context.appSettings()) }
    val all by app.people.contacts.collectAsState()
    val contacts = all ?: return@Column
    if (contacts.isEmpty()) return@Column Note(R.string.contacts_none)
    Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp).background(Nod.colors.surface, RoundedCornerShape(20.dp)).heightIn(min = 48.dp).padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Field(query, R.string.contacts_hint, Modifier.weight(1f)) { keyboard?.hide() }
        if (query.text.isNotEmpty()) SmallButton(R.drawable.ic_x, stringResource(R.string.clear)) { query.clearText() }
    }
    val typed = query.text.toString()
    val found = if (typed.isBlank()) contacts else contacts.filter { it.matchesText(typed) }
    if (found.isEmpty()) return@Column Note(R.string.contacts_unmatched)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        val starred = if (typed.isBlank()) found.filter { it.starred } else emptyList()
        if (starred.isNotEmpty()) {
            item("starred") { GroupTitle(stringResource(R.string.favourites)) }
            cardRows(starred, { "starred ${it.id}" }) { ContactRow(it, go) }
            item("all") { GroupTitle(stringResource(R.string.all_contacts)) }
        }
        cardRows(found, { it.id }) { ContactRow(it, go) }
    }
}

// With several numbers, the user picks one on the contact's own page.
@Composable
private fun ContactRow(contact: Contact, go: (Page) -> Unit) {
    val context = LocalContext.current
    val open = { go(Page.Person(contact.id)) }
    val line = if (contact.numbers.size == 1) displayNumber(normalize(contact.numbers[0])) else stringResource(R.string.numbers_saved, contact.numbers.size)
    val call = when (contact.numbers.size) {
        0 -> null
        1 -> ({ context.call(contact.numbers[0]) })
        else -> open
    }
    PhoneRow(contact.name, AnnotatedString(line), call, Modifier.clickable(null, null, role = Role.Button, onClick = open)) { Avatar(contact, 44.dp) }
}

@Composable
private fun Keypad(app: App, typed: String, onType: (String) -> Unit) = Column(Modifier.fillMaxSize().safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
    val context = LocalContext.current
    val contacts by app.people.contacts.collectAsState()
    val found = remember(contacts, typed) { contacts.orEmpty().filter { it.matchesKeys(typed) } }
    LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(vertical = 12.dp)) {
        cardRows(found, { it.id }) { contact ->
            val number = contact.numbers.find { normalize(typed) in normalize(it) } ?: contact.numbers.firstOrNull().orEmpty()
            PhoneRow(contact.name, AnnotatedString(displayNumber(normalize(number))), { context.call(number) }) { Avatar(contact, 44.dp) }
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
