package app.nod.settings

import android.app.role.RoleManager
import android.content.Intent
import android.provider.Settings
import android.text.format.DateFormat
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberSliderState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.nod.App
import app.nod.BuildConfig
import app.nod.Extra
import app.nod.Language
import app.nod.Level
import app.nod.Page
import app.nod.Prefs
import app.nod.R
import app.nod.ThemeMode
import app.nod.language
import app.nod.phone.BringSheet
import app.nod.phone.PretendCalls
import app.nod.phone.isPhoneApp
import app.nod.phone.openNumbers
import app.nod.setup.PrivacyPoints
import app.nod.setup.title
import app.nod.share
import app.nod.ui.Card
import app.nod.ui.CheckSheet
import app.nod.ui.GroupTitle
import app.nod.ui.Mood
import app.nod.ui.Nod
import app.nod.ui.NodButton
import app.nod.ui.NodFace
import app.nod.ui.Segments
import app.nod.ui.SwitchLook
import app.nod.ui.TopBar
import app.nod.ui.rise
import app.nod.ui.softShadow
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(app: App, go: (Page) -> Unit, onBack: () -> Unit) = Column(Modifier.fillMaxSize().safeDrawingPadding()) {
    TopBar(onBack, stringResource(R.string.settings))
    Column(Modifier.verticalScroll(rememberScrollState()).padding(top = 8.dp, bottom = 24.dp)) {
        Protection(app.prefs)
        QuietHours(app.prefs)
        PhoneApp(app)
        PretendCalls(app)
        GroupTitle(stringResource(R.string.more))
        More(app, go)
    }
}

@Composable
private fun Protection(prefs: Prefs) = Card(Modifier.rise(0), gap = 14.dp) {
    val on = !prefs.paused
    Row(
        Modifier.toggleable(on, null, null, role = Role.Switch) { prefs.paused = !it }.padding(start = 4.dp, top = 20.dp, end = 4.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        NodFace(Mood.Calm, 44.dp)
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Text(stringResource(R.string.protection), color = Nod.colors.secondary, style = Nod.type.caption, fontWeight = FontWeight.SemiBold)
            Text(stringResource(if (on) prefs.level.title() else R.string.paused), style = Nod.type.title)
        }
        SwitchLook(on)
    }
    LevelSlider(prefs, on)
    val about = when (prefs.level) {
        Level.Label -> R.string.about_label
        Level.MuteScams -> R.string.about_scams
        Level.MuteUnknowns -> R.string.about_unknowns
    }
    Text(
        stringResource(if (on) about else R.string.about_paused),
        Modifier.padding(horizontal = 4.dp).fillMaxWidth().background(Nod.colors.fill, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 12.dp),
        style = Nod.type.small,
    )
    Column(Modifier.padding(start = 4.dp, end = 4.dp, bottom = 16.dp)) {
        Text(stringResource(R.string.always_ring), Modifier.padding(bottom = 4.dp), style = Nod.type.small, fontWeight = FontWeight.SemiBold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RingChip(R.string.ring_twice, Extra.RingTwice in prefs.extras) { prefs.set(Extra.RingTwice, it) }
            RingChip(R.string.ring_abroad, Extra.RingAbroad in prefs.extras) { prefs.set(Extra.RingAbroad, it) }
            RingChip(R.string.ring_promo, Extra.MutePromo !in prefs.extras) { prefs.set(Extra.MutePromo, !it) }
        }
    }
}

// Moving the slider also turns protection back on, because picking a level says you want it.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LevelSlider(prefs: Prefs, on: Boolean) = Column(Modifier.alpha(if (on) 1f else .45f), Arrangement.spacedBy(4.dp)) {
    val label = stringResource(R.string.protection_level)
    val name = stringResource(prefs.level.title())
    val at = prefs.level.ordinal
    val colors = Nod.colors
    val slider = rememberSliderState(at.toFloat(), steps = 1, trackRange = 0f..2f)
    Slider(
        slider,
        {
            slider.value = it
            val level = Level.entries[it.roundToInt()]
            if (level != prefs.level) {
                prefs.level = level
                // Calls from abroad are what "Just show labels" and "Mute scams" disagree on, so this choice follows the level.
                prefs.set(Extra.RingAbroad, Extra.RingAbroad in level.extras)
            }
            prefs.paused = false
        },
        // Dragging from either end would otherwise trigger Android's back gesture.
        Modifier.systemGestureExclusion().semantics {
            contentDescription = label
            stateDescription = name
        },
        thumb = { Box(Modifier.size(28.dp).softShadow(CircleShape, 2.dp).background(colors.surface, CircleShape).border(1.dp, colors.off, CircleShape)) },
        track = {
            Box(Modifier.fillMaxWidth().height(8.dp).drawBehind {
                val stops = List(3) { Offset(size.width * it / 2, center.y) }
                drawLine(colors.off, stops[0], stops[2], size.height, StrokeCap.Round)
                if (at > 0) drawLine(if (on) colors.accent else colors.ring, stops[0], stops[at], size.height, StrokeCap.Round)
                stops.forEachIndexed { i, stop -> drawCircle(if (i <= at) colors.surface else colors.ring, 3.dp.toPx(), stop) }
            })
        },
    )
    // The slider already says its own name and value aloud.
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp).clearAndSetSemantics {}) {
        val sides = listOf(TextAlign.Start, TextAlign.Center, TextAlign.End)
        listOf(R.string.short_label, R.string.short_scams, R.string.short_unknowns).forEachIndexed { i, text ->
            val picked = on && i == at
            Text(stringResource(text), Modifier.weight(1f), if (picked) colors.text else colors.secondary, textAlign = sides[i], style = Nod.type.caption, fontWeight = if (picked) FontWeight.Bold else FontWeight.Normal)
        }
    }
}

