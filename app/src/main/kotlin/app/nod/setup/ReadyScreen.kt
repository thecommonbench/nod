package app.nod.setup

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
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
fun ReadyScreen(onDone: () -> Unit) = Screen(
    footer = { NodButton(stringResource(R.string.done), onDone) },
    arrangement = Arrangement.Center,
) {
    Column(Modifier.rise(0).fillMaxWidth().padding(24.dp), Arrangement.spacedBy(24.dp), Alignment.CenterHorizontally) {
        NodFace(Mood.Happy, 96.dp)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(R.string.ready_title), Modifier.semantics { heading() }, textAlign = TextAlign.Center, style = Nod.type.display)
            Paragraph(stringResource(R.string.ready_text), align = TextAlign.Center)
        }
        val card = RoundedCornerShape(20.dp)
        Box(Modifier.softShadow(card, 16.dp).background(Nod.colors.surface, card).fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
            CallRow(R.drawable.ic_airplane_tilt_fill, Tone.Suspicious, "+44 7700 900123", stringResource(R.string.suspicious), stringResource(R.string.international_number))
        }
    }
}
