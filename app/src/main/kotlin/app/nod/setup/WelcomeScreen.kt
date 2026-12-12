package app.nod.setup

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import app.nod.R
import app.nod.ui.CallRow
import app.nod.ui.Mood
import app.nod.ui.Nod
import app.nod.ui.NodButton
import app.nod.ui.NodFace
import app.nod.ui.Paragraph
import app.nod.ui.Screen
import app.nod.ui.Tone
import app.nod.ui.rise
import app.nod.ui.softShadow

@Composable
fun WelcomeScreen(onStart: () -> Unit) {
    var privacy by rememberSaveable { mutableStateOf(false) }
    if (privacy) PrivacySheet { privacy = false }
    Screen(
        header = { Wordmark(Modifier.rise(0).padding(start = 20.dp, top = 8.dp)) },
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
            CallRow(R.drawable.ic_police_car_fill, Tone.Scam, "+91 98201 45210", stringResource(R.string.likely_scam), stringResource(R.string.sample_fake_police))
            HorizontalDivider(color = Nod.colors.divider)
            CallRow(R.drawable.ic_airplane_tilt_fill, Tone.Suspicious, "+44 7700 900123", stringResource(R.string.suspicious), stringResource(R.string.international_number))
            HorizontalDivider(color = Nod.colors.divider)
            CallRow(R.drawable.ic_bank_fill, Tone.Verified, "1600 123 456", stringResource(R.string.verified_line), stringResource(R.string.sample_bank))
        }
        Column(Modifier.rise(2).padding(start = 24.dp, top = 40.dp, end = 24.dp), Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.welcome_title), Modifier.semantics { heading() }, style = Nod.type.display)
            Paragraph(stringResource(R.string.welcome_text))
        }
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PrivacySheet(onClose: () -> Unit) = ModalBottomSheet(onClose, containerColor = Nod.colors.surface) {
    Column(Modifier.padding(start = 24.dp, end = 24.dp, bottom = 24.dp).navigationBarsPadding(), Arrangement.spacedBy(16.dp)) {
        Text(stringResource(R.string.privacy_title), Modifier.semantics { heading() }, style = Nod.type.title)
        listOf(R.string.privacy_local, R.string.privacy_access, R.string.privacy_tracking, R.string.privacy_open).forEach {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_check_bold), null, Modifier.size(16.dp))
                Text(stringResource(it))
            }
        }
    }
}
