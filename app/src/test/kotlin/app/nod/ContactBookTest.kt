package app.nod

import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Event
import android.provider.ContactsContract.CommonDataKinds.Organization
import android.provider.ContactsContract.CommonDataKinds.Phone
import app.nod.phone.Change
import app.nod.phone.Contact
import app.nod.phone.Detail
import app.nod.phone.NewContact
import app.nod.phone.Place
import app.nod.phone.SavedContact
import app.nod.phone.SavedNumber
import app.nod.phone.changeTo
import app.nod.phone.inBatches
import app.nod.phone.newContact
import app.nod.phone.readVcards
import app.nod.phone.unsaved
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactBookTest {
    private val mobile = SavedNumber(listOf(11, 21), "+91 98400 12345")
    private val home = SavedNumber(listOf(12), "044 2345 6789")
    private val ravi = SavedContact(mapOf(1L to 10L, 2L to 20L), listOf(Place("a@gmail.com"), Place(null)), "Ravi Kumar", listOf(mobile, home))

    @Test
    fun `saving without a change writes nothing`() {
        assertEquals(Change(null, emptyMap(), emptyList(), emptyList()), ravi.changeTo("Ravi Kumar ", listOf(mobile, home)))
    }

    @Test
    fun `only the name and numbers that differ are written`() {
        val typed = listOf(mobile.copy(number = "+91 98400 99999"), home, SavedNumber(emptyList(), " 12345 "), SavedNumber(emptyList(), " "))
        assertEquals(Change("Ravi", mapOf(11L to "+91 98400 99999", 21L to "+91 98400 99999"), emptyList(), listOf("12345")), ravi.changeTo("Ravi", typed))
    }

    @Test
    fun `a number taken out or emptied is removed everywhere it was saved`() {
        assertEquals(listOf(11L, 21L), ravi.changeTo("Ravi Kumar", listOf(home)).removed)
        assertEquals(listOf(12L), ravi.changeTo("Ravi Kumar", listOf(mobile, home.copy(number = ""))).removed)
    }

    @Test
    fun `importing skips saved numbers in any spelling and people listed twice`() {
        val saved = listOf(Contact(1, "Ravi", null, false, listOf("+91 98400 12345")), Contact(2, "Amma", null, false, emptyList()))
        val found = listOf(newContact("R Kumar", listOf("09840012345")), newContact("Meena", listOf("9123456789")), newContact("Meena", listOf("+919123456789")), newContact("Amma", emptyList()), newContact("Priya", emptyList()))
        assertEquals(listOf("Meena", "Priya"), found.unsaved(saved).map { it.name })
    }

    @Test
    fun `someone with one new number is still imported`() {
        val saved = listOf(Contact(1, "Ravi", null, false, listOf("9840012345")))
        assertEquals(1, listOf(newContact("Ravi", listOf("9840012345", "9123456789"))).unsaved(saved).size)
    }

    @Test
    fun `batches stay within Android's limits and lose no one`() {
        val people = List(1000) { NewContact("$it", List(3) { n -> Detail("", "$n") }) } + List(5) { NewContact("photo $it", listOf(Detail("", "", photo = ByteArray(300_000)))) }
        val batches = people.inBatches()
        assertEquals(people, batches.flatten())
        assertTrue(batches.all { batch -> batch.sumOf { it.details.size + 2 } <= 400 && batch.sumOf { person -> person.details.sumOf { it.photo?.size ?: 0 } } <= 500_000 })
    }

    @Test
    fun `an older Android file with Tamil names is read`() {
        val file = "BEGIN:VCARD\r\nVERSION:2.1\r\nN;CHARSET=UTF-8;ENCODING=QUOTED-PRINTABLE:;=E0=AE=AE=E0=AE=A3=E0=\r\n=AE=BF;;;\r\nTEL;CELL;PREF:098400-12345\r\nTEL;WORK:044 2345\r\nEND:VCARD\r\n"
        val person = readVcards(file).single()
        assertEquals("மணி", person.name)
        assertEquals(listOf("098400-12345" to Phone.TYPE_MOBILE, "044 2345" to Phone.TYPE_WORK), person.details.map { it.value to it.kind })
    }

    @Test
    fun `a Google or iPhone file keeps the other details`() {
        val file = """
            BEGIN:VCARD
            VERSION:3.0
            FN:Ravi\, Kumar
            N:Kumar;Ravi;;Dr;
            item1.TEL;type=pref:+91 98400 12345
            item1.X-ABLabel:Mobile
            EMAIL;TYPE=INTERNET:ravi@example.com
            ORG:Example\; Co;Sales
            BDAY:19900131
            PHOTO;ENCODING=b;TYPE=JPEG:AQID
             BAU=
            END:VCARD
            BEGIN:VCARD
            N:Kumar;Meena;;Dr;
            PHOTO;VALUE=URI:https://example.com/a.jpg
            END:VCARD
        """.trimIndent()
        val (ravi, meena) = readVcards(file)
        assertEquals("Ravi, Kumar", ravi.name)
        assertEquals(listOf("+91 98400 12345"), ravi.numbers)
        assertEquals("ravi@example.com", ravi.details.single { it.type == Email.CONTENT_ITEM_TYPE }.value)
        assertEquals("Example; Co, Sales", ravi.details.single { it.type == Organization.CONTENT_ITEM_TYPE }.value)
        assertEquals("1990-01-31", ravi.details.single { it.type == Event.CONTENT_ITEM_TYPE }.value)
        assertArrayEquals(byteArrayOf(1, 2, 3, 4, 5), ravi.details.mapNotNull { it.photo }.single())
        assertEquals("Dr Meena Kumar", meena.name)
        assertTrue(meena.details.isEmpty())
    }

    @Test
    fun `a version 4 number and photo are read, and anything else gives no one`() {
        val person = readVcards("BEGIN:VCARD\nVERSION:4.0\nFN:Ravi\nTEL;VALUE=uri;TYPE=\"voice,home\":tel:+91-98400-12345\nPHOTO:data:image/jpeg;base64,AQID\nEND:VCARD").single()
        assertEquals(listOf("+91-98400-12345"), person.numbers)
        assertEquals(Phone.TYPE_HOME, person.details[0].kind)
        assertArrayEquals(byteArrayOf(1, 2, 3), person.details[1].photo)
        assertTrue(readVcards("hello: there").isEmpty())
    }
}
