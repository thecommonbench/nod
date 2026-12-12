package app.nod

import app.nod.call.Decision
import app.nod.call.Handling.Block
import app.nod.call.Handling.Mute
import app.nod.call.Handling.Ring
import app.nod.call.Tag
import app.nod.call.Verdict
import app.nod.call.decide
import app.nod.call.normalize
import org.junit.Assert.assertEquals
import org.junit.Test

private const val Mobile = "8765432109"
private const val Abroad = "+447700900123"
private const val Bank = "1600123456"
private const val Promo = "1402201188"

class RulesTest {
    private fun check(
        number: String?,
        level: Level = Level.MuteScams,
        extras: Set<Extra> = level.extras,
        reported: Boolean = false,
        tag: Tag? = null,
        calledJustNow: Boolean = false,
        hour: Int = 12,
        expecting: Boolean = false,
    ) = decide(number, reported, tag, calledJustNow, level, extras, hour, expecting)

    @Test fun `one spelling per number`() {
        listOf("+91 87654 32109", "918765432109", "08765432109", "8765432109", "0091 8765432109").forEach { assertEquals(Mobile, normalize(it)) }
        listOf("+44 7700 900123", "00447700900123").forEach { assertEquals(Abroad, normalize(it)) }
        assertEquals(Bank, normalize("+911600123456"))
    }

    @Test fun `label only lets everything ring`() {
        listOf(Mobile, Abroad, Bank, Promo, null).forEach { assertEquals(Ring, check(it, Level.Label).handling) }
        assertEquals(Decision(Verdict.LikelyScam, Ring), check(Mobile, Level.Label, reported = true))
    }

    @Test fun `mute scams silences scams and calls from abroad only`() {
        assertEquals(Decision(Verdict.LikelyScam, Mute), check(Mobile, reported = true))
        assertEquals(Decision(Verdict.Suspicious, Mute), check(Abroad))
        assertEquals(Decision(Verdict.Unknown, Ring), check(Mobile))
        assertEquals(Decision(Verdict.Unknown, Ring), check(null))
        assertEquals(Decision(Verdict.Promotion, Ring), check(Promo))
        assertEquals(Decision(Verdict.Verified, Ring), check(Bank))
    }

    @Test fun `mute unknowns silences all but verified lines`() {
        listOf(Mobile, Abroad, Promo, null).forEach { assertEquals(Mute, check(it, Level.MuteUnknowns).handling) }
        assertEquals(Ring, check(Bank, Level.MuteUnknowns).handling)
    }

    @Test fun `quiet nights run from 10 pm to 7 am and spare verified lines`() {
        listOf(22, 0, 6).forEach { assertEquals(Mute, check(Mobile, hour = it).handling) }
        listOf(21, 7).forEach { assertEquals(Ring, check(Mobile, hour = it).handling) }
        assertEquals(Ring, check(Bank, hour = 3).handling)
    }

    @Test fun `repeat calls ring even at night and keep warnings`() {
        assertEquals(Decision(Verdict.Urgent, Ring), check(Mobile, Level.MuteUnknowns, calledJustNow = true, hour = 3))
        assertEquals(Decision(Verdict.Suspicious, Ring), check(Abroad, calledJustNow = true))
        assertEquals(Decision(Verdict.Suspicious, Mute), check(Abroad, extras = emptySet(), calledJustNow = true))
    }

    @Test fun `waiting for a call lets all but blocked numbers ring`() {
        listOf(Mobile, Abroad, Promo, null).forEach { assertEquals(Ring, check(it, Level.MuteUnknowns, hour = 3, expecting = true).handling) }
        assertEquals(Block, check(Mobile, tag = Tag.Scam, expecting = true).handling)
    }

    @Test fun `tags beat every other rule`() {
        assertEquals(Decision(Verdict.Blocked, Block), check(Mobile, tag = Tag.LoanAgent, calledJustNow = true))
        assertEquals(Decision(Verdict.Safe, Ring), check(Abroad, Level.MuteUnknowns, tag = Tag.Fine, hour = 3))
    }

    @Test fun `series need the full ten digits`() {
        assertEquals(Verdict.Unknown, check("1600").verdict)
        assertEquals(Verdict.Suspicious, check("+16001234567").verdict)
    }
}
