package app.nod.phone

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.nod.App
import app.nod.R
import app.nod.settings.MoreRow
import app.nod.ui.Card
import app.nod.ui.Nod
import app.nod.ui.NodButton
import app.nod.ui.Paragraph
import app.nod.ui.PillButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Android syncs Google contacts, so Nod only opens its sign-in. Nod itself saves the people on a SIM or in a file.
@Composable
fun ContactSources(app: App) {
    val context = LocalContext.current
    val google by app.people.google.collectAsStateWithLifecycle()
    var simAdded by rememberSaveable { mutableIntStateOf(0) }
    var fileAdded by rememberSaveable { mutableIntStateOf(0) }
    var bringing by remember { mutableStateOf(false) }
    val sim by produceState<Found?>(null) { value = withContext(Dispatchers.IO) { app.found(app.book.onSim(), R.plurals.bring_sim) } }
    val pickFile = rememberFilePicker(app) { fileAdded = it }
    val googleModifier = Modifier.clickable(null, null, role = Role.Button) { app.openGoogle(context, google) }
    if (google == Google.Contacts) {
        MoreRow(R.drawable.ic_google_logo, R.string.google_contacts, stringResource(R.string.google_here), googleModifier) { Done() }
    } else {
        MoreRow(R.drawable.ic_google_logo, R.string.google_contacts, stringResource(R.string.google_text), googleModifier)
    }
    HorizontalDivider(color = Nod.colors.divider)
    sim?.takeIf { it.total > 0 }?.let { found ->
        val line = when {
            simAdded > 0 -> pluralStringResource(R.plurals.contacts_added, simAdded, simAdded)
            found.new.isEmpty() -> stringResource(R.string.google_here)
            else -> pluralStringResource(R.plurals.contacts_count, found.total, found.total)
        }
        if (simAdded > 0 || found.new.isEmpty()) {
            MoreRow(R.drawable.ic_sim_card, R.string.sim_card, line, Modifier) { Done() }
        } else {
            MoreRow(R.drawable.ic_sim_card, R.string.sim_card, line, Modifier.clickable(null, null, role = Role.Button) { bringing = true })
        }
        HorizontalDivider(color = Nod.colors.divider)
        if (bringing) ImportSheet(app, found, { bringing = false }) { simAdded = it }
    }
    val fileModifier = Modifier.clickable(null, null, role = Role.Button, onClick = pickFile)
    if (fileAdded > 0) {
        MoreRow(R.drawable.ic_file_arrow_down, R.string.contacts_file, pluralStringResource(R.plurals.contacts_added, fileAdded, fileAdded), fileModifier) { Done() }
    } else {
        MoreRow(R.drawable.ic_file_arrow_down, R.string.contacts_file, stringResource(R.string.file_text), fileModifier)
    }
}

@Composable
private fun Done() = Icon(painterResource(R.drawable.ic_check), null, Modifier.size(18.dp), Nod.colors.secondary)

// What a SIM or a file holds, and who in it isn't saved yet.
private class Found(@PluralsRes val title: Int, val total: Int, val new: List<NewContact>)

private fun App.found(people: List<NewContact>, @PluralsRes title: Int) = Found(title, people.size, people.unsaved(this.people.readContacts()))

@Composable
fun NoContacts(app: App) = Column(Modifier.verticalScroll(rememberScrollState()).padding(top = 64.dp, bottom = KeypadSpace), horizontalAlignment = Alignment.CenterHorizontally) {
    Box(Modifier.size(64.dp).background(Nod.colors.surface, CircleShape), Alignment.Center) {
        Icon(painterResource(R.drawable.ic_address_book), null, Modifier.size(28.dp))
    }
    Text(stringResource(R.string.bring_title), Modifier.padding(start = 24.dp, top = 16.dp, end = 24.dp, bottom = 4.dp).semantics { heading() }, textAlign = TextAlign.Center, style = Nod.type.title)
    Paragraph(stringResource(R.string.bring_text), Modifier.padding(start = 32.dp, end = 32.dp, bottom = 24.dp), TextAlign.Center)
    Card { ContactSources(app) }
    NeverUploaded()
}

