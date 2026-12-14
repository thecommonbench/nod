package app.nod.phone

import android.Manifest.permission.WRITE_CONTACTS
import android.accounts.Account
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.Contacts
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.Intents.Insert
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.nod.App
import app.nod.Page
import app.nod.R
import app.nod.settings.MoreRow
import app.nod.ui.Card
import app.nod.ui.GroupTitle
import app.nod.ui.Nod
import app.nod.ui.NodButton
import app.nod.ui.Paragraph
import app.nod.ui.Screen
import app.nod.ui.TopBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// One number being typed, and the rows it came from. A new one has none.
private class NumberInput(val rows: List<Long>, val text: TextFieldState)

private val InputsSaver = listSaver<SnapshotStateList<NumberInput>, SavedNumber>(
    save = { lines -> lines.map { SavedNumber(it.rows, it.text.text.toString()) } },
    restore = { saved -> saved.map(::line).toMutableStateList() },
)

private fun line(number: SavedNumber) = NumberInput(number.rows, TextFieldState(number.number))

private fun List<NumberInput>.typed() = map { SavedNumber(it.rows, it.text.text.toString()) }

@Composable
private fun rememberLines(numbers: List<SavedNumber>) = rememberSaveable(saver = InputsSaver) { numbers.map(::line).toMutableStateList() }

@Composable
fun NewContactScreen(app: App, number: String, go: (Page) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val name = rememberTextFieldState()
    val lines = rememberLines(listOf(SavedNumber(emptyList(), number)))
    var place by rememberSaveable { mutableStateOf<Place?>(null) }
    val save = rememberSaving(R.string.save_failed, {
        val person = newContact(name.text.toString(), lines.typed().map { it.number })
        place?.let { app.book.add(person, it) }
    }) {
        onBack()
        go(Page.Person(it))
    }
    Screen({ TopBar(onBack, stringResource(R.string.new_contact)) }, { SaveButton(name, lines, save) }) {
        Fields(name, lines)
        GroupTitle(stringResource(R.string.save_to))
        Card { SaveTo(app, place) { place = it } }
        MoreDetails {
            context.addElsewhere(name.text.toString(), lines.typed().map { it.number }, place)
            onBack()
        }
    }
}

@Composable
fun EditContactScreen(app: App, id: Long, go: (Page) -> Unit, onBack: () -> Unit) {
    // Kept with what is being typed, so both still match after the phone is turned.
    var saved by rememberSaveable { mutableStateOf<SavedContact?>(null) }
    LaunchedEffect(Unit) { if (saved == null) saved = withContext(Dispatchers.IO) { app.book.find(id) } }
    val contact = saved
    if (contact == null || contact.places.isEmpty()) return TopBar(onBack, stringResource(R.string.edit_contact))
    val context = LocalContext.current
    val name = rememberTextFieldState(contact.name)
    val lines = rememberLines(contact.numbers)
    var deleting by rememberSaveable { mutableStateOf(false) }
    val write = { app.book.save(contact, contact.changeTo(name.text.toString(), lines.typed())) }
    // Renaming can make Android link or separate copies, which gives the person a new ID.
    val reopen = { now: Long ->
        onBack()
        if (now != id) {
            onBack()
            go(Page.Person(now))
        }
    }
    val save = rememberSaving(R.string.save_failed, write, reopen)
    val saveThenMore = rememberSaving(R.string.save_failed, write) {
        reopen(it)
        context.editElsewhere(it)
    }
    val delete = rememberSaving(R.string.delete_failed, { app.book.delete(id).takeIf { it } }) {
        onBack()
        onBack()
    }
    Screen({ TopBar(onBack, stringResource(R.string.edit_contact)) }, { SaveButton(name, lines, save) }) {
        Fields(name, lines)
        GroupTitle(stringResource(R.string.saved_in))
        Places(contact.places)
        MoreDetails(saveThenMore)
        Box(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) { NodButton(stringResource(R.string.delete_contact), { deleting = true }, quiet = true, danger = true) }
    }
    if (deleting) DeleteSheet(contact, delete) { deleting = false }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DeleteSheet(contact: SavedContact, onDelete: () -> Unit, onClose: () -> Unit) = ModalBottomSheet(onClose, containerColor = Nod.colors.surface) {
    val accounts = contact.places.mapNotNull { it.google }
    Column(Modifier.padding(start = 24.dp, end = 24.dp, bottom = 16.dp).navigationBarsPadding()) {
        Text(stringResource(R.string.delete_title, contact.name.ifEmpty { contact.numbers.firstOrNull()?.number.orEmpty() }), Modifier.semantics { heading() }, style = Nod.type.title)
        Paragraph(
            if (accounts.isEmpty()) stringResource(R.string.delete_phone) else stringResource(R.string.delete_google, accounts.joinToString(", ")),
            Modifier.padding(top = 4.dp, bottom = 20.dp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            NodButton(stringResource(R.string.delete), onDelete, danger = true)
            NodButton(stringResource(R.string.keep), onClose, quiet = true)
        }
    }
}

@Composable
private fun SaveButton(name: TextFieldState, lines: List<NumberInput>, onSave: () -> Unit) {
    val context = LocalContext.current
    NodButton(stringResource(R.string.save), {
        if (name.text.isBlank() && lines.typed().none { it.number.any(Char::isDigit) }) context.say(R.string.contact_empty) else onSave()
    })
}

@Composable
private fun ColumnScope.Fields(name: TextFieldState, lines: SnapshotStateList<NumberInput>) {
    Card(Modifier.padding(top = 12.dp)) { Input(name, R.string.name, KeyboardOptions(KeyboardCapitalization.Words, imeAction = ImeAction.Next)) }
    Card(Modifier.padding(top = 12.dp)) {
        lines.forEach { line ->
            key(line) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Input(line.text, R.string.number, KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Next), Modifier.weight(1f))
                    if (lines.size > 1 || line.rows.isNotEmpty()) SmallButton(R.drawable.ic_x, stringResource(R.string.remove_number)) { lines -= line }
                }
                HorizontalDivider(color = Nod.colors.divider)
            }
        }
        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(null, null, role = Role.Button) { lines += NumberInput(emptyList(), TextFieldState()) },
            Arrangement.spacedBy(12.dp),
            Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.ic_plus), null, Modifier.size(18.dp))
            Text(stringResource(R.string.add_number), fontWeight = FontWeight.SemiBold)
        }
    }
}

