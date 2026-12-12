package app.nod.ui

import android.animation.ValueAnimator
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle

// All geometry uses the logo's own 32-unit grid, so numbers match design/brand/faces.html.
private const val Grid = 32f
private val Middle = Offset(16f, 16f)
private val Neck = Offset(16f, 12.8f)
private val HappyEye = path("M8.8 14.2c.6-4 5.2-4 5.8 0")
private val Smile = path("M11.4 20.2c1.4 2.1 3 3.1 4.6 3.1s3.2-1 4.6-3.1")
private val Frown = path("M13.2 24.4c.8-1 1.7-1.5 2.8-1.5s2 .5 2.8 1.5")

private fun path(svg: String) = PathParser().parsePathString(svg).toPath()

// Equal poses don't redraw, so a resting face costs no drawing. The loop stops when the screen isn't visible.
@Composable
private fun animatedPose(mood: Mood, nods: Boolean): State<Pose> {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val pose = remember(mood) { mutableStateOf(if (ValueAnimator.areAnimatorsEnabled()) poseAt(mood, 0, 0, nods) else Pose()) }
    LaunchedEffect(pose, lifecycle) {
        val born = withInfiniteAnimationFrameMillis { it }
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (ValueAnimator.areAnimatorsEnabled()) withInfiniteAnimationFrameMillis { pose.value = poseAt(mood, it, it - born, nods) }
            pose.value = Pose()
        }
    }
    return pose
}

// Decorative: the text beside the face always says the same thing, so TalkBack skips it.
// Without nods, a calm face glances up once and then only blinks.
// Set onRaised when the face sits on a raised button, where its colours swap to stay visible.
@Composable
fun NodFace(mood: Mood, size: Dp, modifier: Modifier = Modifier, onRaised: Boolean = false, nods: Boolean = true) {
    val colors = Nod.colors
    val face = if (onRaised) colors.onRaised else colors.raised
    val eyes = if (onRaised) colors.raised else colors.onRaised
    val pose by animatedPose(mood, nods)
    Canvas(modifier.size(size)) {
        scale(this.size.width / Grid, Offset.Zero) {
            drawRoundRect(face, size = Size(Grid, Grid), cornerRadius = CornerRadius(10f))
            withTransform({
                translate(pose.x, pose.y)
                rotate(pose.tilt, Neck)
                scale(1f, pose.squash, Middle)
            }) { drawFeatures(mood, pose, face, eyes) }
        }
    }
}

private fun DrawScope.drawFeatures(mood: Mood, pose: Pose, face: Color, eyes: Color) {
    // The face is symmetric, so the right eye is the left one mirrored.
    for (side in listOf(1f, -1f)) scale(side, 1f, Middle) {
        when (mood) {
            Mood.Calm, Mood.Suspicious -> scale(1f, pose.eyesOpen, Middle) { drawEye(eyes, Offset(8.8f, 11f), Size(5.2f, 10f)) }
            Mood.OnGuard -> {
                drawEye(eyes, Offset(8.5f, 11.4f), Size(5.8f, 10f))
                drawLid(face, Offset(11.4f, 14.4f), 30f)
            }
            Mood.Sad -> {
                drawEye(eyes, Offset(9.2f, 12.8f), Size(5.2f, 7.6f))
                drawLid(face, Offset(11.8f, 14.9f), -22f)
            }
            Mood.Happy -> drawPath(HappyEye, eyes, style = Stroke(3.2f, cap = StrokeCap.Round))
        }
    }
    if (mood == Mood.Sad) drawMouth(Frown, eyes, 2.2f, pose.mouth)
    if (mood == Mood.Happy) drawMouth(Smile, eyes, 2.8f, pose.mouth)
}

private fun DrawScope.drawEye(color: Color, at: Offset, size: Size) = drawRoundRect(color, at, size, CornerRadius(size.width / 2))

// A lid is a face-coloured block that cuts the top off an eye; its bottom centre is the pivot.
private fun DrawScope.drawLid(color: Color, pivot: Offset, degrees: Float) =
    rotate(degrees, pivot) { drawRect(color, pivot - Offset(6f, 9f), Size(12f, 9f)) }

private fun DrawScope.drawMouth(path: Path, color: Color, width: Float, drawn: Float) {
    val measure = PathMeasure().apply { setPath(path, false) }
    val part = Path().also { measure.getSegment(0f, measure.length * drawn, it) }
    drawPath(part, color, style = Stroke(width, cap = StrokeCap.Round))
}
