package app.nod.call

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import app.nod.R
import app.nod.ui.Nod
import app.nod.ui.NodFace
import app.nod.ui.Settle
import app.nod.ui.Tone
import app.nod.ui.softShadow

@Composable
fun CallCard(call: CallRecord, large: Boolean, onHow: (() -> Unit)?) {
    val verdict = call.verdict
    val look = verdict.look()
    val tone = Nod.colors.tone(look.tone)
    val shape = RoundedCornerShape(24.dp)
    val drop = remember { Animatable(0f) }
    LaunchedEffect(drop) { drop.animateTo(1f, tween(420, 100, Settle)) }
    Column(
        Modifier.graphicsLayer {
            alpha = drop.value
            translationY = (drop.value - 1) * 28.dp.toPx()
            scaleX = .97f + .03f * drop.value
            scaleY = scaleX
        }.padding(start = 8.dp, top = 8.dp, end = 8.dp, bottom = 24.dp).softShadow(shape, 8.dp).background(Nod.colors.surface, shape).fillMaxWidth().padding(12.dp),
        Arrangement.spacedBy(10.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            // Only the words carry the urgent colour, because the caller is still unknown.
            val symbol = if (verdict == Verdict.Urgent) Nod.colors.tone(Tone.Neutral) else tone
            Box(Modifier.size(if (large) 56.dp else 44.dp).background(symbol.tint, CircleShape), Alignment.Center) {
                Icon(painterResource(look.icon), null, Modifier.size(if (large) 27.dp else 21.dp), symbol.icon)
            }
            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                    Text(title(verdict, large), color = tone.text, style = if (large) Nod.type.display else Nod.type.title)
                    if (call.handling == Handling.Mute && !large) MutedPill()
                }
                // This size can cover the phone app's own number.
                if (large) Text(displayNumber(call.number), fontWeight = FontWeight.SemiBold)
                Text(detail(call), color = Nod.colors.secondary, style = if (large) Nod.type.body else Nod.type.caption)
            }
            NodFace(look.mood, if (large) 40.dp else 32.dp)
        }
        tip(verdict)?.let { Tip(stringResource(it), look.tone, large, onHow) }
    }
}

@Composable
private fun title(verdict: Verdict, large: Boolean) = stringResource(
    when (verdict) {
        Verdict.LikelyScam -> if (large) R.string.card_dont_answer else R.string.likely_scam
        Verdict.Unknown -> R.string.card_unknown
        Verdict.Urgent -> R.string.card_urgent
        else -> verdict.look().name
    },
)

@Composable
private fun detail(call: CallRecord) = when (call.verdict) {
    Verdict.LikelyScam -> stringResource(R.string.detail_reported)
    Verdict.Suspicious -> stringResource(R.string.international_number)
    Verdict.Verified -> stringResource(R.string.detail_verified, call.number.orEmpty().take(4))
    Verdict.Promotion -> stringResource(R.string.detail_promotion)
    Verdict.Urgent -> stringResource(R.string.detail_urgent)
    else -> stringResource(
        when {
            call.number == null -> R.string.number_hidden
            call.firstCall -> R.string.detail_first_call
            else -> R.string.detail_called_before
        },
    )
}

private fun tip(verdict: Verdict) = when (verdict) {
    Verdict.LikelyScam -> R.string.tip_scam
    Verdict.Suspicious -> R.string.tip_abroad
    Verdict.Verified -> R.string.tip_verified
    Verdict.Unknown -> R.string.tip_unknown
    else -> null
}

@Composable
private fun MutedPill() = Row(
    Modifier.background(Nod.colors.fill, CircleShape).padding(horizontal = 8.dp, vertical = 2.dp),
    Arrangement.spacedBy(4.dp),
    Alignment.CenterVertically,
) {
    Icon(painterResource(R.drawable.ic_bell_slash), null, Modifier.size(12.dp), Nod.colors.secondary)
    Text(stringResource(R.string.muted), color = Nod.colors.secondary, style = Nod.type.caption, fontWeight = FontWeight.SemiBold)
}

// Only warnings get colour and an icon, so a calm card stays calm.
@Composable
private fun Tip(text: String, tone: Tone, large: Boolean, onHow: (() -> Unit)?) {
    val warning = tone == Tone.Scam || tone == Tone.Suspicious
    val colors = Nod.colors.tone(tone)
    val ink = if (warning) colors.text else Nod.colors.secondary
    Row(
        Modifier.fillMaxWidth().background(if (warning) colors.tint else Nod.colors.fill, RoundedCornerShape(14.dp))
            .padding(horizontal = if (large) 14.dp else 12.dp, vertical = if (large) 12.dp else 8.dp),
        Arrangement.spacedBy(8.dp),
        Alignment.CenterVertically,
    ) {
        if (warning) Icon(painterResource(R.drawable.ic_info), null, Modifier.size(if (large) 18.dp else 14.dp), ink)
        Text(text, Modifier.weight(1f), ink, style = if (large) Nod.type.body else Nod.type.caption)
        // The bigger card stays free of links, so a stray tap can't open something.
        if (warning && !large && onHow != null) {
            Text(stringResource(R.string.how_it_works), Modifier.clickable(role = Role.Button, onClick = onHow), ink, style = Nod.type.caption, fontWeight = FontWeight.Bold, textDecoration = TextDecoration.Underline)
        }
    }
}
