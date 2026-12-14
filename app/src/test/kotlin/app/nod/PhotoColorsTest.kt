package app.nod

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import app.nod.phone.avatarColors
import app.nod.phone.nameColors
import app.nod.phone.photoColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoColorsTest {
    private val side = 16

    private fun plain(color: Color) = photoColors(IntArray(side * side) { color.toArgb() }, side)

    @Test
    fun `the screen takes the photo's colour`() {
        val blue = plain(Color(0xFF3A7BD5)).top
        assertTrue(blue.blue > blue.green && blue.green > blue.red)
        val green = plain(Color(0xFF3E9B4F)).top
        assertTrue(green.green > green.blue && green.green > green.red)
    }

    @Test
    fun `the rim wins over the middle`() {
        val photo = IntArray(side * side) { if (it % side in 5..10 && it / side in 5..10) 0xFFD08050.toInt() else 0xFF3A7BD5.toInt() }
        assertTrue(photoColors(photo, side).top.run { blue > red })
    }

    @Test
    fun `red and amber photos never look like a warning`() {
        val red = plain(Color.Red).light
        assertEquals(red, plain(Color(0xFFFFB000)).light)
        assertTrue(red.green > red.red * .45f)
    }

    @Test
    fun `people without a photo keep their own colour`() {
        assertEquals(nameColors("Amma").top, nameColors("Amma").top)
        val names = ('A'..'Z').map { nameColors("$it") }
        assertTrue(names.map { it.top }.toSet().size == 5)
        names.forEach { assertTrue(1.05f / (it.light.luminance() + .05f) > 4f) }
    }

    @Test
    fun `letters stay readable on every circle`() {
        for (dark in listOf(true, false)) for (name in 'A'..'Z') {
            val (low, high) = avatarColors("$name", dark).run { listOf(tint.luminance(), text.luminance()).sorted() }
            assertTrue("$name", (high + .05f) / (low + .05f) > 4.5f)
        }
    }

    @Test
    fun `grey photos stay grey`() = listOf(Color.White, Color.Gray, Color.Black).forEach {
        val top = plain(it).top
        assertEquals(top.red, top.blue, .01f)
    }

    @Test
    fun `white words stay readable on every colour`() {
        for (hue in 0 until 360 step 5) {
            val colors = plain(Color.hsv(hue.toFloat(), 1f, 1f))
            assertTrue("$hue", 1.05f / (colors.light.luminance() + .05f) > 4f)
            assertTrue("$hue", 1.05f / (colors.top.luminance() + .05f) > 8f)
        }
    }
}
