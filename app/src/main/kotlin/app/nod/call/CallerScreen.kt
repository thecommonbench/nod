package app.nod.call

import android.text.format.DateUtils
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.nod.App
import app.nod.Page
import app.nod.R
import app.nod.home.dayName
import app.nod.phone.call
import app.nod.phone.isPhoneApp
import app.nod.phone.pastCalls
import app.nod.tag
import app.nod.ui.Card
import app.nod.ui.FastScroll
import app.nod.ui.GroupTitle
import app.nod.ui.Nod
import app.nod.ui.NodFace
import app.nod.ui.Symbol
import app.nod.ui.Tone
import app.nod.ui.TopBar
import app.nod.ui.rise
import app.nod.ui.shrinkOnPress

// Everything Nod knows about one number. The newest call decides the verdict, unless the user has tagged the number since.
// As the phone app, Nod also opens this for numbers the user dialled, which it never checked.
@Composable
fun CallerScreen(app: App, number: String, go: (Page) -> Unit, onBack: () -> Unit) = Column(Modifier.fillMaxSize().safeDrawingPadding()) {
    TopBar(onBack)
    val calls by remember(number) { app.calls.from(number) }.collectAsState(emptyList())
    val tags by app.calls.tags().collectAsState(emptyList())
    val context = LocalContext.current
    val phone = remember { context.isPhoneApp }
    val log by app.people.log.collectAsStateWithLifecycle()
    // Calls with one person can lie far back.
    LaunchedEffect(Unit) { app.people.readAll() }
    val call = calls.firstOrNull()
    if (call == null && !phone) return@Column
    val tag = tags.find { it.number == number }?.tag
    val verdict = when (tag?.blocks) {
        true -> Verdict.Blocked
        false -> Verdict.Safe
        null -> call?.verdict ?: Verdict.Unknown
    }
    val logged = remember(log) { log.orEmpty().filter { it.number == number } }
    val times = if (phone) logged.map { it.at } else calls.map { it.at }
    val scroll = rememberLazyListState()
    FastScroll(scroll, { left -> times.getOrNull(times.size + 1 - left)?.let { dayName(context, it) } }) { LazyColumn(Modifier.fillMaxSize(), scroll) {
        item {
            About(call, number, verdict, tag)
            Actions(app, number, verdict, tag, phone, go)
            if (verdict == Verdict.LikelyScam) HowItWorks(R.string.how_police, stringArrayResource(R.array.steps_police), verdict) { go(Page.Read("arrest")) }
            if (verdict == Verdict.Suspicious) HowItWorks(R.string.how_abroad, stringArrayResource(R.array.steps_abroad), verdict) { go(Page.Read("abroad")) }
            GroupTitle(stringResource(R.string.calls_from))
        }
        if (phone) pastCalls(logged) else itemsIndexed(calls, { _, it -> it.id }) { i, past ->
            val top = if (i == 0) 20.dp else 0.dp
            val bottom = if (i == calls.lastIndex) 20.dp else 0.dp
            Column(Modifier.padding(horizontal = 12.dp).background(Nod.colors.surface, RoundedCornerShape(top, top, bottom, bottom)).padding(horizontal = 16.dp)) {
                PastCall(past)
                if (i < calls.lastIndex) HorizontalDivider(color = Nod.colors.divider)
            }
        }
        item { Box(Modifier.size(24.dp)) }
    } }
}

