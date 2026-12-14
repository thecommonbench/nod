package app.nod.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import app.nod.R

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
fun NodButton(text: String, onClick: () -> Unit, quiet: Boolean = false, danger: Boolean = false) {
    val source = remember { MutableInteractionSource() }
    // White text needs the deeper red in dark mode too.
    val fill = if (danger) Tone.Scam.light.icon else Nod.colors.raised
    val ink = if (danger) Nod.colors.tone(Tone.Scam).icon else Nod.colors.text
    Box(
        Modifier.fillMaxWidth().shrinkOnPress(source).heightIn(min = if (quiet) 48.dp else 52.dp).clip(CircleShape)
            .background(if (quiet) Color.Transparent else fill)
            .clickable(source, null, role = Role.Button, onClick = onClick).padding(horizontal = 24.dp, vertical = 8.dp),
        Alignment.Center,
    ) {
        Text(text, color = if (quiet) ink else if (danger) Color.White else Nod.colors.onRaised, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    }
}

@Composable
fun TopBar(onBack: () -> Unit, title: String = "", end: @Composable () -> Unit = {}) = Row(
    Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 8.dp, top = 8.dp, end = 8.dp),
    Arrangement.spacedBy(4.dp),
    Alignment.CenterVertically,
) {
    IconButton(onBack, Modifier.size(48.dp)) { Icon(painterResource(R.drawable.ic_caret_left), stringResource(R.string.back), Modifier.size(22.dp)) }
    Text(title, Modifier.weight(1f).semantics { heading() }, style = Nod.type.title)
    end()
}

@Composable
fun GroupTitle(text: String) =
    Text(text, Modifier.padding(start = 20.dp, top = 16.dp, end = 20.dp, bottom = 8.dp).semantics { heading() }, Nod.colors.secondary, style = Nod.type.caption, fontWeight = FontWeight.SemiBold)

@Composable
fun Card(modifier: Modifier = Modifier, gap: Dp = 0.dp, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.padding(horizontal = 12.dp).background(Nod.colors.surface, RoundedCornerShape(20.dp)).fillMaxWidth().padding(horizontal = 16.dp), Arrangement.spacedBy(gap), content = content)

// The smaller buttons inside cards and guides.
@Composable
fun PillButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, strong: Boolean = true, @DrawableRes icon: Int? = null, fill: Color = if (strong) Nod.colors.raised else Nod.colors.fill) {
    val source = remember { MutableInteractionSource() }
    val ink = if (strong) Nod.colors.onRaised else Nod.colors.text
    Row(
        modifier.shrinkOnPress(source).heightIn(min = 48.dp).background(fill, CircleShape)
            .clickable(source, null, role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
        Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(painterResource(icon), null, Modifier.size(18.dp), ink)
        Text(text, color = ink, textAlign = TextAlign.Center, style = Nod.type.small, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun Field(text: TextFieldState, @StringRes hint: Int, modifier: Modifier = Modifier, keyboard: KeyboardType = KeyboardType.Text, onSearch: () -> Unit) {
    val label = stringResource(hint)
    BasicTextField(
        text,
        modifier.semantics { contentDescription = label },
        textStyle = Nod.type.body.copy(Nod.colors.text),
        cursorBrush = SolidColor(Nod.colors.text),
        keyboardOptions = KeyboardOptions(keyboardType = keyboard, imeAction = ImeAction.Search),
        onKeyboardAction = { onSearch() },
        lineLimits = TextFieldLineLimits.SingleLine,
        decorator = { input ->
            Box(contentAlignment = Alignment.CenterStart) {
                if (text.text.isEmpty()) Text(label, Modifier.clearAndSetSemantics {}, Nod.colors.secondary)
                input()
            }
        },
    )
}

// Pick one of a few short options. The theme choice is a rounder, larger version of the period choice.
@Composable
fun Segments(@StringRes labels: List<Int>, picked: Int, round: Boolean = false, onPick: (Int) -> Unit) =
    Row(Modifier.background(Nod.colors.fill, if (round) CircleShape else RoundedCornerShape(10.dp)).padding(if (round) 3.dp else 2.dp).selectableGroup()) {
        labels.forEachIndexed { i, label ->
            val on = i == picked
            Text(
                stringResource(label),
                Modifier.background(if (on) Nod.colors.surface else Nod.colors.fill, if (round) CircleShape else RoundedCornerShape(8.dp))
                    .selectable(on, null, null, role = Role.RadioButton) { onPick(i) }.padding(horizontal = if (round) 12.dp else 10.dp, vertical = if (round) 6.dp else 5.dp),
                if (on) Nod.colors.text else Nod.colors.secondary,
                style = if (round) Nod.type.small else Nod.type.caption,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CheckSheet(title: String, @StringRes lines: List<Int>, onClose: () -> Unit, action: @Composable () -> Unit = {}) = ModalBottomSheet(onClose, containerColor = Nod.colors.surface) {
    Column(Modifier.padding(start = 24.dp, end = 24.dp, bottom = 24.dp).navigationBarsPadding(), Arrangement.spacedBy(16.dp)) {
        Text(title, Modifier.semantics { heading() }, style = Nod.type.title)
        lines.forEach {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_check_bold), null, Modifier.size(16.dp))
                Text(stringResource(it))
            }
        }
        action()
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
