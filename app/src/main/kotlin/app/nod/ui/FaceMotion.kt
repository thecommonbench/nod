package app.nod.ui

import androidx.compose.animation.core.Ease
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.Easing
import androidx.compose.ui.util.lerp

enum class Mood { Calm, Suspicious, OnGuard, Sad, Happy }

// The defaults are the resting face, shown when the phone asks for reduced motion.
internal data class Pose(
    val x: Float = 0f,
    val y: Float = 0f,
    val tilt: Float = 0f,
    val eyesOpen: Float = 1f,
    val squash: Float = 1f,
    val mouth: Float = 1f,
)

// Plays CSS-style keyframes (fraction of the period to value, from 0 to 1) at one moment in time.
internal fun track(millis: Long, period: Int, easing: Easing, vararg keys: Pair<Float, Float>): Float {
    val at = (millis % period) / period.toFloat()
    val next = keys.indexOfFirst { it.first > at }
    val (start, from) = keys[next - 1]
    val (end, to) = keys[next]
    return lerp(from, to, easing.transform((at - start) / (end - start)))
}

// Loops follow the shared clock so every face on screen moves in step; one-off moves follow the face's own age.
internal fun poseAt(mood: Mood, clock: Long, age: Long, nods: Boolean = true) = when (mood) {
    Mood.Calm if !nods -> Pose(
        y = track((age - 900).coerceIn(0, 1199), 1200, EaseInOut, 0f to 0f, .35f to -2.4f, .7f to -2.4f, 1f to 0f),
        eyesOpen = blink(clock),
    )
    Mood.Calm -> Pose(
        y = track(clock, 9000, EaseInOut, 0f to 0f, .84f to 0f, .88f to 2f, .92f to -.5f, .95f to 1f, 1f to 0f),
        tilt = track(clock, 9000, EaseInOut, 0f to 0f, .84f to 0f, .88f to -3f, .92f to 0f, 1f to 0f),
        eyesOpen = blink(clock),
    )
    Mood.Suspicious -> Pose(
        x = track(clock, 3600, EaseInOut, 0f to 0f, .1f to 0f, .2f to -3.4f, .42f to -3.4f, .54f to 3.4f, .78f to 3.4f, .88f to 0f, 1f to 0f),
    )
    Mood.OnGuard -> Pose(
        x = track(clock, 2800, EaseInOut, 0f to 0f, .7f to 0f, .74f to -.8f, .78f to .8f, .82f to -.5f, .86f to 0f, 1f to 0f),
        squash = track(clock, 2800, EaseInOut, 0f to 1f, .7f to 1f, .74f to .92f, .78f to .92f, .82f to 1f, 1f to 1f),
    )
    Mood.Sad -> Pose(
        y = track(clock, 4400, EaseInOut, 0f to 0f, .45f to 1.2f, .75f to 1.2f, 1f to 0f),
        mouth = mouthDrawn(age, 800),
    )
    Mood.Happy -> Pose(
        y = track(age.coerceAtMost(1599), 1600, EaseInOut, 0f to 0f, .2f to -1.6f, .38f to .4f, .55f to 0f, 1f to 0f),
        mouth = mouthDrawn(age, 600),
    )
}

private fun blink(clock: Long) = track(clock, 6000, Ease, 0f to 1f, .93f to 1f, .96f to .12f, 1f to 1f)

private fun mouthDrawn(age: Long, duration: Int) = EaseOut.transform(((age - 300f) / duration).coerceIn(0f, 1f))