@Composable
private fun About(call: CallRecord?, number: String, verdict: Verdict, tag: Tag?) = Column(
    Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
    Arrangement.spacedBy(8.dp),
    Alignment.CenterHorizontally,
) {
    val look = verdict.look()
    val tone = Nod.colors.tone(look.tone)
    Symbol(look.icon, look.tone, 64.dp)
    Text(displayNumber(number), Modifier.padding(top = 4.dp).semantics { heading() }, textAlign = TextAlign.Center, style = Nod.type.display)
    // The call's own wording, e.g. "You blocked this number", would be out of date once the tag is gone.
    val detail = if (call?.verdict == Verdict.Safe || call?.verdict == Verdict.Blocked) call.copy(verdict = Verdict.Unknown, firstCall = false) else call
    if (detail != null) Text(shortDetail(detail, tag), color = Nod.colors.secondary, style = Nod.type.small)
    Text(stringResource(look.name), Modifier.background(tone.tint, CircleShape).padding(horizontal = 12.dp, vertical = 4.dp), tone.text, style = Nod.type.small, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun Actions(app: App, number: String, verdict: Verdict, tag: Tag?, phone: Boolean, go: (Page) -> Unit) = Row(Modifier.padding(start = 32.dp, end = 32.dp, bottom = 20.dp)) {
    val context = LocalContext.current
    Action(R.drawable.ic_phone, R.string.notice_call_back, Nod.colors.text) { context.call(number) }
    if (phone) {
        Action(R.drawable.ic_user_plus, R.string.save, Nod.colors.text) { go(Page.NewContact(displayNumber(context, number))) }
    }
    // TRAI doesn't allow spam tags on the 140, 1600 and 1601 series.
    if (verdict == Verdict.Verified || verdict == Verdict.Promotion) return@Row
    if (tag?.blocks == true) {
        Action(R.drawable.ic_prohibit, R.string.notice_unblock, Nod.colors.text) { app.tag(number, null) }
    } else {
        Action(R.drawable.ic_prohibit, R.string.notice_block, Nod.colors.tone(Tone.Scam).text) { app.tag(number, Tag.Scam) }
    }
    if (tag?.blocks == false) {
        Action(R.drawable.ic_x, R.string.distrust, Nod.colors.text) { app.tag(number, null) }
    } else {
        Action(R.drawable.ic_check, R.string.genuine, Nod.colors.tone(Tone.Verified).text) { app.tag(number, Tag.Fine) }
    }
}

@Composable
private fun RowScope.Action(@DrawableRes icon: Int, @StringRes label: Int, ink: Color, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Column(
        Modifier.weight(1f).shrinkOnPress(source).clickable(source, null, role = Role.Button, onClick = onClick),
        Arrangement.spacedBy(6.dp),
        Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(52.dp).background(Nod.colors.surface, RoundedCornerShape(18.dp)), Alignment.Center) { Icon(painterResource(icon), null, Modifier.size(22.dp), ink) }
        Text(stringResource(label), color = ink, textAlign = TextAlign.Center, style = Nod.type.caption, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun HowItWorks(@StringRes title: Int, steps: Array<String>, verdict: Verdict, onGuide: () -> Unit) = Card(Modifier.rise(1), gap = 12.dp) {
    val look = verdict.look()
    val tone = Nod.colors.tone(look.tone)
    Row(Modifier.padding(top = 16.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        NodFace(look.mood, 24.dp)
        Text(stringResource(title), fontWeight = FontWeight.SemiBold)
    }
    steps.forEachIndexed { i, step ->
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(22.dp).background(tone.tint, CircleShape), Alignment.Center) { Text("${i + 1}", color = tone.text, style = Nod.type.caption, fontWeight = FontWeight.SemiBold) }
            Text(step, style = Nod.type.small)
        }
    }
    Box(Modifier.heightIn(min = 48.dp).clickable(null, null, role = Role.Button, onClick = onGuide), Alignment.CenterStart) {
        Text(stringResource(R.string.full_guide), style = Nod.type.small, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun PastCall(call: CallRecord) = Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
    val context = LocalContext.current
    val (icon, label) = when (call.handling) {
        Handling.Ring -> R.drawable.ic_phone_call to R.string.rang
        Handling.Mute -> R.drawable.ic_bell_slash to R.string.muted
        Handling.Block -> R.drawable.ic_prohibit to R.string.blocked
    }
    Icon(painterResource(icon), null, Modifier.size(16.dp), Nod.colors.secondary)
    Text(stringResource(label), Modifier.weight(1f), style = Nod.type.small)
    Text("${dayName(context, call.at)} ${DateUtils.formatDateTime(context, call.at, DateUtils.FORMAT_SHOW_TIME)}", color = Nod.colors.secondary, style = Nod.type.caption)
}
