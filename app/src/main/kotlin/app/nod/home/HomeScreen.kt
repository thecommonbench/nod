package app.nod.home

import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.nod.R
import app.nod.call.CallRecord
import app.nod.call.CallStore
import app.nod.call.Verdict
import app.nod.call.displayNumber
import app.nod.call.look
import app.nod.ui.CallRow
import app.nod.ui.Mood
import app.nod.ui.Nod
import app.nod.ui.NodFace
import app.nod.ui.Paragraph
import app.nod.ui.Tone

// Milestone 4 adds the summary card, filters and day groups.
@Composable
fun HomeScreen(store: CallStore) {
    val calls by store.all().collectAsState(null)
    Column(Modifier.fillMaxSize().background(Nod.colors.background).safeDrawingPadding()) {
        Header()
        // Null means still loading; showing the empty message then would flash it on every open.
        calls?.let { if (it.isEmpty()) NoCalls() else CallList(it) }
    }
}

@Composable
private fun Header() = Row(
    Modifier.heightIn(min = 64.dp).padding(start = 20.dp, top = 8.dp, end = 12.dp),
    Arrangement.spacedBy(10.dp),
    Alignment.CenterVertically,
) {
    NodFace(Mood.Calm, 40.dp)
    Column {
        Text(stringResource(R.string.app_name), style = Nod.type.title)
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
            val on = Nod.colors.tone(Tone.Verified)
            Box(Modifier.border(3.dp, on.tint, CircleShape).padding(3.dp).size(7.dp).background(on.icon, CircleShape))
            Text(stringResource(R.string.protection_on), color = Nod.colors.secondary, style = Nod.type.caption)
        }
    }
}

@Composable
private fun NoCalls() = Column(Modifier.fillMaxSize().padding(24.dp), Arrangement.spacedBy(8.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
    Text(stringResource(R.string.no_calls_title), fontWeight = FontWeight.SemiBold)
    Paragraph(stringResource(R.string.no_calls_text), align = TextAlign.Center)
}

@Composable
private fun CallList(calls: List<CallRecord>) {
    val context = LocalContext.current
    LazyColumn(Modifier.padding(horizontal = 12.dp, vertical = 8.dp).clip(RoundedCornerShape(20.dp)).background(Nod.colors.surface)) {
        items(calls, CallRecord::id) { call ->
            val look = call.verdict.look()
            val time = DateUtils.getRelativeTimeSpanString(context, call.at).toString()
            Box(Modifier.padding(horizontal = 12.dp)) {
                CallRow(look.icon, look.tone, displayNumber(call.number), stringResource(look.name), detail(call), time)
            }
        }
    }
}

// Shorter than the call card's wording, so a row stays on one line.
@Composable
private fun detail(call: CallRecord) = when (call.verdict) {
    Verdict.LikelyScam -> stringResource(R.string.detail_reported)
    Verdict.Suspicious -> stringResource(R.string.international_number)
    Verdict.Verified -> stringResource(R.string.detail_verified, call.number.orEmpty().take(4))
    Verdict.Promotion -> stringResource(R.string.detail_promotion)
    Verdict.Urgent -> stringResource(R.string.card_urgent)
    Verdict.Safe -> stringResource(R.string.detail_safe)
    Verdict.Blocked -> stringResource(R.string.detail_blocked)
    Verdict.Unknown -> stringResource(if (call.firstCall) R.string.short_first_call else R.string.short_called_before)
}
