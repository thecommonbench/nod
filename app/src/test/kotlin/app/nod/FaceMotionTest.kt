package app.nod

import app.nod.ui.Mood
import app.nod.ui.Pose
import app.nod.ui.poseAt
import org.junit.Assert.assertEquals
import org.junit.Test

class FaceMotionTest {
    @Test fun `calm blinks at 96 percent of 6 seconds`() {
        assertEquals(1f, poseAt(Mood.Calm, 3000, 0).eyesOpen, .001f)
        assertEquals(.12f, poseAt(Mood.Calm, 5760, 0).eyesOpen, .001f)
    }

    @Test fun `suspicious glances left then right`() {
        assertEquals(-3.4f, poseAt(Mood.Suspicious, 1080, 0).x, .001f)
        assertEquals(3.4f, poseAt(Mood.Suspicious, 2340, 0).x, .001f)
    }

    @Test fun `happy bounces once then rests smiling`() {
        assertEquals(-1.6f, poseAt(Mood.Happy, 0, 320).y, .001f)
        assertEquals(Pose(), poseAt(Mood.Happy, 0, 60_000))
    }
}