@Composable
private fun RingChip(@StringRes label: Int, on: Boolean, onChange: (Boolean) -> Unit) = Text(
    stringResource(label),
    Modifier.minimumInteractiveComponentSize().background(if (on) Nod.colors.raised else Nod.colors.surface, CircleShape)
        .border(1.dp, if (on) Nod.colors.raised else Nod.colors.off, CircleShape)
        .toggleable(on, null, null, role = Role.Switch, onValueChange = onChange).padding(horizontal = 14.dp, vertical = 8.dp),
    if (on) Nod.colors.onRaised else Nod.colors.text,
    style = Nod.type.small,
    fontWeight = FontWeight.SemiBold,
)

@Composable
private fun QuietHours(prefs: Prefs) = Card(Modifier.rise(1).padding(top = 12.dp)) {
    val on = Extra.QuietNights in prefs.extras
    Row(
        Modifier.toggleable(on, null, null, role = Role.Switch) { prefs.set(Extra.QuietNights, it) }.padding(horizontal = 4.dp, vertical = 16.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        Symbol(R.drawable.ic_moon_stars)
        Words(stringResource(R.string.quiet_title), stringResource(R.string.quiet_text), Modifier.weight(1f))
        SwitchLook(on)
    }
    AnimatedVisibility(on) {
        Row(Modifier.padding(start = 4.dp, end = 4.dp, bottom = 20.dp), Arrangement.spacedBy(8.dp)) {
            TimePill(R.string.quiet_from, prefs.nightFrom, Modifier.weight(1f)) { prefs.nightFrom = it }
            TimePill(R.string.quiet_until, prefs.nightUntil, Modifier.weight(1f)) { prefs.nightUntil = it }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimePill(@StringRes label: Int, minutes: Int, modifier: Modifier, onPick: (Int) -> Unit) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val in24 = DateFormat.is24HourFormat(LocalContext.current)
    Column(
        modifier.background(Nod.colors.fill, RoundedCornerShape(14.dp)).clickable(null, null, role = Role.Button) { picking = true }.heightIn(min = 56.dp).padding(horizontal = 14.dp, vertical = 6.dp),
        Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        Text(stringResource(label), color = Nod.colors.secondary, style = Nod.type.caption)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_clock_clockwise), null, Modifier.size(16.dp))
            Text(LocalTime.ofSecondOfDay(minutes * 60L).format(DateTimeFormatter.ofPattern(if (in24) "HH:mm" else "h:mm a", LocalConfiguration.current.locales[0])), fontWeight = FontWeight.SemiBold)
        }
    }
    if (!picking) return
    val time = rememberTimePickerState(minutes / 60, minutes % 60, in24)
    val close = { picking = false }
    TimePickerDialog(
        onDismissRequest = close,
        title = { Text(stringResource(label), Modifier.padding(bottom = 16.dp), style = Nod.type.small, fontWeight = FontWeight.SemiBold) },
        dismissButton = { TextButton(close) { Text(stringResource(R.string.cancel), color = Nod.colors.text) } },
        confirmButton = {
            TextButton({
                onPick(time.hour * 60 + time.minute)
                close()
            }) { Text(stringResource(R.string.done), color = Nod.colors.text) }
        },
    ) { TimePicker(time) }
}

// Android asks before changing the phone app, and only its own settings can change it back.
@Composable
private fun PhoneApp(app: App) = Card(Modifier.rise(2).padding(top = 12.dp)) {
    val context = LocalContext.current
    var on by remember { mutableStateOf(context.isPhoneApp) }
    var refused by rememberSaveable { mutableStateOf(false) }
    var asking by rememberSaveable { mutableStateOf(false) }
    var bringing by rememberSaveable { mutableStateOf(false) }
    val settings = Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        refused = !context.isPhoneApp
        if (refused) context.openNumbers(false)
    }
    LifecycleResumeEffect(Unit) {
        on = context.isPhoneApp
        onPauseOrDispose {}
    }
    MoreRow(
        R.drawable.ic_phone,
        R.string.phone_title,
        stringResource(if (on) R.string.phone_on else R.string.phone_off),
        Modifier.toggleable(on, null, null, role = Role.Switch) { if (on) context.startActivity(settings) else asking = true }.padding(horizontal = 4.dp, vertical = 4.dp),
    ) { SwitchLook(on) }
    if (on) {
        HorizontalDivider(color = Nod.colors.divider)
        MoreRow(R.drawable.ic_address_book, R.string.bring_title, stringResource(R.string.bring_row), Modifier.clickable(null, null, role = Role.Button) { bringing = true }.padding(horizontal = 4.dp, vertical = 4.dp))
    }
    if (bringing) BringSheet(app) { bringing = false }
    if (asking) CheckSheet(stringResource(R.string.phone_title), listOf(R.string.phone_does, R.string.phone_private, R.string.phone_undo), { asking = false }) {
        NodButton(stringResource(R.string.continue_), {
            asking = false
            context.openNumbers(true)
            // After repeated refusals Android stops asking, so the settings page takes over.
            ask.launch(if (refused) settings else context.getSystemService(RoleManager::class.java).createRequestRoleIntent(RoleManager.ROLE_DIALER))
        })
    }
}