@Composable
fun BringCard(app: App) = Card(Modifier.padding(bottom = 12.dp)) {
    val context = LocalContext.current
    val google by app.people.google.collectAsStateWithLifecycle()
    Row {
        Column(Modifier.weight(1f).padding(top = 16.dp, bottom = 12.dp), Arrangement.spacedBy(2.dp)) {
            Text(stringResource(R.string.bring_card), fontWeight = FontWeight.SemiBold)
            Text(stringResource(R.string.bring_card_text), color = Nod.colors.secondary, style = Nod.type.small)
        }
        IconButton({
            app.prefs.offerUpTo = -1
            context.say(R.string.bring_later)
        }, Modifier.padding(top = 4.dp).size(48.dp)) {
            Icon(painterResource(R.drawable.ic_x), stringResource(R.string.close), Modifier.size(18.dp), Nod.colors.secondary)
        }
    }
    Row(Modifier.padding(bottom = 16.dp), Arrangement.spacedBy(8.dp)) {
        PillButton(stringResource(R.string.google), { app.openGoogle(context, google) }, Modifier.weight(1f), strong = false, icon = R.drawable.ic_google_logo)
        PillButton(stringResource(R.string.contacts_file), rememberFilePicker(app), Modifier.weight(1f), strong = false, icon = R.drawable.ic_file_arrow_down)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BringSheet(app: App, onClose: () -> Unit) = ModalBottomSheet(
    onClose,
    sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded)),
    containerColor = Nod.colors.surface,
) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).navigationBarsPadding()) {
        Text(stringResource(R.string.bring_title), Modifier.padding(bottom = 8.dp).semantics { heading() }, style = Nod.type.title)
        ContactSources(app)
        NeverUploaded()
    }
}

@Composable
private fun NeverUploaded() =
    Text(stringResource(R.string.contacts_private), Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp), Nod.colors.secondary, textAlign = TextAlign.Center, style = Nod.type.caption)

@Composable
private fun rememberFilePicker(app: App, onAdded: (Int) -> Unit = {}): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var found by remember { mutableStateOf<Found?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { file ->
        if (file == null) return@rememberLauncherForActivityResult
        scope.launch {
            val people = withContext(Dispatchers.IO) {
                // The file may be on a drive that can't be reached.
                runCatching { app.found(readVcards(context.contentResolver.openInputStream(file)!!.use { it.reader().readText() }), R.plurals.bring_file) }.getOrNull()
            }
            when {
                people == null || people.total == 0 -> context.say(R.string.file_failed)
                people.new.isEmpty() -> context.say(R.string.file_known)
                else -> found = people
            }
        }
    }
    found?.let { ImportSheet(app, it, { found = null }, onAdded) }
    return { picker.launch(arrayOf("text/x-vcard", "text/vcard", "text/directory")) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ImportSheet(app: App, found: Found, onClose: () -> Unit, onAdded: (Int) -> Unit) = ModalBottomSheet(
    onClose,
    sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded)),
    containerColor = Nod.colors.surface,
) {
    val context = LocalContext.current
    var place by rememberSaveable { mutableStateOf<Place?>(null) }
    var busy by remember { mutableStateOf(false) }
    val bring = whenAllowedToWrite {
        val to = place
        if (to == null || busy) return@whenAllowedToWrite
        busy = true
        app.offerUntilMoreArrive()
        // Closing the sheet doesn't stop this halfway.
        app.scope.launch {
            val added = withContext(Dispatchers.IO) { app.book.add(found.new, to) }.size
            if (added < found.new.size) context.say(R.string.import_failed)
            onAdded(added)
            onClose()
        }
    }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, bottom = 16.dp).navigationBarsPadding()) {
        Text(pluralStringResource(found.title, found.new.size, found.new.size), Modifier.padding(bottom = 4.dp).semantics { heading() }, style = Nod.type.title)
        val known = found.total - found.new.size
        val lines = listOfNotNull(
            if (known > 0) pluralStringResource(R.plurals.import_known, known, known) else null,
            if (found.title == R.plurals.bring_sim) stringResource(R.string.sim_kept) else null,
        )
        if (lines.isNotEmpty()) Paragraph(lines.joinToString(" "))
        Text(stringResource(R.string.save_to), Modifier.padding(top = 16.dp), Nod.colors.secondary, style = Nod.type.caption, fontWeight = FontWeight.SemiBold)
        SaveTo(app, place) { place = it }
        Column(Modifier.padding(top = 12.dp), Arrangement.spacedBy(4.dp)) {
            NodButton(stringResource(if (busy) R.string.bringing else R.string.bring_them), bring)
            NodButton(stringResource(R.string.not_now), onClose, quiet = true)
        }
    }
}

// Google doesn't say whether anyone was added, so a longer list is the sign that it worked.
private fun App.offerUntilMoreArrive() {
    prefs.offerUpTo = minOf(prefs.offerUpTo, people.contacts.value.orEmpty().size)
}

private fun App.openGoogle(context: Context, google: Google?) {
    val signIn = Intent(Settings.ACTION_ADD_ACCOUNT).putExtra(Settings.EXTRA_ACCOUNT_TYPES, arrayOf("com.google"))
    if (context.open(if (google == Google.Absent) signIn else Intent(Settings.ACTION_SYNC_SETTINGS), R.string.google_failed)) offerUntilMoreArrive()
}

fun Context.open(intent: Intent, @StringRes failed: Int) = try {
    startActivity(intent)
    true
} catch (_: ActivityNotFoundException) {
    say(failed)
    false
}

fun Context.say(@StringRes text: Int) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()