// The label is part of the field, so tapping anywhere in the row starts typing.
@Composable
private fun Input(text: TextFieldState, @StringRes label: Int, keyboard: KeyboardOptions, modifier: Modifier = Modifier) {
    val words = stringResource(label)
    BasicTextField(
        text,
        modifier.fillMaxWidth().semantics { contentDescription = words },
        textStyle = Nod.type.body.copy(Nod.colors.text),
        cursorBrush = SolidColor(Nod.colors.text),
        keyboardOptions = keyboard,
        lineLimits = TextFieldLineLimits.SingleLine,
        decorator = { input ->
            Column(Modifier.heightIn(min = 64.dp), Arrangement.Center) {
                Text(words, Modifier.clearAndSetSemantics {}, Nod.colors.secondary, style = Nod.type.caption)
                input()
            }
        },
    )
}

@Composable
private fun MoreDetails(onClick: () -> Unit) = Card(Modifier.padding(top = 12.dp)) {
    MoreRow(R.drawable.ic_address_book, R.string.more_details, stringResource(R.string.more_details_text), Modifier.clickable(null, null, role = Role.Button, onClick = onClick))
}

@Composable
fun Places(places: List<Place>) = Card {
    places.forEachIndexed { i, place ->
        PlaceRow(place, Modifier) {}
        if (i < places.lastIndex) HorizontalDivider(color = Nod.colors.divider)
    }
}

@Composable
private fun PlaceRow(place: Place, modifier: Modifier, end: @Composable () -> Unit) =
    if (place.google == null) MoreRow(R.drawable.ic_phone, R.string.this_phone, stringResource(R.string.this_phone_text), modifier, end)
    else MoreRow(R.drawable.ic_google_logo, R.string.google, place.google, modifier, end)

// Picks the best place by itself, and opens the others when there are any.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SaveTo(app: App, place: Place?, onPick: (Place) -> Unit) {
    var places by remember { mutableStateOf(emptyList<Place>()) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        places = withContext(Dispatchers.IO) { app.book.places() }
        if (place == null) onPick(places.first())
    }
    // Holds the row's height until the place is known.
    if (place == null) return Box(Modifier.heightIn(min = 64.dp))
    val more = places.size > 1
    PlaceRow(place, if (more) Modifier.clickable(null, null, role = Role.Button) { choosing = true } else Modifier) {
        if (more) Icon(painterResource(R.drawable.ic_caret_right), null, Modifier.size(18.dp), Nod.colors.ring)
    }
    if (choosing) ModalBottomSheet({ choosing = false }, containerColor = Nod.colors.surface) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, bottom = 16.dp).navigationBarsPadding()) {
            Text(stringResource(R.string.save_to), Modifier.padding(bottom = 8.dp).semantics { heading() }, style = Nod.type.title)
            places.forEachIndexed { i, it ->
                val pick = {
                    onPick(it)
                    choosing = false
                }
                PlaceRow(it, Modifier.clickable(null, null, role = Role.Button, onClick = pick)) {
                    if (it == place) Icon(painterResource(R.drawable.ic_check), stringResource(R.string.chosen), Modifier.size(18.dp))
                }
                if (i < places.lastIndex) HorizontalDivider(color = Nod.colors.divider)
            }
        }
    }
}

// Runs a change once, away from the main thread. Null means it failed, and the screen stays open so nothing typed is lost.
@Composable
private fun <T : Any> rememberSaving(@StringRes failed: Int, change: () -> T?, onDone: (T) -> Unit): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    return whenAllowedToWrite {
        if (busy) return@whenAllowedToWrite
        busy = true
        scope.launch {
            val result = withContext(Dispatchers.IO) { change() }
            busy = false
            if (result == null) context.say(failed) else onDone(result)
        }
    }
}

// People who made Nod their phone app before it could change contacts may not have allowed this yet.
@Composable
fun whenAllowedToWrite(action: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val latest by rememberUpdatedState(action)
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) latest() else context.say(R.string.write_denied) }
    return { if (context.may(WRITE_CONTACTS)) action() else ask.launch(WRITE_CONTACTS) }
}

fun Context.editElsewhere(id: Long) =
    open(Intent(Intent.ACTION_EDIT, ContentUris.withAppendedId(Contacts.CONTENT_URI, id)).putExtra("finishActivityOnSaveCompleted", true), R.string.no_contacts_app)

private fun Context.addElsewhere(name: String, numbers: List<String>, place: Place?) {
    val phones = numbers.filter(String::isNotBlank).map {
        ContentValues().apply {
            put(Data.MIMETYPE, Phone.CONTENT_ITEM_TYPE)
            put(Phone.NUMBER, it)
        }
    }
    val insert = Intent(Intent.ACTION_INSERT, Contacts.CONTENT_URI).putExtra(Insert.NAME, name).putParcelableArrayListExtra(Insert.DATA, ArrayList(phones))
    place?.google?.let { insert.putExtra(Insert.EXTRA_ACCOUNT, Account(it, GoogleType)) }
    open(insert, R.string.no_contacts_app)
}
