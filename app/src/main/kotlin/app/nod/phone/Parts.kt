package app.nod.phone

import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.nod.R
import app.nod.ui.Field
import app.nod.ui.Nod
import app.nod.ui.NodButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// The contact's photo, or the first letter of the name.
@Composable
fun Avatar(name: String, contact: Contact?, size: Dp) {
    val colors = avatarColors(name, Nod.colors.dark)
    Box(Modifier.size(size).clip(CircleShape).background(colors.tint).clearAndSetSemantics {}, Alignment.Center) {
        val photo = photo(contact, small = size < 64.dp)
        if (photo != null) {
            Image(photo, null, Modifier.size(size), contentScale = ContentScale.Crop)
        } else {
            Text(initial(name), color = colors.text, style = if (size < 64.dp) Nod.type.body else Nod.type.display, fontWeight = FontWeight.SemiBold)
        }
    }
}

// Small photos stay ready for scrolling back. The full photo's address changes with the photo, so it makes the key.
private val thumbs = LruCache<Uri, ImageBitmap>(150)

@Composable
private fun photo(contact: Contact?, small: Boolean): ImageBitmap? {
    val resolver = LocalContext.current.contentResolver
    val key = contact?.photo
    val source = if (small) contact?.thumb ?: key else key
    val photo by key(key) {
        produceState(key?.takeIf { small }?.let(thumbs::get)) {
            if (value != null || key == null || source == null) return@produceState
            value = withContext(Dispatchers.IO) { runCatching { resolver.openInputStream(source).use(BitmapFactory::decodeStream)?.asImageBitmap() }.getOrNull() }
            value?.let { if (small) thumbs.put(key, it) }
        }
    }
    return photo
}

// One person or number in a list. Tapping the row opens it; the button at the end calls.
@Composable
fun PhoneRow(title: AnnotatedString, line: AnnotatedString?, onCall: (() -> Unit)?, modifier: Modifier = Modifier, picture: @Composable () -> Unit) = Row(
    modifier.heightIn(min = 64.dp).padding(vertical = 8.dp),
    Arrangement.spacedBy(12.dp),
    Alignment.CenterVertically,
) {
    picture()
    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
        Text(title, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (line != null) Text(line, color = Nod.colors.secondary, style = Nod.type.small)
    }
    if (onCall != null) SmallButton(R.drawable.ic_phone, stringResource(R.string.call_name, title.text), onCall)
}

// Every row has one, and Material's own button costs several times more to build.
@Composable
fun SmallButton(@DrawableRes icon: Int, label: String, onClick: () -> Unit) =
    Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick), Alignment.Center) { Icon(painterResource(icon), label, Modifier.size(22.dp)) }

@Composable
fun SearchField(query: TextFieldState) = Row(
    Modifier.padding(horizontal = 12.dp, vertical = 8.dp).background(Nod.colors.surface, RoundedCornerShape(20.dp)).heightIn(min = 52.dp).padding(start = 16.dp, end = 2.dp),
    Arrangement.spacedBy(12.dp),
    Alignment.CenterVertically,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    BackHandler(query.text.isNotEmpty()) { query.clearText() }
    Icon(painterResource(R.drawable.ic_magnifying_glass), null, Modifier.size(20.dp), Nod.colors.secondary)
    Field(query, R.string.contacts_hint, Modifier.weight(1f)) { keyboard?.hide() }
    if (query.text.isNotEmpty()) SmallButton(R.drawable.ic_x, stringResource(R.string.clear)) { query.clearText() }
}

// What was searched for stays dark while the rest of the title steps back.
@Composable
fun marked(title: String, typed: String): AnnotatedString {
    val found = matchIn(title, typed) ?: return AnnotatedString(title)
    return buildAnnotatedString {
        withStyle(SpanStyle(Nod.colors.secondary)) { append(title) }
        addStyle(SpanStyle(Nod.colors.text, fontWeight = FontWeight.Bold), found.first, found.last + 1)
    }
}

// Shown when the user is using Nod as the phone app but has taken contacts or calls away again.
@Composable
fun NeedsAccess(@StringRes text: Int, onOpen: () -> Unit) = Column(Modifier.fillMaxWidth().padding(24.dp), Arrangement.spacedBy(16.dp)) {
    Text(stringResource(text), Modifier.fillMaxWidth(), Nod.colors.secondary, textAlign = TextAlign.Center)
    NodButton(stringResource(R.string.open_settings), onOpen)
}

private val Letters = mapOf('2' to "ABC", '3' to "DEF", '4' to "GHI", '5' to "JKL", '6' to "MNO", '7' to "PQRS", '8' to "TUV", '9' to "WXYZ", '0' to "+")

@Composable
fun Dialpad(modifier: Modifier = Modifier, international: Boolean = true, fill: Color = Nod.colors.surface, onKey: (Char) -> Unit) = Column(modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
    listOf("123", "456", "789", "*0#").forEach { row ->
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) { row.forEach { Key(it, international, fill, onKey) } }
    }
}

// Holding 0 types +, as on every phone.
@Composable
private fun RowScope.Key(key: Char, international: Boolean, fill: Color, onKey: (Char) -> Unit) {
    val touch = LocalHapticFeedback.current
    val press = { pressed: Char ->
        touch.performHapticFeedback(HapticFeedbackType.KeyboardTap)
        onKey(pressed)
    }
    Column(
        Modifier.weight(1f).heightIn(min = 60.dp).clip(CircleShape).background(fill)
            .combinedClickable(role = Role.Button, onLongClick = if (key == '0' && international) ({ press('+') }) else null) { press(key) },
        Arrangement.Center,
        Alignment.CenterHorizontally,
    ) {
        Text(key.toString(), style = Nod.type.title)
        if (key != '0' || international) Letters[key]?.let { Text(it, Modifier.clearAndSetSemantics {}, Nod.colors.secondary, style = Nod.type.caption) }
    }
}