@Composable
private fun More(app: App, go: (Page) -> Unit) = Card(Modifier.rise(3)) {
    val context = LocalContext.current
    val prefs = app.prefs
    val tags by app.calls.tags().collectAsState(emptyList())
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }
    var about by rememberSaveable { mutableStateOf(false) }
    val (blocked, trusted) = tags.partition { it.tag.blocks }
    MoreRow(R.drawable.ic_prohibit, R.string.numbers_title, stringResource(R.string.numbers_count, blocked.size, trusted.size), Modifier.clickable(null, null, role = Role.Button) { go(Page.Numbers) })
    HorizontalDivider(color = Nod.colors.divider)
    MoreRow(R.drawable.ic_book_open_text, R.string.ask_title, stringResource(R.string.ask_row_text), Modifier.clickable(null, null, role = Role.Button) { go(Page.Ask) })
    HorizontalDivider(color = Nod.colors.divider)
    val big = Extra.BigLabels in prefs.extras
    MoreRow(R.drawable.ic_text_aa, R.string.extra_big, stringResource(R.string.big_text), Modifier.toggleable(big, null, null, role = Role.Switch) { prefs.set(Extra.BigLabels, it) }) { SwitchLook(big) }
    HorizontalDivider(color = Nod.colors.divider)
    ChoiceRow(R.drawable.ic_translate, R.string.language_title) {
        val activity = LocalActivity.current
        Segments(Language.entries.map { it.label }, context.language.ordinal, round = true) {
            prefs.language = Language.entries[it]
            activity?.recreate()
        }
    }
    HorizontalDivider(color = Nod.colors.divider)
    ChoiceRow(R.drawable.ic_circle_half, R.string.theme) {
        Segments(listOf(R.string.theme_auto, R.string.theme_light, R.string.theme_dark), prefs.theme.ordinal, round = true) { prefs.theme = ThemeMode.entries[it] }
    }
    HorizontalDivider(color = Nod.colors.divider)
    if (BuildConfig.SERVER.isNotEmpty()) {
        MoreRow(R.drawable.ic_users, R.string.share_title, stringResource(R.string.share_text), Modifier.toggleable(prefs.sharing, null, null, role = Role.Switch) { app.share(it) }) { SwitchLook(prefs.sharing) }
        HorizontalDivider(color = Nod.colors.divider)
    }
    MoreRow(R.drawable.ic_code, R.string.about_title, stringResource(R.string.about_version, version), Modifier.clickable(null, null, role = Role.Button) { about = true })
    if (about) CheckSheet(stringResource(R.string.about_title), PrivacyPoints + R.string.about_credits, { about = false })
}

// The choices move below the title when large text leaves no room beside it.
@Composable
private fun ChoiceRow(@DrawableRes icon: Int, @StringRes title: Int, choices: @Composable () -> Unit) =
    FlowRow(Modifier.fillMaxWidth().padding(vertical = 12.dp), Arrangement.SpaceBetween, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Symbol(icon)
            Text(stringResource(title), fontWeight = FontWeight.SemiBold)
        }
        choices()
    }

@Composable
fun MoreRow(@DrawableRes icon: Int, @StringRes title: Int, text: String, modifier: Modifier, end: @Composable () -> Unit = {
    Icon(painterResource(R.drawable.ic_caret_right), null, Modifier.size(18.dp), Nod.colors.ring)
}) = Row(modifier.padding(vertical = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
    Symbol(icon)
    Words(stringResource(title), text, Modifier.weight(1f))
    end()
}

@Composable
private fun Symbol(@DrawableRes icon: Int) =
    Box(Modifier.size(40.dp).background(Nod.colors.fill, RoundedCornerShape(14.dp)), Alignment.Center) { Icon(painterResource(icon), null, Modifier.size(20.dp)) }

@Composable
private fun Words(title: String, text: String, modifier: Modifier) = Column(modifier, Arrangement.spacedBy(2.dp)) {
    Text(title, fontWeight = FontWeight.SemiBold)
    Text(text, color = Nod.colors.secondary, style = Nod.type.small)
}
