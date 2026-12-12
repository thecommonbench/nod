package app.nod

import app.nod.ui.Mood
import app.nod.ui.Pose
import app.nod.ui.logoPoseAt
import app.nod.ui.paced
import app.nod.ui.poseAt
import app.nod.ui.stillFor
import org.junit.Assert.assertEquals
import org.junit.Test

class FaceMotionTest {
    @Test fun `calm nods within a second and blinks later`() {
        assertEquals(3.2f, poseAt(Mood.Calm, 850).y, .001f)
        assertEquals(.1f, poseAt(Mood.Calm, 3500).eyesOpen, .001f)
    }

    @Test fun `suspicious glances left then right`() {
        assertEquals(-3.4f, poseAt(Mood.Suspicious, 1080).look, .001f)
        assertEquals(3.4f, poseAt(Mood.Suspicious, 2340).look, .001f)
    }

    @Test fun `the logo is a dot, then a nodding face, then a dot again`() {
        assertEquals(0f, logoPoseAt(500, rare = false).awake, .001f)
        assertEquals(1f, logoPoseAt(1750, rare = false).awake, .001f)
        assertEquals(5f, logoPoseAt(1750, rare = false).y, .001f)
        assertEquals(Pose(awake = 0f), logoPoseAt(6000, rare = false))
    }

    @Test fun `a rare logo rests for 18 seconds`() {
        for (age in 0L..18_000L step 100) assertEquals(Pose(awake = 0f), logoPoseAt(age, rare = true))
        assertEquals(1f, logoPoseAt(18_500, rare = true).awake, .001f)
    }

    @Test fun `a still face sleeps until just before its next move`() {
        val rare = { age: Long -> logoPoseAt(age, rare = true) }
        assertEquals(18_000L, stillFor(0, rare))
        assertEquals(0L, stillFor(18_200, rare))
        // Between the last nod and the blink.
        assertEquals(1_300L, stillFor(2_000) { poseAt(Mood.Calm, it) })
    }

    @Test fun `a face moves twice, then once every half minute`() {
        val period = Mood.Calm.period
        assertEquals(9_000L, paced(9_000, period))
        for (age in 10_000L..35_000L step 500) assertEquals(0L, paced(age, period))
        assertEquals(850L, paced(35_850, period))
        assertEquals(0L, paced(40_000, period))
    }
}
