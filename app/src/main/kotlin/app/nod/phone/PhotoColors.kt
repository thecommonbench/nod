package app.nod.phone

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import app.nod.ui.RingColors
import app.nod.ui.ToneColors
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

private const val Bins = 24

// The call screen's colours for a square photo, so the photo and the screen belong together.
internal fun photoColors(pixels: IntArray, side: Int): RingColors {
    val x = FloatArray(Bins)
    val y = FloatArray(Bins)
    var total = 0f
    pixels.forEachIndexed { i, pixel ->
        val red = (pixel shr 16 and 255) / 255f
        val green = (pixel shr 8 and 255) / 255f
        val blue = (pixel and 255) / 255f
        val most = maxOf(red, green, blue)
        val chroma = most - minOf(red, green, blue)
        // The rim counts most, because that is where the photo meets the screen.
        val reach = hypot((i % side + .5f) / side - .5f, (i / side + .5f) / side - .5f) * 2
        val weight = .2f + reach * reach
        total += weight
        if (chroma == 0f) return@forEachIndexed
        val hue = when (most) {
            red -> (green - blue) / chroma
            green -> 2 + (blue - red) / chroma
            else -> 4 + (red - green) / chroma
        }.mod(6f) / 6
        val bin = (hue * Bins).toInt().coerceAtMost(Bins - 1)
        x[bin] += cos(hue * 2 * PI).toFloat() * chroma * weight
        y[bin] += sin(hue * 2 * PI).toFloat() * chroma * weight
    }
    // Neighbours count together, so one colour on the line between two bins isn't split.
    fun near(sums: FloatArray, bin: Int) = sums[(bin + Bins - 1) % Bins] + sums[bin] + sums[(bin + 1) % Bins]
    val main = (0 until Bins).maxBy { hypot(near(x, it), near(y, it)) }
    val hue = Math.toDegrees(atan2(near(y, main), near(x, main)).toDouble()).toFloat().mod(360f)
    // A grey photo gives a grey screen, and a vivid one stops short of neon.
    val strength = (hypot(near(x, main), near(y, main)) / total * 2.5f).coerceAtMost(.8f)
    // Red and amber mean a warning on this screen, so they become the usual warm brown.
    val safe = if (hue > 330f || hue < 60f) 21f else hue
    return contactColors(safe, strength)
}

// Moss, teal, blue, violet and plum. Red and amber are for warnings, and indigo and bright green for unknown and verified callers.
private val Hues = listOf(95f, 180f, 207f, 268f, 308f)

// Without a photo, everyone keeps a colour of their own, so a familiar caller can be told by it.
internal fun nameColors(name: String) = contactColors(hueOf(name), .75f)

// The same colour for the person's circle in lists.
internal fun avatarColors(name: String, dark: Boolean) = hueOf(name).let {
    if (dark) ToneColors(Color.hsv(it, .58f, .3f), Color.hsv(it, .35f, .95f)) else ToneColors(Color.hsv(it, .13f, .97f), Color.hsv(it, .75f, .42f))
}

private fun hueOf(name: String) = Hues[name.hashCode().mod(Hues.size)]

internal fun initial(name: String) = name.firstOrNull { it.isLetter() }?.uppercase() ?: "#"

// Holds the screen neutral until a photo has loaded.
internal val PlainColors = contactColors(0f, 0f)

private fun contactColors(hue: Float, strength: Float) = RingColors(
    top = deep(hue, strength, .48f, .07f),
    bottom = deep(hue, strength, .16f, .015f),
    light = deep(hue, strength * .8f, .78f, .2f),
    ink = Color.hsv(hue, strength * .7f, 1f),
    contact = true,
)

// Yellow and green look far brighter than blue, so each colour is dimmed until white words are easy to read on it.
private fun deep(hue: Float, saturation: Float, value: Float, brightest: Float): Color {
    val color = Color.hsv(hue, saturation, value)
    val luminance = color.luminance()
    return if (luminance <= brightest) color else Color.hsv(hue, saturation, value * sqrt(brightest / luminance))
}
