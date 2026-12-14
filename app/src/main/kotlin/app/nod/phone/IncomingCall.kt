package app.nod.phone

import android.icu.text.MeasureFormat
import android.icu.util.Measure
import android.icu.util.MeasureUnit
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.nod.App
import app.nod.R
import app.nod.call.Handling
import app.nod.call.Tag
import app.nod.call.Verdict
import app.nod.call.displayNumber
import app.nod.call.look
import app.nod.home.dayName
import app.nod.tag
import app.nod.ui.Mood
import app.nod.ui.Nod
import app.nod.ui.NodFace
import app.nod.ui.Pose
import app.nod.ui.RingAnswerText
import app.nod.ui.RingColors
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val Secondary = Color.White.copy(alpha = .70f)
private val NumberInk = Color.White.copy(alpha = .85f)

@Composable
internal fun callInfo(app: App, live: LiveCall): RingingInfo {
    val context = LocalContext.current
    val contact = live.contact
    val number = live.number
    val at = live.startedAt
    val photoSize = LocalResources.current.displayMetrics.run { maxOf(widthPixels, heightPixels) }
    val info by key(number, at, contact, photoSize) {
        produceState(RingingInfo()) {
            if (number != null && app.isPhoneApp) {
                val country = if (contact == null) withContext(Dispatchers.Default) { countryOf(number) } else null
                if (country != null) value = RingingInfo(country = country)
                value = withContext(Dispatchers.IO) { ringingInfo(context, app, number, at, contact, photoSize) }.copy(country = country)
            }
        }
    }
    return info
}

internal fun LiveCall.label(app: App) = checked?.takeUnless { app.prefs.paused || contact != null }

internal fun LiveCall.palette(app: App, info: RingingInfo) = when {
    contact != null -> info.photo?.colors ?: if (contact?.photo != null) PlainColors else nameColors(contact?.name.orEmpty())
    else -> when (label(app)?.verdict) {
        Verdict.LikelyScam -> RingColors.Scam
        Verdict.Suspicious -> RingColors.Suspicious
        Verdict.Verified, Verdict.Safe -> RingColors.Verified
        else -> RingColors.Unknown
    }
}

@Composable
internal fun IncomingCall(app: App, live: LiveCall, info: RingingInfo, committed: Boolean, onCommit: (Boolean) -> Boolean, onAnimationDone: () -> Unit) {
    val contact = live.contact
    val checked = live.label(app)
    val palette = live.palette(app, info)
    val warning = palette == RingColors.Scam || palette == RingColors.Suspicious
    val reduced by reducedCallMotion()
    val pulse by ringPulse(reduced)
    val poster = info.photo?.takeIf { it.poster }
    var distance by remember { mutableFloatStateOf(0f) }

    val showRinging = live.ringing
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val compact = maxHeight < 560.dp
        val threshold = with(LocalDensity.current) { (maxWidth * .35f).toPx().coerceAtLeast(1f) }
        val halfScreen = with(LocalDensity.current) { (maxWidth / 2).toPx() }
        val limit = with(LocalDensity.current) { halfScreen - 44.dp.toPx() }
        if (showRinging) {
            CallBackdrop(poster, palette, { pulse }, 0f to .35f, .22f to 0f, .42f to 0f, .70f to .72f, 1f to .88f)
            SlideWash({ distance / threshold }, warning)
        }

        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Box(Modifier.weight(1f).fillMaxWidth(), if (poster != null) Alignment.BottomStart else Alignment.TopStart) {
                if (showRinging) Column(
                    Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                        .padding(start = 28.dp, end = 28.dp, top = if (compact || poster != null) 12.dp else if (contact != null) 64.dp else 40.dp),
                ) {
                    CallerInfo(live, info, stringResource(R.string.incoming_call), checked?.verdict, checked?.handling, checked?.firstCall == true, palette, { pulse },
                        if (compact) 76.dp else 132.dp, app.reported.available)
                }
            }
            Box(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 12.dp), Alignment.Center) {
                if (distance != 0f && !committed) {
                    val label = if (distance > 0) R.string.answer else R.string.decline
                    val ink = if (distance > 0) RingAnswerText else Color.White
                    Text(stringResource(label), Modifier.graphicsLayer {
                        val travel = (halfScreen - size.width / 2 - 12.dp.toPx()).coerceAtLeast(0f)
                        translationX = distance.coerceIn(-travel, travel)
                        alpha = (abs(distance) / threshold).coerceIn(0f, 1f)
                    }, color = ink, style = Nod.type.title)
                }
            }
            SlideNod(threshold, limit, warning, reduced, distance, { distance = it }, committed, onCommit, onAnimationDone)
            Text(stringResource(R.string.ring_slide), Modifier.align(Alignment.CenterHorizontally).padding(top = 18.dp).clearAndSetSemantics {},
                if (committed) Color.Transparent else Secondary, style = Nod.type.body.copy(fontSize = 15.sp))
            // Keep the target at the mockup's height even when a long name or findings scroll.
            Box(Modifier.size(if (compact) 14.dp else 48.dp))
        }
    }
}

