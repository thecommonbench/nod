package app.nod.call

import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.nod.R
import app.nod.ui.Mood
import app.nod.ui.Nod
import app.nod.ui.NodFace
import app.nod.ui.Symbol
import app.nod.ui.Tone
import app.nod.ui.pop
import app.nod.ui.rise
import app.nod.ui.shrinkOnPress
import app.nod.ui.softShadow

@StringRes
fun Tag.inSentence() = when (this) {
    Tag.Telemarketer -> R.string.tagged_telemarketer
    Tag.LoanAgent -> R.string.tagged_loan
    Tag.Delivery -> R.string.tagged_delivery
    else -> R.string.tagged_scam
}

// Tapping outside or going back skips the question. Once tagged, it just closes.
@Composable
fun AfterCallCard(call: CallRecord, number: String, sharing: Boolean, fromNotice: Boolean, onTag: (Tag?) -> Unit, onSkip: () -> Unit, onDone: () -> Unit) {
    var picked by rememberSaveable { mutableStateOf<Tag?>(null) }
    var more by rememberSaveable { mutableStateOf(fromNotice) }
    val pick = { tag: Tag? ->
        picked = tag
        onTag(tag)
    }
    val close = { if (picked == null) onSkip() else onDone() }
    BackHandler(onBack = close)
    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { close() } }.safeDrawingPadding(), Alignment.BottomCenter) {
        val shape = RoundedCornerShape(24.dp)
        Column(
            // The empty tap handler keeps taps on the card from closing it.
            Modifier.rise(0).padding(start = 12.dp, end = 12.dp, bottom = 24.dp).softShadow(shape, 16.dp).background(Nod.colors.surface, shape)
                .pointerInput(Unit) { detectTapGestures {} }.fillMaxWidth().padding(16.dp),
            Arrangement.spacedBy(14.dp),
            Alignment.CenterHorizontally,
        ) {
            val tag = picked
            if (tag == null) {
                val time = if (fromNotice) DateUtils.formatDateTime(LocalContext.current, call.at, DateUtils.FORMAT_SHOW_TIME) else stringResource(R.string.just_now)
                Question(call, number, time, more, onMore = { more = true }, pick)
            } else {
                Result(tag, sharing, onUndo = { pick(null) }, onDone)
            }
            Text(stringResource(R.string.after_private), color = Nod.colors.secondary, textAlign = TextAlign.Center, style = Nod.type.caption)
        }
    }
}

@Composable
private fun Question(call: CallRecord, number: String, time: String, more: Boolean, onMore: () -> Unit, pick: (Tag) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Symbol(call.verdict.look().icon, call.verdict.look().tone)
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Text(stringResource(R.string.after_question), Modifier.semantics { heading() }, fontWeight = FontWeight.SemiBold)
            Text("${displayNumber(number)} · $time", color = Nod.colors.secondary, style = Nod.type.small)
        }
        NodFace(Mood.Suspicious, 32.dp)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val scam = Nod.colors.tone(Tone.Scam)
        CardButton(R.string.after_scam, scam.tint, scam.text, R.drawable.ic_prohibit) { pick(Tag.Scam) }
        CardButton(R.string.after_fine, Nod.colors.fill, Nod.colors.text, R.drawable.ic_check) { pick(Tag.Fine) }
    }
    if (more) {
        FlowRow(Modifier.pop(), Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            TagChip(R.string.tag_telemarketer) { pick(Tag.Telemarketer) }
            TagChip(R.string.tag_loan) { pick(Tag.LoanAgent) }
            TagChip(R.string.tag_delivery) { pick(Tag.Delivery) }
        }
    } else {
        Text(
            stringResource(R.string.after_more),
            Modifier.minimumInteractiveComponentSize().clickable(role = Role.Button, onClick = onMore).padding(horizontal = 8.dp, vertical = 4.dp),
            Nod.colors.secondary,
            style = Nod.type.small,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun Result(tag: Tag, sharing: Boolean, onUndo: () -> Unit, onDone: () -> Unit) {
    val safe = !tag.blocks
    Row(Modifier.pop(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        NodFace(if (safe) Mood.Calm else Mood.Happy, 44.dp)
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Text(stringResource(if (safe) R.string.after_safe else R.string.after_blocked), fontWeight = FontWeight.SemiBold)
            val detail = if (safe) stringResource(R.string.after_safe_text) else stringResource(if (sharing) R.string.after_tagged_shared else R.string.after_tagged, stringResource(tag.inSentence()))
            Text(detail, color = Nod.colors.secondary, style = Nod.type.small)
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CardButton(R.string.undo, Nod.colors.fill, Nod.colors.text, onClick = onUndo)
        CardButton(R.string.done, Nod.colors.raised, Nod.colors.onRaised, onClick = onDone)
    }
}

@Composable
private fun RowScope.CardButton(@StringRes label: Int, fill: Color, ink: Color, icon: Int? = null, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Row(
        Modifier.weight(1f).shrinkOnPress(source).heightIn(min = if (icon == null) 48.dp else 52.dp).background(fill, RoundedCornerShape(16.dp))
            .clickable(source, null, role = Role.Button, onClick = onClick).padding(8.dp),
        Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(painterResource(icon), null, Modifier.size(20.dp), ink)
        Text(stringResource(label), color = ink, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun TagChip(@StringRes label: Int, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Text(
        stringResource(label),
        Modifier.minimumInteractiveComponentSize().shrinkOnPress(source).border(1.dp, Nod.colors.divider, CircleShape)
            .clickable(source, null, role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
        style = Nod.type.small,
        fontWeight = FontWeight.SemiBold,
    )
}
