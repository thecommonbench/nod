package app.nod.phone

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.nod.R
import app.nod.ui.Nod
import app.nod.ui.NodButton
import app.nod.ui.Tone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// The contact's photo, or the first letter of the name.
@Composable
fun Avatar(contact: Contact, size: Dp) = Box(Modifier.size(size).clip(CircleShape).background(Nod.colors.tone(Tone.Blocked).tint).clearAndSetSemantics {}, Alignment.Center) {
    val photo = photo(contact.photo)
    if (photo != null) {
        Image(photo, null, Modifier.size(size), contentScale = ContentScale.Crop)
    } else {
        val letter = contact.name.firstOrNull { it.isLetter() }?.uppercase() ?: "#"
        Text(letter, color = Nod.colors.tone(Tone.Blocked).text, style = if (size < 64.dp) Nod.type.body else Nod.type.display, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun photo(uri: Uri?): ImageBitmap? {
    val resolver = LocalContext.current.contentResolver
    val photo by produceState<ImageBitmap?>(null, uri) {
        value = uri?.let { withContext(Dispatchers.IO) { runCatching { resolver.openInputStream(it).use(BitmapFactory::decodeStream)?.asImageBitmap() }.getOrNull() } }
    }
    return photo
}

// One person or number in a list. Tapping the row opens it; the button at the end calls.
@Composable
fun PhoneRow(title: String, line: AnnotatedString?, onCall: (() -> Unit)?, modifier: Modifier = Modifier, picture: @Composable () -> Unit) = Row(
    modifier.heightIn(min = 64.dp).padding(vertical = 8.dp),
    Arrangement.spacedBy(12.dp),
    Alignment.CenterVertically,
) {
    picture()
    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
        Text(title, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (line != null) Text(line, color = Nod.colors.secondary, style = Nod.type.small)
    }
    if (onCall != null) SmallButton(R.drawable.ic_phone, stringResource(R.string.call_name, title), onCall)
}

@Composable
fun SmallButton(@DrawableRes icon: Int, label: String, onClick: () -> Unit) =
    IconButton(onClick, Modifier.size(48.dp)) { Icon(painterResource(icon), label, Modifier.size(22.dp)) }

// Shown when the user is using Nod as the phone app but has taken contacts or calls away again.
@Composable
fun NeedsAccess(@StringRes text: Int, onOpen: () -> Unit) = Column(Modifier.fillMaxWidth().padding(24.dp), Arrangement.spacedBy(16.dp)) {
    Text(stringResource(text), Modifier.fillMaxWidth(), Nod.colors.secondary, textAlign = TextAlign.Center)
    NodButton(stringResource(R.string.open_settings), onOpen)
}

private val Letters = mapOf('2' to "ABC", '3' to "DEF", '4' to "GHI", '5' to "JKL", '6' to "MNO", '7' to "PQRS", '8' to "TUV", '9' to "WXYZ", '0' to "+")

@Composable
fun Dialpad(modifier: Modifier = Modifier, international: Boolean = true, onKey: (Char) -> Unit) = Column(modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
    listOf("123", "456", "789", "*0#").forEach { row ->
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) { row.forEach { Key(it, international, onKey) } }
    }
}

// Holding 0 types +, as on every phone.
@Composable
private fun RowScope.Key(key: Char, international: Boolean, onKey: (Char) -> Unit) {
    val touch = LocalHapticFeedback.current
    val press = { pressed: Char ->
        touch.performHapticFeedback(HapticFeedbackType.KeyboardTap)
        onKey(pressed)
    }
    Column(
        Modifier.weight(1f).heightIn(min = 60.dp).clip(CircleShape).background(Nod.colors.surface)
            .combinedClickable(role = Role.Button, onLongClick = if (key == '0' && international) ({ press('+') }) else null) { press(key) },
        Arrangement.Center,
        Alignment.CenterHorizontally,
    ) {
        Text(key.toString(), style = Nod.type.title)
        if (key != '0' || international) Letters[key]?.let { Text(it, Modifier.clearAndSetSemantics {}, Nod.colors.secondary, style = Nod.type.caption) }
    }
}