@Composable
internal fun CallerInfo(
    live: LiveCall,
    info: RingingInfo,
    status: String,
    verdict: Verdict?,
    handling: Handling?,
    first: Boolean,
    palette: RingColors,
    pulse: () -> Float,
    picture: Dp,
    reportsAvailable: Boolean,
) {
    val context = LocalContext.current
    val contact = live.contact
    val resources = LocalResources.current
    val locale = LocalConfiguration.current.locales[0]
    val country = info.country?.getDisplayCountry(locale)
    val networkName = live.networkName
    val number = displayNumber(live.number)
    val name = networkName ?: live.name(context)
    val poster = info.photo?.poster == true
    val largeText = LocalDensity.current.fontScale >= 1.4f
    if (contact != null && !poster && picture > 0.dp) {
        val photo = info.photo
        Box(Modifier.padding(bottom = 28.dp).size(picture).drawBehind {
            val reach = size.width * .7f
            drawCircle(Brush.radialGradient(.65f to palette.light, 1f to palette.light.copy(alpha = 0f), radius = reach), reach)
        }.clip(CircleShape).background(palette.ink.copy(alpha = .25f)).drawWithContent {
            drawContent()
            // The rim melts into the glow, so the photo has no hard edge.
            if (photo != null) drawCircle(Brush.radialGradient(.75f to palette.light.copy(alpha = 0f), 1f to palette.light))
        }, Alignment.Center) {
            if (photo != null) Image(photo.image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else Text(initial(contact.name), color = Color.White,
                style = Nod.type.display.copy(fontSize = with(LocalDensity.current) { (picture * .42f).toSp() }))
        }
    }
    Row(Modifier.padding(bottom = 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Box(Modifier.size(9.dp).graphicsLayer { alpha = pulse() }.background(palette.ink, CircleShape))
        Text(status, color = NumberInk,
            style = Nod.type.body.copy(fontSize = 17.sp, lineHeight = 1.3.em), fontWeight = FontWeight.SemiBold)
    }
    BoxWithConstraints {
        val title = Nod.type.display.copy(fontSize = 44.sp, lineHeight = 1.05.em, letterSpacing = (-.025).em)
        val measurer = rememberTextMeasurer()
        val width = with(LocalDensity.current) { maxWidth.roundToPx() }
        val smaller = measurer.measure(name, title, maxLines = 1).size.width > width
        Text(name, Modifier.semantics { heading() }, color = Color.White, style = if (smaller) title.copy(fontSize = 38.sp) else title)
    }
    if (contact != null || networkName != null) {
        Text(if (info.mobile) stringResource(R.string.ring_mobile, number) else number, Modifier.padding(top = 10.dp),
            NumberInk, style = Nod.type.body.copy(fontSize = 21.sp, lineHeight = 1.3.em))
    }
    val source = if (networkName != null) stringResource(R.string.ring_network_name) else country
    if (source != null) Text(source, Modifier.padding(top = 4.dp), Secondary, style = Nod.type.body.copy(lineHeight = 1.4.em))
    if (contact != null) {
        info.lastConversation?.let { (at, seconds) ->
            val date = dayName(context, at).lowercase(locale)
            val format = MeasureFormat.getInstance(locale, MeasureFormat.FormatWidth.SHORT)
            val duration = if (seconds >= 60) format.format(Measure(seconds / 60, MeasureUnit.MINUTE))
                else format.format(Measure(seconds, MeasureUnit.SECOND))
            Text(stringResource(R.string.ring_last_talked, date, duration), Modifier.padding(top = 14.dp), Secondary,
                style = Nod.type.body.copy(fontSize = 17.sp, lineHeight = 1.4.em))
        }
        return
    }
    if (verdict == null) return
    FlowRow(Modifier.padding(top = 32.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), itemVerticalAlignment = Alignment.CenterVertically) {
        val label = if (verdict == Verdict.Unknown && live.number != null) R.string.ring_not_in_contacts else verdict.look().name
        Text(stringResource(label), color = palette.ink, style = Nod.type.title.copy(fontSize = 20.sp, lineHeight = 1.3.em))
        if (handling == Handling.Mute) Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_bell_slash), null, Modifier.size(15.dp), Secondary)
            Text(stringResource(R.string.muted), color = Secondary, style = Nod.type.body.copy(fontSize = 15.sp))
        }
    }
    val claim = callerClaim(networkName)
    val firstCall = first && live.number != null && info.anyPreviousCall == false
    val findings = buildList {
        when (verdict) {
            Verdict.LikelyScam -> {
                if (claim != null) add(Finding(resources.getString(claim), Mark.Warning,
                    R.string.ring_police_why.takeIf { claim == R.string.ring_claim_cbi || claim == R.string.ring_claim_police }))
                add(Finding(resources.getString(R.string.detail_reported), Mark.Warning))
                if (claim != null && live.number?.length == 10 && live.number?.startsWith("1600") == false) {
                    add(Finding(resources.getString(R.string.ring_no_1600), Mark.Warning))
                }
            }
            Verdict.Suspicious -> {
                val origin = when {
                    info.country?.country == "GB" -> resources.getString(R.string.ring_from_uk)
                    country != null -> resources.getString(R.string.ring_from_country, country)
                    else -> resources.getString(R.string.international_number)
                }
                add(Finding(origin, Mark.Warning, R.string.ring_abroad_why))
                if (firstCall) add(Finding(resources.getString(R.string.ring_never_called)))
            }
            Verdict.Unknown -> {
                if (reportsAvailable && live.number != null) add(Finding(resources.getString(R.string.ring_no_reports), Mark.Good))
                if (firstCall) add(Finding(resources.getString(R.string.ring_first_call)))
            }
            Verdict.Verified -> {
                val prefix = live.number.orEmpty().take(4)
                val registered = if (prefix == "1600") resources.getString(R.string.ring_verified_1600) else resources.getString(R.string.detail_verified, prefix)
                add(Finding(registered, Mark.Good, R.string.ring_verified_why.takeIf { prefix == "1600" }))
                if (prefix == "1600") add(Finding(resources.getString(R.string.ring_otp)))
            }
            Verdict.Promotion -> add(Finding(resources.getString(R.string.detail_promotion)))
            Verdict.Urgent -> add(Finding(resources.getString(R.string.card_urgent)))
            else -> {}
        }
    }
    if (findings.isNotEmpty()) Column(Modifier.padding(top = 14.dp), Arrangement.spacedBy(12.dp)) {
        findings.take(if (largeText) 2 else 3).forEach { FindingLine(it, palette.ink, !largeText) }
    }
}

