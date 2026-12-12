package app.nod.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em

// The middle scrolls while the footer stays put, so large text and small phones never hide the main button.
@Composable
fun Screen(
    header: @Composable () -> Unit = {},
    footer: @Composable ColumnScope.() -> Unit,
    arrangement: Arrangement.Vertical = Arrangement.Top,
    content: @Composable ColumnScope.() -> Unit,
) = Column(Modifier.fillMaxSize().safeDrawingPadding()) {
    header()
    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), arrangement, content = content)
    Column(Modifier.padding(start = 24.dp, top = 16.dp, end = 24.dp, bottom = 24.dp), Arrangement.spacedBy(8.dp), content = footer)
}

@Composable
fun NodButton(text: String, onClick: () -> Unit, quiet: Boolean = false) {
    val source = remember { MutableInteractionSource() }
    Box(
        Modifier.fillMaxWidth().shrinkOnPress(source).heightIn(min = if (quiet) 48.dp else 52.dp).clip(CircleShape)
            .background(if (quiet) Color.Transparent else Nod.colors.raised)
            .clickable(source, null, role = Role.Button, onClick = onClick).padding(horizontal = 24.dp, vertical = 8.dp),
        Alignment.Center,
    ) {
        Text(text, color = if (quiet) Nod.colors.text else Nod.colors.onRaised, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    }
}

// Running text gets looser lines than labels of the same size.
@Composable
fun Paragraph(text: String, modifier: Modifier = Modifier, align: TextAlign = TextAlign.Start) =
    Text(text, modifier, Nod.colors.secondary, textAlign = align, style = Nod.type.body.copy(lineHeight = 1.5.em))

@Composable
fun Symbol(@DrawableRes icon: Int, tone: Tone, size: Dp = 40.dp) {
    val colors = Nod.colors.tone(tone)
    Box(Modifier.size(size).background(colors.tint, CircleShape), Alignment.Center) {
        Icon(painterResource(icon), null, Modifier.size(size * .48f), colors.icon)
    }
}

@Composable
fun CallRow(@DrawableRes icon: Int, tone: Tone, number: String, verdict: String, detail: String, symbol: Dp = 40.dp, end: @Composable () -> Unit = {}) = Row(
    Modifier.padding(vertical = 10.dp).semantics(mergeDescendants = true) {},
    Arrangement.spacedBy(12.dp),
    Alignment.CenterVertically,
) {
    Symbol(icon, tone, symbol)
    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
        Text(number, fontWeight = FontWeight.SemiBold)
        val line = buildAnnotatedString {
            withStyle(SpanStyle(Nod.colors.tone(tone).text, fontWeight = FontWeight.SemiBold)) { append(verdict) }
            append(" · $detail")
        }
        Text(line, color = Nod.colors.secondary, style = Nod.type.small)
    }
    end()
}

// Only the picture of a switch; the row around it handles the tap.
@Composable
fun SwitchLook(on: Boolean) {
    val colors = Nod.colors
    val track = Modifier.size(52.dp, 32.dp).background(if (on) colors.accent else colors.off, CircleShape)
    Box(if (on) track.padding(4.dp) else track.border(2.dp, colors.ring, CircleShape).padding(8.dp), if (on) Alignment.CenterEnd else Alignment.CenterStart) {
        Box(Modifier.size(if (on) 24.dp else 16.dp).background(if (on) colors.surface else colors.tone(Tone.Neutral).icon, CircleShape))
    }
}

// Selected is a thick ring around a hole rather than a separate dot, as in the mockups.
@Composable
fun RadioDot(on: Boolean, size: Dp = 22.dp) =
    Box(Modifier.size(size).border(if (on) size / 3 else 2.dp, if (on) Nod.colors.accent else Nod.colors.ring, CircleShape))

@Composable
fun Modifier.softShadow(shape: Shape, drop: Dp) =
    dropShadow(shape, Shadow(radius = drop * 2, color = Nod.colors.shadow, offset = DpOffset(0.dp, drop)))
