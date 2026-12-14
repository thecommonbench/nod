package app.nod.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.nod.R
import app.nod.app
import kotlinx.coroutines.delay

// The face is drawn on a 32-unit grid.
private const val Grid = 32f
private val Middle = Offset(16f, 16f)
private val EyeLine = Offset(16f, 15f)
private val Chin = Offset(16f, 30f)
private val HappyEye = path("M7.6 17.4c.9-5.4 6-5.4 6.9 0")

// The logo has its own grid: n, a dot for the o, and d. The letters leave the middle so they can slide apart.
private val LogoGrid = Size(36f, 24f)

private val N = path("M6.4 20V12.4M6.4 15.2C6.4 13.2 7.6 12.3 9.1 12.3S11.8 13.2 11.8 15.2V20")
private val D = path("M30.8 7.2V20M30.8 16.4A3.5 3.5 0 1 1 23.8 16.4A3.5 3.5 0 1 1 30.8 16.4Z")

private fun path(svg: String) = PathParser().parsePathString(svg).toPath()

// Even asking for a frame keeps the phone busy, so a face that is still sleeps until its next move. The loop stops when the screen isn't visible.
@Composable
private fun animatedPose(key: Any, rest: Pose, at: (Long) -> Pose): State<Pose> {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val pose = remember(key) { mutableStateOf(at(0)) }
    LaunchedEffect(pose, lifecycle) {
        // Not ValueAnimator.areAnimatorsEnabled(): it can say no on phones where the setting was never touched.
        val motion = coroutineContext[MotionDurationScale]
        val born = withInfiniteAnimationFrameMillis { it }
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (motion?.scaleFactor != 0f) {
                val age = withInfiniteAnimationFrameMillis { it - born }
                pose.value = at(age)
                // Fast screens refresh 120 times a second; skipping every other one looks the same.
                delay(stillFor(age, at).coerceAtLeast(8))
            }
            pose.value = rest
        }
    }
    return pose
}

// Decorative: the text beside the face always says the same thing, so TalkBack skips it.
// While protection is paused every face is sad and grey, wherever it is.
@Composable
internal fun NodFace(mood: Mood, size: Dp, modifier: Modifier = Modifier, pose: (() -> Pose)? = null) {
    val paused = LocalContext.current.app.prefs.paused
    val shown = if (paused) Mood.Sad else mood
    val animated = if (pose == null) animatedPose(shown, Pose()) { poseAt(shown, paced(it, shown.period)) } else null
    val color by animateColorAsState(if (paused) Nod.colors.brandOff else Nod.colors.brand)
    Canvas(modifier.size(size)) {
        scale(this.size.width / Grid, Offset.Zero) { drawFace(shown, pose?.invoke() ?: checkNotNull(animated).value, color) }
    }
}

// The name, whose o is a plain dot most of the time and now and then turns into the face. It stays a sad face while paused.
@Composable
fun NodLogo(height: Dp, modifier: Modifier = Modifier, letters: Color = Nod.colors.text, rare: Boolean = false) {
    val name = stringResource(R.string.app_name)
    val paused = LocalContext.current.app.prefs.paused
    val pose by animatedPose(paused, Pose(awake = if (paused) 1f else 0f)) {
        when {
            paused -> if (rare) Pose() else poseAt(Mood.Sad, paced(it, Mood.Sad.period))
            // A rare logo has its own long rest.
            rare -> logoPoseAt(it, rare = true)
            else -> logoPoseAt(paced(it, LogoPeriod), rare = false)
        }
    }
    // Keeps the face from popping in or out when protection is switched.
    val held by animateFloatAsState(if (paused) 1f else 0f, tween(400))
    val color by animateColorAsState(if (paused) Nod.colors.brandOff else Nod.colors.brand)
    Canvas(modifier.size(height * LogoGrid.width / LogoGrid.height, height).semantics { contentDescription = name }) {
        val awake = maxOf(pose.awake, held)
        scale(size.height / LogoGrid.height, Offset.Zero) {
            val line = Stroke(2.4f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            translate(-3.6f * awake) { drawPath(N, letters, style = line) }
            translate(3.6f * awake) { drawPath(D, letters, style = line) }
            // The dot rests just below the line and rises as it grows.
            val radius = lerp(3.6f, 7.2f, awake)
            withTransform({
                translate(18f - radius, lerp(17.6f, 13.6f, awake) - radius)
                scale(radius * 2 / Grid, Offset.Zero)
            }) { drawFace(if (paused) Mood.Sad else Mood.Calm, pose.copy(eyesOpen = pose.eyesOpen * awake), color) }
        }
    }
}

private fun DrawScope.drawFace(mood: Mood, pose: Pose, color: Color) = withTransform({
    translate(top = pose.y)
    rotate(pose.tilt, Chin)
}) {
    drawCircle(color, Grid / 2, Middle)
    // The face is symmetric, so the right eye is the left one mirrored.
    for (side in listOf(1f, -1f)) withTransform({
        translate(pose.look)
        scale(side, pose.eyesOpen, EyeLine)
    }) {
        when (mood) {
            Mood.Calm, Mood.Suspicious -> drawEye(Offset(8.4f, 9.8f), Size(5.4f, 10.4f))
            Mood.OnGuard -> {
                drawEye(Offset(7.8f, 10.4f), Size(6.2f, 10f))
                drawLid(color, Offset(11f, 14f), 26f)
            }
            Mood.Sad -> {
                drawEye(Offset(8.2f, 13f), Size(5.6f, 9f))
                drawLid(color, Offset(11f, 16f), -22f)
            }
            Mood.Happy -> drawPath(HappyEye, Color.White, style = Stroke(3.2f, cap = StrokeCap.Round))
        }
    }
}

private fun DrawScope.drawEye(at: Offset, size: Size) = drawRoundRect(Color.White, at, size, CornerRadius(size.width / 2))

// A lid is a face-coloured block that cuts the top off an eye; its bottom centre is the pivot.
private fun DrawScope.drawLid(color: Color, pivot: Offset, degrees: Float) =
    rotate(degrees, pivot) { drawRect(color, pivot - Offset(5f, 5f), Size(10f, 5f)) }
