package app.nod

import app.nod.call.CallRecord
import app.nod.call.Handling
import app.nod.call.Verdict
import app.nod.home.Filter
import app.nod.home.byDay
import app.nod.home.hasNumber
import app.nod.home.inLast
import app.nod.home.matches
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class SummaryTest {
    private val india = ZoneId.of("Asia/Kolkata")
    private fun call(at: String, verdict: Verdict = Verdict.Unknown, handling: Handling = Handling.Ring) =
        CallRecord("8765432109", Instant.parse(at).toEpochMilli(), verdict, handling, firstCall = true)

    @Test fun `days start at midnight in the phone's time zone`() {
        val calls = listOf(call("2026-12-11T18:31:00Z"), call("2026-12-11T18:29:00Z"))
        assertEquals(listOf(LocalDate.of(2026, 12, 12), LocalDate.of(2026, 12, 11)), calls.byDay(india).keys.toList())
    }

    @Test fun `the period drops older calls`() {
        val now = Instant.parse("2026-12-12T00:00:00Z").toEpochMilli()
        assertEquals(1, listOf(call("2026-12-06T00:00:00Z"), call("2026-12-04T00:00:00Z")).inLast(7, now).size)
    }

    @Test fun `a suspicious call that rang counts as a scam but not as muted`() {
        val call = call("2026-12-11T00:00:00Z", Verdict.Suspicious)
        assertEquals(listOf(Filter.All, Filter.Scams), Filter.entries.filter { it.matches(call) })
    }

    @Test fun `search finds a number however it is typed`() {
        val local = call("2026-12-11T00:00:00Z")
        listOf("8765432109", "+91 87654 32109", "087654", "32109").forEach { assertEquals(it, true, local.hasNumber(it)) }
        listOf("", "bank", "99999").forEach { assertEquals(it, false, local.hasNumber(it)) }
        assertEquals(true, local.copy(number = "+447700900123").hasNumber("+44 7700"))
        assertEquals(false, local.copy(number = null).hasNumber("1"))
    }
}
