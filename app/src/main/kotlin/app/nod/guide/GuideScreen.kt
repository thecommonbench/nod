package app.nod.guide

import android.content.Context
import android.content.Intent
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import app.nod.R
import app.nod.language
import app.nod.sync.Guide
import app.nod.sync.GuideText
import app.nod.ui.Card
import app.nod.ui.Nod
import app.nod.ui.Paragraph
import app.nod.ui.PillButton
import app.nod.ui.Screen
import app.nod.ui.TopBar
import app.nod.ui.rise

@Composable
fun GuideScreen(guide: Guide, onBack: () -> Unit) {
    val context = LocalContext.current
    val text = guide.text(context.language.code)
    val share = { context.share(text) }
    Screen(
        header = {
            TopBar(onBack) { IconButton(share, Modifier.size(48.dp)) { Icon(painterResource(R.drawable.ic_share_network), stringResource(R.string.guide_share), Modifier.size(22.dp)) } }
        },
        footer = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton(stringResource(R.string.guide_send), share, Modifier.weight(1f), strong = false, R.drawable.ic_share_network)
                PillButton(stringResource(R.string.guide_call), { context.dial("1930") }, Modifier.weight(1f), icon = R.drawable.ic_phone)
            }
        },
    ) {
        Column(Modifier.padding(start = 24.dp, end = 24.dp, bottom = 20.dp), Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.guide_label), color = Nod.colors.secondary, style = Nod.type.caption, fontWeight = FontWeight.SemiBold)
            Text(text.phrase, Modifier.semantics { heading() }, style = Nod.type.display)
            Paragraph(text.summary)
        }
        Card(Modifier.rise(1), gap = 14.dp) {
            Text(stringResource(R.string.guide_short).uppercase(), Modifier.padding(top = 18.dp), Nod.colors.secondary, style = Nod.type.caption.copy(letterSpacing = .04.em), fontWeight = FontWeight.Bold)
            Point(R.drawable.ic_x, text.never)
            Point(R.drawable.ic_warning, text.giveaway)
            Point(R.drawable.ic_check, text.act, Modifier.padding(bottom = 18.dp))
        }
        var open by rememberSaveable { mutableIntStateOf(0) }
        Card(Modifier.rise(2).padding(top = 12.dp)) {
            listOf(R.string.guide_story to text.story, R.string.guide_flags to text.flags, R.string.guide_paid to stringResource(R.string.guide_paid_text)).forEachIndexed { i, (title, body) ->
                if (i > 0) HorizontalDivider(color = Nod.colors.divider)
                Section(stringResource(title), body, open == i) { open = if (open == i) -1 else i }
            }
        }
    }
}

@Composable
private fun Point(@DrawableRes icon: Int, text: String, modifier: Modifier = Modifier) = Row(modifier, Arrangement.spacedBy(12.dp)) {
    Icon(painterResource(icon), null, Modifier.padding(top = 1.dp).size(20.dp))
    Text(text)
}

@Composable
private fun Section(title: String, body: String, open: Boolean, onToggle: () -> Unit) = Column {
    val turn by animateFloatAsState(if (open) 90f else 0f)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(null, null, role = Role.Button, onClick = onToggle),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        Text(title, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
        Icon(painterResource(R.drawable.ic_caret_right), null, Modifier.size(18.dp).rotate(turn), Nod.colors.ring)
    }
    AnimatedVisibility(open) { Text(body, Modifier.padding(bottom = 16.dp), Nod.colors.secondary, style = Nod.type.small.copy(lineHeight = 1.55.em)) }
}

private fun Context.share(text: GuideText) {
    val message = listOf(text.phrase, text.summary, text.never, text.giveaway, text.act, getString(R.string.guide_paid) + ": " + getString(R.string.guide_paid_text)).joinToString("\n\n")
    startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, message), null))
}
