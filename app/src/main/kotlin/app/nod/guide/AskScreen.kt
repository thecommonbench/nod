package app.nod.guide

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import app.nod.Page
import app.nod.R
import app.nod.language
import app.nod.sync.Content
import app.nod.sync.Guide
import app.nod.sync.GuideTone
import app.nod.ui.Card
import app.nod.ui.Field
import app.nod.ui.GroupTitle
import app.nod.ui.Mood
import app.nod.ui.Nod
import app.nod.ui.NodFace
import app.nod.ui.Paragraph
import app.nod.ui.PillButton
import app.nod.ui.Tone
import app.nod.ui.TopBar
import app.nod.ui.pop
import app.nod.ui.rise

// Opens the dialler with the number filled in; the user still has to press call.
fun Context.dial(number: String) = startActivity(Intent(Intent.ACTION_DIAL, "tel:$number".toUri()))

@Composable
fun AskScreen(content: Content, go: (Page) -> Unit, onBack: () -> Unit) {
    val said = rememberTextFieldState()
    // The answer belongs to the question that was asked, so editing the text takes it away.
    var asked by rememberSaveable { mutableStateOf("") }
    val checked = asked.isNotBlank() && said.text.toString() == asked
    val focus = LocalFocusManager.current
    val check = { text: String ->
        said.setTextAndPlaceCursorAtEnd(text)
        asked = text
        focus.clearFocus()
    }
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        TopBar(onBack)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            Column(Modifier.padding(start = 24.dp, end = 24.dp, bottom = 16.dp), Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.ask_title), Modifier.semantics { heading() }, style = Nod.type.display)
                Paragraph(stringResource(R.string.ask_text))
            }
            val box = RoundedCornerShape(20.dp)
            Row(
                Modifier.padding(horizontal = 12.dp).background(Nod.colors.surface, box).border(1.dp, Nod.colors.off, box).heightIn(min = 56.dp).padding(start = 16.dp, end = 4.dp),
                Arrangement.spacedBy(10.dp),
                Alignment.CenterVertically,
            ) {
                NodFace(Mood.Suspicious, 28.dp)
                Field(said, R.string.ask_hint, Modifier.weight(1f).padding(vertical = 12.dp)) { check(said.text.toString()) }
                if (checked) {
                    IconButton({ check("") }, Modifier.size(48.dp)) { Icon(painterResource(R.drawable.ic_x), stringResource(R.string.clear), Modifier.size(16.dp)) }
                } else {
                    Box(Modifier.size(48.dp).clickable(null, null, role = Role.Button) { check(said.text.toString()) }.padding(2.dp).background(Nod.colors.raised, RoundedCornerShape(14.dp)), Alignment.Center) {
                        Icon(painterResource(R.drawable.ic_arrow_right), stringResource(R.string.ask_check), Modifier.size(20.dp), Nod.colors.onRaised)
                    }
                }
            }
            if (checked) Answer(content.matching(asked), go) else FlowRow(Modifier.padding(start = 12.dp, top = 8.dp, end = 12.dp), Arrangement.spacedBy(8.dp)) {
                listOf(R.string.ask_otp, R.string.ask_abroad).forEach { Suggestion(stringResource(it), check) }
            }
            GroupTitle(stringResource(R.string.ask_list))
            Card(Modifier.rise(1)) {
                content.guides.forEachIndexed { i, guide ->
                    if (i > 0) HorizontalDivider(color = Nod.colors.divider)
                    GuideRow(guide) { go(Page.Read(guide.id)) }
                }
            }
        }
    }
}

@Composable
private fun Suggestion(text: String, onPick: (String) -> Unit) = Row(
    Modifier.minimumInteractiveComponentSize().background(Nod.colors.surface, CircleShape).border(1.dp, Nod.colors.off, CircleShape)
        .clickable(null, null, role = Role.Button) { onPick(text) }.heightIn(min = 40.dp).padding(horizontal = 14.dp),
    Arrangement.spacedBy(6.dp),
    Alignment.CenterVertically,
) {
    Icon(painterResource(R.drawable.ic_magnifying_glass), null, Modifier.size(14.dp), Nod.colors.secondary)
    Text(text, style = Nod.type.small)
}

@Composable
private fun Answer(guide: Guide?, go: (Page) -> Unit) {
    val context = LocalContext.current
    val text = guide?.text(context.language.code)
    Column(
        Modifier.pop().padding(start = 12.dp, top = 12.dp, end = 12.dp).background(Nod.colors.surface, RoundedCornerShape(20.dp)).fillMaxWidth().padding(18.dp).semantics { liveRegion = LiveRegionMode.Polite },
        Arrangement.spacedBy(12.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            NodFace(if (guide == null) Mood.Suspicious else Mood.OnGuard, 40.dp)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(text?.verdict ?: stringResource(R.string.ask_unsure), color = guide?.let { Nod.colors.tone(if (it.tone == GuideTone.Scam) Tone.Scam else Tone.Suspicious).text } ?: Nod.colors.text, style = Nod.type.title)
                if (text != null) Text(stringResource(R.string.ask_matches, text.who), color = Nod.colors.secondary, style = Nod.type.caption)
            }
        }
        Text(text?.why ?: stringResource(R.string.ask_unsure_text))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (guide != null) PillButton(stringResource(R.string.ask_learn), { go(Page.Read(guide.id)) }, Modifier.weight(1f))
            PillButton(stringResource(R.string.ask_lost), { context.dial("1930") }, Modifier.weight(1f), strong = false)
        }
    }
}

@Composable
private fun GuideRow(guide: Guide, onOpen: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(null, null, role = Role.Button, onClick = onOpen).padding(vertical = 14.dp),
    Arrangement.spacedBy(12.dp),
    Alignment.CenterVertically,
) {
    val text = guide.text(LocalContext.current.language.code)
    Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
        Text(text.phrase, fontWeight = FontWeight.SemiBold)
        Text(text.who, color = Nod.colors.secondary, style = Nod.type.small)
    }
    Icon(painterResource(R.drawable.ic_caret_right), null, Modifier.size(18.dp), Nod.colors.ring)
}