private enum class Mark(@DrawableRes val icon: Int?) {
    Warning(null), Good(R.drawable.ic_check_bold), Neutral(null),
}

private data class Finding(val text: String, val mark: Mark = Mark.Neutral, @StringRes val why: Int? = null)

@Composable
private fun FindingLine(finding: Finding, ink: Color, explain: Boolean) = Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    val mark = when (finding.mark) {
        Mark.Warning -> ink
        Mark.Good -> RingColors.Verified.ink
        Mark.Neutral -> Secondary
    }
    Box(Modifier.padding(top = 1.dp).size(22.dp).background(mark.copy(alpha = .18f), CircleShape), Alignment.Center) {
        val icon = finding.mark.icon
        if (icon != null) Icon(painterResource(icon), null, Modifier.size(12.dp), mark)
        else Canvas(Modifier.size(10.dp)) {
            if (finding.mark == Mark.Warning) {
                drawLine(mark, Offset(center.x, 0f), Offset(center.x, size.height * .58f), strokeWidth = 2.dp.toPx())
                drawCircle(mark, 1.dp.toPx(), Offset(center.x, size.height * .88f))
            } else drawLine(mark, Offset(0f, center.y), Offset(size.width, center.y), strokeWidth = 2.dp.toPx())
        }
    }
    Column {
        Text(finding.text, color = Color.White.copy(alpha = .95f), style = Nod.type.body.copy(fontSize = 17.sp))
        if (explain && finding.why != null) Text(stringResource(finding.why), color = Secondary, style = Nod.type.body.copy(fontSize = 15.sp))
    }
}

