package app.nod.ui

import androidx.compose.animation.core.Ease
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.Easing
import androidx.compose.ui.util.lerp

// The period is how many milliseconds its moves take.
enum class Mood(val period: Int) { Calm(5000), Suspicious(3600), OnGuard(2800), Sad(4400), Happy(4000) }

const val LogoPeriod = 7000

// The defaults are the resting face, shown when the phone asks for reduced motion.
internal data class Pose(
    // These move the whole head.
    val y: Float = 0f,
    val tilt: Float = 0f,
    // These move only what is on it.
    val look: Float = 0f,
    val eyesOpen: Float = 1f,
    // In the logo, 0 is the plain dot and 1 is the face.
    val awake: Float = 1f,
)

// Plays CSS-style keyframes (fraction of the period to value, from 0 to 1) at one moment in time.
internal fun track(millis: Long, period: Int, easing: Easing, vararg keys: Pair<Float, Float>): Float {
    val at = (millis % period) / period.toFloat()
    val next = keys.indexOfFirst { it.first > at }
    val (start, from) = keys[next - 1]
    val (end, to) = keys[next]
    // Blending two equal values can round to something slightly different, which would redraw a still face.
    if (from == to) return from
    return lerp(from, to, easing.transform((at - start) / (end - start)))
}

private const val Rest = 30_000L

// Moving all the time drains the battery, so a face makes its moves twice when it appears and then once every half minute.
internal fun paced(age: Long, period: Int): Long {
    if (age < period * 2) return age
    return maxOf(0, (age - period * 2) % Rest - (Rest - period))
}

// How long the pose stays as it is, to within one step.
internal fun stillFor(age: Long, at: (Long) -> Pose): Long {
    val now = at(age)
    var still = 0L
    while (still < 20_000 && at(age + still + 20) == now) still += 20
    return still
}

// Moves start soon after a face appears, so they are seen even on a short visit.
internal fun poseAt(mood: Mood, age: Long) = when (mood) {
    Mood.Calm -> Pose(
        y = track(age, mood.period, EaseInOut, 0f to 0f, .1f to 0f, .17f to 3.2f, .24f to -.8f, .31f to 2.2f, .4f to 0f, 1f to 0f),
        tilt = track(age, mood.period, EaseInOut, 0f to 0f, .1f to 0f, .17f to -7f, .24f to 0f, .31f to -4f, .4f to 0f, 1f to 0f),
        eyesOpen = track(age, mood.period, Ease, 0f to 1f, .66f to 1f, .7f to .1f, .74f to 1f, 1f to 1f),
    )
    Mood.Suspicious -> Pose(
        tilt = track(age, mood.period, EaseInOut, 0f to 0f, .1f to 0f, .2f to -5f, .42f to -5f, .54f to 5f, .78f to 5f, .88f to 0f, 1f to 0f),
        look = track(age, mood.period, EaseInOut, 0f to 0f, .1f to 0f, .2f to -3.4f, .42f to -3.4f, .54f to 3.4f, .78f to 3.4f, .88f to 0f, 1f to 0f),
    )
    // Shakes its head, as if to say no.
    Mood.OnGuard -> Pose(
        tilt = track(age, mood.period, EaseInOut, 0f to 0f, .2f to 0f, .28f to -6f, .36f to 6f, .44f to -4f, .52f to 0f, 1f to 0f),
        eyesOpen = track(age, mood.period, EaseInOut, 0f to 1f, .2f to 1f, .28f to .75f, .44f to .75f, .56f to 1f, 1f to 1f),
    )
    Mood.Sad -> Pose(
        y = track(age, mood.period, EaseInOut, 0f to 0f, .4f to 2.4f, .7f to 2.4f, 1f to 0f),
        tilt = track(age, mood.period, EaseInOut, 0f to 0f, .4f to 6f, .7f to 6f, 1f to 0f),
    )
    Mood.Happy -> Pose(
        y = track(age, mood.period, EaseInOut, 0f to 0f, .1f to -3.4f, .19f to .8f, .28f to -1.6f, .36f to 0f, 1f to 0f),
    )
}

// The logo's dot wakes up as a face, nods twice, blinks and becomes a dot again. A rare logo only looks out for a moment.
internal fun logoPoseAt(age: Long, rare: Boolean) = if (rare) {
    Pose(
        eyesOpen = track(age, 20_000, Ease, 0f to 1f, .94f to 1f, .95f to .1f, .96f to 1f, 1f to 1f),
        awake = track(age, 20_000, EaseInOut, 0f to 0f, .9f to 0f, .925f to 1f, .97f to 1f, 1f to 0f),
    )
} else {
    Pose(
        y = track(age, LogoPeriod, EaseInOut, 0f to 0f, .19f to 0f, .25f to 5f, .31f to -1.5f, .37f to 4f, .44f to 0f, 1f to 0f),
        tilt = track(age, LogoPeriod, EaseInOut, 0f to 0f, .19f to 0f, .25f to -8f, .31f to 0f, .37f to -5f, .44f to 0f, 1f to 0f),
        eyesOpen = track(age, LogoPeriod, Ease, 0f to 1f, .52f to 1f, .55f to .1f, .58f to 1f, 1f to 1f),
        awake = track(age, LogoPeriod, EaseInOut, 0f to 0f, .1f to 0f, .17f to 1f, .64f to 1f, .71f to 0f, 1f to 0f),
    )
}
