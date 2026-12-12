package app.nod.phone

import android.content.ContentUris
import android.content.Intent
import android.provider.ContactsContract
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
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import app.nod.R
import app.nod.call.displayNumber
import app.nod.call.normalize
import app.nod.home.dayName
import app.nod.ui.GroupTitle
import app.nod.ui.Nod
import app.nod.ui.TopBar

// A saved contact: their numbers and the calls with them. Editing happens in the phone's contacts app, so Nod never changes contacts.
@Composable
fun PersonScreen(app: App, id: Long, onBack: () -> Unit) = Column(Modifier.fillMaxSize().safeDrawingPadding()) {
    val context = LocalContext.current
    val contacts by app.people.contacts.collectAsStateWithLifecycle()
    val log by app.people.log.collectAsStateWithLifecycle()
    // Calls with one person can lie far back.
    LaunchedEffect(Unit) { app.people.readAll() }
    TopBar(onBack) {
        SmallButton(R.drawable.ic_pencil_simple, stringResource(R.string.edit)) {
            context.startActivity(Intent(Intent.ACTION_EDIT, ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, id)).putExtra("finishActivityOnSaveCompleted", true))
        }
    }
    val contact = contacts?.find { it.id == id } ?: return@Column
    val calls = remember(contact, log) { contact.numbers.map(::normalize).let { mine -> log.orEmpty().filter { it.number in mine } } }
    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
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
        if (calls.isNotEmpty()) item { GroupTitle(stringResource(R.string.recent_calls)) }
        pastCalls(calls)
    }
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
