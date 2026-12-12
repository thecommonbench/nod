package app.nod

import app.nod.call.searchForms
import app.nod.phone.CallRow
import app.nod.phone.Contact
import app.nod.phone.Kind
import app.nod.phone.LoggedCall
import app.nod.phone.Search
import app.nod.phone.byDay
import app.nod.phone.byNumber
import app.nod.phone.inRows
import app.nod.phone.matchIn
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PeopleTest {
    private val ravi = Contact(1, "Anand Ravi", null, false, listOf("+91 98400 12345", "044 2345 6789"))

    @Test
    fun `the keypad finds a name from the start of any word`() {
        assertTrue(Search("7284").findsByKeys(ravi))
        assertTrue(Search("26263").findsByKeys(ravi))
        assertFalse(Search("284").findsByKeys(ravi))
        assertFalse(Search("").findsByKeys(ravi))
    }

    @Test
    fun `a number is found however it is spelled`() {
        listOf("98400", "09840012345", "919840012345", "+9198400").forEach { assertTrue(it, Search(it).findsByKeys(ravi)) }
        assertTrue(Search("98400 12").finds(ravi))
        assertTrue(Search("ravi").finds(ravi))
        assertFalse(Search("kumar").finds(ravi))
    }

    @Test
    fun `the keypad keeps service codes and contacts with no number out of speed dial`() {
        assertFalse(Search("*7284#").findsByKeys(ravi))
        assertFalse(Search("7284").findsByKeys(ravi.copy(numbers = emptyList())))
    }

    @Test
    fun `a call can be matched by its normalized number and returned as originally dialled`() {
        val entry = call(1, "044 2345 6789", 25)
        assertEquals("4423456789", entry.number)
        assertEquals("044 2345 6789", entry.dialString)
    }

    @Test
    fun `callers are matched to contacts saved in any spelling`() {
        assertEquals(setOf("9840012345", "4423456789"), listOf(ravi).byNumber().keys)
    }

    @Test
    fun `repeated calls share a row only on the same day and of the same kind`() {
        val calls = listOf(call(1, "1", 25), call(2, "1", 24), call(3, "1", 23), call(4, "2", 22), call(5, "1", 21), call(6, "1", 20, Kind.Missed))
        assertEquals(listOf(listOf(1L, 2L), listOf(3L), listOf(4L), listOf(5L), listOf(6L)), calls.inRows { it / 24 }.map { row -> row.map { it.id } })
    }

    private fun call(id: Long, number: String, at: Long, kind: Kind = Kind.Incoming) = LoggedCall(id, number, kind, at, 0)

    @Test
    fun `search marks the part of a title that matched`() {
        assertEquals(6..9, matchIn("Anand Ravi", "ravi"))
        val number = "+91 98400 12345"
        listOf("9840012", "09840012").forEach { assertEquals("98400 12", number.substring(matchIn(number, it)!!)) }
        assertEquals(null, matchIn("Anand Ravi", "98400"))
    }

    @Test
    fun `letters search names only`() {
        assertFalse(Search("flat 2").finds(ravi))
        assertFalse(Search("2b").finds(ravi))
    }

    @Test
    fun `each day gets a heading and its rows know the card's ends`() {
        val day = LocalDate.of(2026, 12, 12)
        val rows = listOf(row(1, day), row(2, day), row(3, day.minusDays(1))).byDay()
        assertEquals(listOf("day", "first", "last", "day", "first last"), rows.map { if (it is CallRow) listOfNotNull("first".takeIf { _ -> it.first }, "last".takeIf { _ -> it.last }).joinToString(" ") else "day" })
    }

    @Test
    fun `calls are found by name or by any spelling of the number`() {
        val call = row(1, LocalDate.of(2026, 12, 12)).copy(title = "Anand Ravi", searchNumbers = searchForms("9840012345"))
        listOf("ravi", "84 001", "098400", "+91 98400").forEach { assertTrue(it, Search(it).finds(call)) }
        listOf("kumar", "84 002", "2b").forEach { assertFalse(it, Search(it).finds(call)) }
    }

    private fun row(id: Long, day: LocalDate) = CallRow(id, "", "", null, null, Kind.Incoming, id, day, 1, false, null, null, emptyList())
}
