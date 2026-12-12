package app.nod.setup

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.nod.Extra
import app.nod.Level
import app.nod.Prefs
import app.nod.R
import app.nod.ui.Nod
import app.nod.ui.NodButton
import app.nod.ui.RadioDot
import app.nod.ui.Screen
import app.nod.ui.rise
import app.nod.ui.shrinkOnPress

@Composable
fun PresetScreen(prefs: Prefs, onBack: () -> Unit, onDone: () -> Unit) = Screen(
    header = { SetupHeader(3, onBack) },
    footer = { NodButton(stringResource(R.string.continue_), onDone) },
) {
    Column(Modifier.rise(1).padding(start = 24.dp, top = 8.dp, end = 24.dp, bottom = 16.dp), Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.preset_title), Modifier.semantics { heading() }, style = Nod.type.display)
        Text(stringResource(R.string.preset_text), color = Nod.colors.secondary, style = Nod.type.small)
    }
    Column(Modifier.rise(2).padding(horizontal = 12.dp).selectableGroup(), Arrangement.spacedBy(8.dp)) {
        Level.entries.forEach { level ->
            LevelCard(level, level == prefs.level) {
                prefs.level = level
                prefs.extras = level.extras
            }
        }
    }
    val heading = buildAnnotatedString {
        withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(stringResource(R.string.extras)) }
        withStyle(SpanStyle(Nod.colors.secondary)) { append(" " + stringResource(R.string.extras_hint)) }
    }
    Text(heading, Modifier.rise(3).padding(start = 24.dp, top = 20.dp, end = 24.dp, bottom = 6.dp), style = Nod.type.small)
    // Rows have no gap because each 40dp chip already sits in a 48dp touch area.
    FlowRow(Modifier.rise(4).padding(horizontal = 24.dp), Arrangement.spacedBy(8.dp)) {
        Extra.entries.forEach { extra ->
            ExtraChip(extra, extra in prefs.extras) { prefs.extras = if (it) prefs.extras + extra else prefs.extras - extra }
        }
    }
}

@StringRes
fun Level.title() = when (this) {
    Level.Label -> R.string.level_label
    Level.MuteScams -> R.string.level_scams
    Level.MuteUnknowns -> R.string.level_unknowns
}

private class LevelText(@DrawableRes val icon: Int, @StringRes val text: Int, @StringRes val badge: Int?)

private fun Level.text() = when (this) {
    Level.Label -> LevelText(R.drawable.ic_eye_duotone, R.string.level_label_text, null)
    Level.MuteScams -> LevelText(R.drawable.ic_shield_check_duotone, R.string.level_scams_text, R.string.level_scams_badge)
    Level.MuteUnknowns -> LevelText(R.drawable.ic_heart_duotone, R.string.level_unknowns_text, R.string.level_unknowns_badge)
}

@Composable
private fun LevelCard(level: Level, on: Boolean, onPick: () -> Unit) {
    val text = level.text()
    val shape = RoundedCornerShape(20.dp)
    val source = remember { MutableInteractionSource() }
    Row(
        Modifier.fillMaxWidth().shrinkOnPress(source).background(Nod.colors.surface, shape)
            .border(if (on) 2.dp else 1.dp, if (on) Nod.colors.accent else Nod.colors.off, shape)
            .selectable(on, source, null, role = Role.RadioButton, onClick = onPick).padding(horizontal = 16.dp, vertical = 14.dp),
        Arrangement.spacedBy(14.dp),
        Alignment.CenterVertically,
    ) {
        Box(Modifier.size(44.dp).background(Nod.colors.fill, RoundedCornerShape(15.dp)), Alignment.Center) {
            Icon(painterResource(text.icon), null, Modifier.size(22.dp))
        }
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(level.title()), fontWeight = FontWeight.SemiBold)
                text.badge?.let {
                    Text(stringResource(it), Modifier.background(Nod.colors.fill, CircleShape).padding(horizontal = 8.dp, vertical = 2.dp), style = Nod.type.caption, fontWeight = FontWeight.SemiBold)
                }
            }
            Text(stringResource(text.text), color = Nod.colors.secondary, style = Nod.type.small)
        }
        RadioDot(on)
    }
}

@Composable
private fun ExtraChip(extra: Extra, on: Boolean, onChange: (Boolean) -> Unit) {
    val (icon, label) = when (extra) {
        Extra.RingTwice -> R.drawable.ic_clock_clockwise to R.string.extra_twice
        Extra.RingAbroad -> R.drawable.ic_airplane_tilt to R.string.extra_abroad
        Extra.QuietNights -> R.drawable.ic_moon_stars to R.string.extra_nights
        Extra.MutePromo -> R.drawable.ic_megaphone_simple to R.string.extra_promo
        Extra.BigLabels -> R.drawable.ic_text_aa to R.string.extra_big
    }
    val source = remember { MutableInteractionSource() }
    val ink = if (on) Nod.colors.onRaised else Nod.colors.text
    Row(
        Modifier.minimumInteractiveComponentSize().shrinkOnPress(source).heightIn(min = 40.dp).clip(CircleShape)
            .background(if (on) Nod.colors.raised else Nod.colors.surface)
            .border(1.dp, if (on) Nod.colors.raised else Nod.colors.off, CircleShape)
            .toggleable(on, source, null, role = Role.Switch, onValueChange = onChange).padding(horizontal = 14.dp, vertical = 4.dp),
        Arrangement.spacedBy(6.dp),
        Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), null, Modifier.size(16.dp), ink)
        Text(stringResource(label), color = ink, style = Nod.type.small, fontWeight = FontWeight.SemiBold)
    }
}
