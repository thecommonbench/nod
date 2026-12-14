package app.nod.phone

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.produceState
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.nod.App
import app.nod.Page
import app.nod.R
import app.nod.call.displayNumber
import app.nod.call.normalize
import app.nod.home.dayName
import app.nod.ui.FastScroll
import app.nod.ui.GroupTitle
import app.nod.ui.Nod
import app.nod.ui.TopBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// A saved contact: their numbers, where they are saved and the calls with them.
@Composable
fun PersonScreen(app: App, id: Long, go: (Page) -> Unit, onBack: () -> Unit) = Column(Modifier.fillMaxSize().safeDrawingPadding()) {
    val context = LocalContext.current
    val contacts by app.people.contacts.collectAsStateWithLifecycle()
    val log by app.people.log.collectAsStateWithLifecycle()
    // Calls with one person can lie far back.
    LaunchedEffect(Unit) { app.people.readAll() }
    var now by rememberSaveable { mutableLongStateOf(id) }
    val contact = contacts?.find { it.id == now }
    val saved by produceState<SavedContact?>(null, contact) {
        val copy = value?.names?.keys?.firstOrNull()
        if (contact != null) {
            value = withContext(Dispatchers.IO) { app.book.find(now) }
        } else if (copy != null) {
            // Syncing can make Android link or separate copies of someone, which gives them a new ID.
            withContext(Dispatchers.IO) { app.book.contactOf(copy) }?.let { now = it }
        }
    }
    TopBar(onBack) {
        if (contact != null) SmallButton(R.drawable.ic_pencil_simple, stringResource(R.string.edit)) {
            // Saved only in a place Nod doesn't recognise, so the contacts app edits it.
            if (saved?.places?.isEmpty() == true) context.editElsewhere(now) else go(Page.EditContact(now))
        }
    }
    // Waiting for both means the calls never jump down.
    val places = saved?.places
    if (contact == null || places == null) return@Column
    val calls = remember(contact, log) { contact.numbers.map(::normalize).let { mine -> log.orEmpty().filter { it.number in mine } } }
    val scroll = rememberLazyListState()
    FastScroll(scroll, { left -> calls.getOrNull(calls.size - left)?.let { dayName(context, it.at) } }) { LazyColumn(Modifier.fillMaxSize(), scroll, PaddingValues(bottom = 24.dp)) {
        item {
            Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 20.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
                Avatar(contact.name, contact, 96.dp)
                Text(contact.name, Modifier.semantics { heading() }, textAlign = TextAlign.Center, style = Nod.type.display)
            }
        }
        cardRows(contact.numbers, { it }) { number ->
            Row(Modifier.heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(displayNumber(normalize(number)), Modifier.weight(1f).padding(start = 4.dp), fontWeight = FontWeight.SemiBold)
                SmallButton(R.drawable.ic_chat_text, stringResource(R.string.message)) { context.message(number) }
                SmallButton(R.drawable.ic_phone, stringResource(R.string.call)) { context.call(number) }
            }
        }
        if (places.isNotEmpty()) item {
            GroupTitle(stringResource(R.string.saved_in))
            Places(places)
        }
        if (calls.isNotEmpty()) item { GroupTitle(stringResource(R.string.recent_calls)) }
        pastCalls(calls)
    } }
}

fun LazyListScope.pastCalls(calls: List<LoggedCall>) = cardRows(calls, { it.id }) { call ->
    val context = LocalContext.current
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, top = 12.dp, end = 12.dp, bottom = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Icon(painterResource(call.kind.icon), null, Modifier.size(16.dp), Nod.colors.secondary)
        val length = if (call.seconds > 0) " · " + DateUtils.formatElapsedTime(call.seconds) else ""
        Text(stringResource(call.kind.label) + length, Modifier.weight(1f), style = Nod.type.small)
        Text("${dayName(context, call.at)} ${DateUtils.formatDateTime(context, call.at, DateUtils.FORMAT_SHOW_TIME)}", color = Nod.colors.secondary, style = Nod.type.caption)
    }
}
