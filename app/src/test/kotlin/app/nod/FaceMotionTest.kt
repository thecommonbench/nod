package app.nod

import app.nod.ui.Mood
import app.nod.ui.Pose
import app.nod.ui.logoPoseAt
import app.nod.ui.poseAt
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
}