// A photo fills the screen, with a shade to keep the words on it readable.
@Composable
internal fun CallBackdrop(poster: RingingPhoto?, palette: RingColors, pulse: () -> Float, vararg shade: Pair<Float, Float>) {
    if (poster == null) RingBackdrop(palette, pulse) else {
        Image(poster.image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(*shade.map { (at, alpha) -> at to palette.bottom.copy(alpha = alpha) }.toTypedArray())))
    }
}

@Composable
private fun RingBackdrop(palette: RingColors, pulse: () -> Float) {
    // The photo arrives a moment after the name, so its colours fade in.
    val top by animateColorAsState(palette.top, label = "top")
    val bottom by animateColorAsState(palette.bottom, label = "bottom")
    val glow by animateColorAsState(palette.light, label = "light")
    Canvas(Modifier.fillMaxSize()) {
        if (palette.contact) drawRect(bottom) else drawRect(Brush.verticalGradient(listOf(top, bottom)))
        val center = Offset(size.width / 2, if (palette.contact) size.height * .22f else 120.dp.toPx())
        val radius = if (palette.contact) size.height * .40f else 380.dp.toPx()
        val width = if (palette.contact) size.width * .60f else size.width / 2 + 120.dp.toPx()
        scale(width / radius, 1f, center) {
            val light = if (palette.contact) Brush.radialGradient(0f to glow, .45f to top, 1f to bottom, center = center, radius = radius)
                else Brush.radialGradient(listOf(glow.copy(alpha = .8f), glow.copy(alpha = .33f), Color.Transparent), center, radius)
            drawCircle(light, radius, center, alpha = if (palette.contact) 1f else pulse())
        }
    }
}

@Composable
internal fun DeclinedScamScreen(app: App, scam: DeclinedScam, onDone: () -> Unit) {
    val sharing = app.prefs.sharing
    val reduced by reducedCallMotion()
    val pulse by ringPulse(reduced)
    var blocked by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize(), Alignment.BottomCenter) {
        RingBackdrop(RingColors.Scam) { pulse }
        Column(Modifier.fillMaxWidth().safeDrawingPadding().verticalScroll(rememberScrollState())
            .padding(start = 28.dp, end = 28.dp, bottom = 16.dp, top = 24.dp)) {
            NodFace(Mood.Calm, 56.dp, pose = { Pose() })
            Text(stringResource(R.string.ring_declined).uppercase(Locale.ROOT), Modifier.padding(top = 18.dp),
                RingColors.Scam.ink, style = Nod.type.body.copy(fontSize = 15.sp), fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.ring_block_title, scam.name), Modifier.padding(top = 8.dp).semantics { heading() },
                Color.White, style = Nod.type.display)
            Text(stringResource(if (sharing) R.string.ring_report_body else R.string.ring_block_body),
                Modifier.padding(top = 8.dp, bottom = 16.dp), Secondary, style = Nod.type.body)
            ReviewButton(if (sharing) R.string.ring_block_report else R.string.notice_block, primary = true) {
                if (!blocked) {
                    blocked = true
                    app.tag(scam.number, Tag.Scam)
                    onDone()
                }
            }
            Box(Modifier.size(10.dp))
            ReviewButton(R.string.ring_not_now, primary = false, onDone)
        }
    }
}

@Composable
private fun ReviewButton(@StringRes label: Int, primary: Boolean, onClick: () -> Unit) {
    val ink = if (primary) RingColors.Scam.bottom else Color.White
    Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).clip(CircleShape)
        .background(if (primary) Color.White else Color.White.copy(alpha = .11f))
        .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 20.dp, vertical = 10.dp),
        Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
        if (primary) Icon(painterResource(R.drawable.ic_prohibit), null, Modifier.size(18.dp), ink)
        Text(stringResource(label), color = ink, style = Nod.type.body, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    }
}
