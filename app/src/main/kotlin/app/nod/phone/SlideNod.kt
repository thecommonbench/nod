package app.nod.phone

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.nod.R
import app.nod.app
import app.nod.ui.Nod
import app.nod.ui.RingAnswer
import app.nod.ui.RingDecline
import app.nod.ui.RingDeclineWarning
import app.nod.ui.Mood
import app.nod.ui.NodFace
import app.nod.ui.Pose
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.pow
import kotlin.math.sin
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable
internal fun reducedCallMotion(): State<Boolean> = produceState(false) {
    val motion = coroutineContext[MotionDurationScale]
    snapshotFlow { motion?.scaleFactor == 0f }.collect { value = it }
}

@Composable
internal fun ringPulse(reduced: Boolean): State<Float> {
    if (reduced) return remember { mutableFloatStateOf(1f) }
    return rememberInfiniteTransition(label = "ring").animateFloat(
        .75f, 1f, infiniteRepeatable(tween(2_000, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "glow",
    )
}

@Composable
internal fun SlideWash(progress: () -> Float, warning: Boolean) = Canvas(Modifier.fillMaxSize()) {
    val amount = progress().coerceIn(-1f, 1f)
    if (amount == 0f) return@Canvas
    val color = when {
        amount > 0f -> RingAnswer
        warning -> RingDeclineWarning
        else -> RingDecline
    }
    val center = Offset(if (amount > 0f) size.width else 0f, size.height * .88f)
    val radius = size.height * .75f
    scale(size.width * 1.3f / radius, 1f, center) {
        drawCircle(Brush.radialGradient(listOf(color, color.copy(alpha = .5f), Color.Transparent), center, radius),
            radius, center, alpha = (.95f * abs(amount).pow(.8f)).coerceAtMost(.95f))
    }
}

@Composable
internal fun SlideNod(
    threshold: Float,
    maxDistance: Float,
    warning: Boolean,
    reduced: Boolean,
    distance: Float,
    onDistance: (Float) -> Unit,
    committed: Boolean,
    onCommit: (Boolean) -> Boolean,
    onAnimationDone: () -> Unit,
) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val latestCommit by rememberUpdatedState(onCommit)
    val latestDistance by rememberUpdatedState(distance)
    val updateDistance by rememberUpdatedState(onDistance)
    val currentReduced by rememberUpdatedState(reduced)
    val currentThreshold by rememberUpdatedState(threshold)
    val currentMax by rememberUpdatedState(maxDistance)
    val done by rememberUpdatedState(onAnimationDone)
    var movement by remember { mutableStateOf<Job?>(null) }
    var popJob by remember { mutableStateOf<Job?>(null) }
    val pop = remember { Animatable(1f) }
    val hint = remember { Animatable(0f) }
    val burst = remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    val answer = stringResource(R.string.answer)
    val decline = stringResource(R.string.decline)
    val label = stringResource(R.string.ring_slide_accessibility)
    val phase by if (reduced || committed) remember { mutableFloatStateOf(0f) } else rememberInfiniteTransition(label = "Nod").animateFloat(
        0f, 1f, infiniteRepeatable(tween(3_000, easing = LinearEasing)), label = "idle",
    )

    LaunchedEffect(committed, reduced) {
        if (!committed) {
            burst.floatValue = 0f
            return@LaunchedEffect
        }
        val start = withFrameNanos { it }
        val duration = if (reduced) 150_000_000f else 250_000_000f
        while (burst.floatValue < 1f) {
            burst.floatValue = withFrameNanos { ((it - start) / duration).coerceIn(0f, 1f) }
        }
        updateDistance(0f)
        done()
    }

    val direction = if (warning) -1 else 1
    fun idleHop() = if (dragging || latestDistance != 0f || committed) 0f else hop(phase)
    val progress = (distance / threshold).coerceIn(-1f, 1f)
    val brand = if (view.context.app.prefs.paused) Nod.colors.brandOff else Nod.colors.brand
    val currentHop by rememberUpdatedState({ idleHop() * direction })
    val face = Modifier.offset {
        val hop = idleHop()
        IntOffset((distance + direction * 12.dp.toPx() * hop + hint.value).roundToInt(), (-5.dp.toPx() * hop).roundToInt())
    }.size(88.dp).then(if (committed) Modifier else Modifier.semantics {
        contentDescription = label
        progressBarRangeInfo = ProgressBarRangeInfo(progress, -1f..1f)
        setProgress {
            movement?.cancel()
            updateDistance(it.coerceIn(-1f, 1f) * threshold)
            true
        }
        customActions = listOf(CustomAccessibilityAction(answer) { latestCommit(true) }, CustomAccessibilityAction(decline) { latestCommit(false) })
    })
    Box(Modifier.fillMaxWidth().height(88.dp).then(if (committed) Modifier else Modifier.pointerInput(view) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = true)
                val center = size.width / 2f + latestDistance + 12.dp.toPx() * currentHop() + hint.value
                if (abs(down.position.x - center) > 44.dp.toPx()) return@awaitEachGesture
                movement?.cancel()
                val start = latestDistance
                var dx = start
                var horizontal = 0f
                var moved = false
                var released = false
                var crossed = false
                while (true) {
                    val event = awaitPointerEvent()
                    val pointer = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (event.changes.any { it.id != down.id && it.pressed } || pointer.isConsumed) break
                    released = !pointer.pressed
                    val delta = pointer.position - down.position
                    if (!moved && delta.getDistance() >= viewConfiguration.touchSlop) moved = true
                    if (!moved) {
                        if (released) break
                        continue
                    }
                    pointer.consume()
                    dragging = true
                    horizontal = delta.x
                    val limit = maxOf(currentThreshold, currentMax)
                    dx = (start + horizontal).coerceIn(-limit, limit)
                    updateDistance(dx)
                    val past = abs(horizontal) >= currentThreshold && abs(dx) >= currentThreshold
                    if (past && !crossed) {
                        view.performHapticFeedback(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.CLOCK_TICK)
                        if (!currentReduced) {
                            popJob?.cancel()
                            popJob = scope.launch {
                                pop.snapTo(1f)
                                pop.animateTo(1f, keyframes { durationMillis = 180; 1.12f at 65 })
                            }
                        }
                    }
                    crossed = past
                    if (released) break
                }
                dragging = false
                if (released && moved && abs(dx) >= currentThreshold && abs(horizontal) >= currentThreshold && latestCommit(dx > 0f)) return@awaitEachGesture
                if (currentReduced) {
                    updateDistance(0f)
                } else if (released && !moved) {
                    movement = scope.launch {
                        updateDistance(0f)
                        hint.snapTo(0f)
                        val hopWidth = 18.dp.toPx()
                        hint.animateTo(0f, keyframes { durationMillis = 300; hopWidth at 110 })
                    }
                } else {
                    movement = scope.launch {
                        hint.snapTo(0f)
                        Animatable(dx).animateTo(0f, spring(dampingRatio = .72f, stiffness = 420f)) { updateDistance(value) }
                    }
                }
            }
        }), contentAlignment = Alignment.Center) {
        if (!committed || reduced) {
            NodFace(Mood.Calm, 88.dp, face.graphicsLayer {
                val breathe = if (reduced || committed || dragging || distance != 0f) 1f else 1f + .025f * sin(2 * PI * phase).toFloat()
                scaleX = pop.value * breathe * (1f + .08f * abs(progress))
                scaleY = pop.value * breathe * (1f - .04f * abs(progress))
                rotationZ = 10f * progress
                alpha = 1f - burst.floatValue
            }.drawBehind {
                val spread = size.width * .80f
                val glow = Brush.radialGradient(.55f to brand.copy(alpha = .28f), 1f to Color.Transparent,
                    center = center + Offset(0f, 5.dp.toPx()), radius = spread)
                drawCircle(glow, spread, center + Offset(0f, 5.dp.toPx()))
            }, pose = {
                val blink = if (dragging || distance != 0f || committed || reduced || phase !in .89f..0.96f) 1f
                    else .15f + .85f * (abs(phase - .925f) / .035f).coerceIn(0f, 1f)
                Pose(look = direction * 1.8f * idleHop(), eyesOpen = blink)
            })
        } else {
            Canvas(face) {
                val fraction = burst.floatValue
                val spread = FastOutSlowInEasing.transform(fraction)
                for (index in 0 until 8) {
                    val angle = index * PI / 4
                    val ray = Offset(cos(angle).toFloat(), sin(angle).toFloat())
                    val travel = size.width * (.26f + spread * (.38f + index % 3 * .1f))
                    drawCircle(brand, size.width * (.045f - .02f * fraction), center + ray * travel, alpha = 1f - fraction)
                }
            }
        }
    }
}

private fun hop(phase: Float): Float = when {
    phase in .5f..0.7f -> FastOutSlowInEasing.transform((phase - .5f) / .2f)
    phase > .7f -> 1f - FastOutSlowInEasing.transform((phase - .7f) / .3f)
    else -> 0f
}
