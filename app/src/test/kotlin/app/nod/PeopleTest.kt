package app.nod

import app.nod.phone.Contact
import app.nod.phone.Kind
import app.nod.phone.LoggedCall
import app.nod.phone.byNumber
import app.nod.phone.inRows
import app.nod.phone.matchesKeys
import app.nod.phone.matchesText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PeopleTest {
    private val ravi = Contact(1, "Anand Ravi", null, false, listOf("+91 98400 12345", "044 2345 6789"))

    @Test
    fun `the keypad finds a name from the start of any word`() {
        assertTrue(ravi.matchesKeys("7284"))
        assertTrue(ravi.matchesKeys("26263"))
        assertFalse(ravi.matchesKeys("284"))
        assertFalse(ravi.matchesKeys(""))
    }

    @Test
    fun `a number is found however it is spelled`() {
        listOf("98400", "09840012345", "919840012345", "+9198400").forEach { assertTrue(it, ravi.matchesKeys(it)) }
        assertTrue(ravi.matchesText("98400 12"))
        assertTrue(ravi.matchesText("ravi"))
        assertFalse(ravi.matchesText("kumar"))
    }

    @Test
    fun `the keypad keeps service codes and contacts with no number out of speed dial`() {
        assertFalse(ravi.matchesKeys("*7284#"))
        assertFalse(ravi.copy(numbers = emptyList()).matchesKeys("7284"))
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
}
