package app.nod.setup

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import app.nod.Language
import app.nod.Prefs
import app.nod.R
import app.nod.language
import app.nod.ui.CallRow
import app.nod.ui.CheckSheet
import app.nod.ui.Mood
import app.nod.ui.Nod
import app.nod.ui.NodButton
import app.nod.ui.NodFace
import app.nod.ui.Paragraph
import app.nod.ui.Screen
import app.nod.ui.Tone
import app.nod.ui.rise
import app.nod.ui.softShadow

val PrivacyPoints = listOf(R.string.privacy_local, R.string.privacy_access, R.string.privacy_tracking, R.string.privacy_open)

@Composable
fun WelcomeScreen(prefs: Prefs, onStart: () -> Unit) {
    var privacy by rememberSaveable { mutableStateOf(false) }
    if (privacy) CheckSheet(stringResource(R.string.privacy_title), PrivacyPoints) { privacy = false }
    Screen(
        header = {
            Row(Modifier.rise(0).padding(start = 20.dp, top = 8.dp, end = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Wordmark(Modifier)
                Spacer(Modifier.weight(1f))
                LanguageButton(prefs)
            }
        },
        footer = {
            NodButton(stringResource(R.string.get_started), onStart)
            NodButton(stringResource(R.string.privacy_title), { privacy = true }, quiet = true)
        },
    ) {
        val card = RoundedCornerShape(24.dp)
        Column(
            Modifier.rise(1).padding(start = 12.dp, top = 24.dp, end = 12.dp).softShadow(card, 24.dp)
                .background(Nod.colors.surface, card).fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            CallRow(R.drawable.ic_prohibit_fill, Tone.Blocked, "+91 98201 45210", stringResource(R.string.blocked), stringResource(R.string.detail_blocked))
            HorizontalDivider(color = Nod.colors.divider)
            CallRow(R.drawable.ic_airplane_tilt_fill, Tone.Suspicious, "+44 7700 900123", stringResource(R.string.suspicious), stringResource(R.string.international_number))
            HorizontalDivider(color = Nod.colors.divider)
            CallRow(R.drawable.ic_bank_fill, Tone.Verified, "1600 123 456", stringResource(R.string.verified_line), stringResource(R.string.sample_verified))
        }
        Column(Modifier.rise(2).padding(start = 24.dp, top = 40.dp, end = 24.dp), Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.welcome_title), Modifier.semantics { heading() }, style = Nod.type.display)
            Paragraph(stringResource(R.string.welcome_text))
        }
    }
}

// Names the language it switches to, so people who read that one can find it.
@Composable
private fun LanguageButton(prefs: Prefs) {
    val activity = LocalActivity.current
    val other = if (LocalContext.current.language == Language.Tamil) Language.English else Language.Tamil
    val label = stringResource(R.string.change_language)
    Row(
        Modifier.minimumInteractiveComponentSize().background(Nod.colors.fill, CircleShape).clickable(null, null, onClickLabel = label, role = Role.Button) {
            prefs.language = other
            activity?.recreate()
        }.heightIn(min = 36.dp).padding(horizontal = 14.dp),
        Arrangement.spacedBy(6.dp),
        Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_translate), null, Modifier.size(16.dp))
        Text(stringResource(other.label), style = Nod.type.small, fontWeight = FontWeight.SemiBold)
    }
}

// A logo, not text, so its size ignores the font-size setting and the five text styles.
@Composable
private fun Wordmark(modifier: Modifier) {
    val name = stringResource(R.string.app_name)
    val letter = Nod.type.display.copy(fontSize = with(LocalDensity.current) { 48.dp.toSp() }, letterSpacing = (-.02).em, lineHeight = 1.em)
    Row(modifier.clearAndSetSemantics { contentDescription = name }, Arrangement.spacedBy(3.dp)) {
        Text("n", Modifier.alignByBaseline(), style = letter)
        // The face hangs slightly below the baseline, as in the logo.
        NodFace(Mood.Calm, 31.dp, Modifier.alignBy { it.measuredHeight }.offset(y = 5.dp))
        Text("d", Modifier.alignByBaseline(), style = letter)
    }
}
