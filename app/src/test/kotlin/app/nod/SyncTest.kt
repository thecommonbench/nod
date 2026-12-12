package app.nod

import app.nod.sync.NumberList
import app.nod.sync.Pack
import app.nod.sync.acknowledged
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.security.KeyPairGenerator
import java.security.Signature
import java.util.Base64

class SyncTest {
    private val keys = KeyPairGenerator.getInstance("EC").apply { initialize(256) }.generateKeyPair()
    private val key = Base64.getEncoder().encodeToString(keys.public.encoded)

    private fun seal(signed: String): ByteArray {
        val signature = Signature.getInstance("SHA256withECDSA").run {
            initSign(keys.private)
            update(signed.toByteArray())
            sign()
        }
        return (Base64.getEncoder().encodeToString(signature) + "\n" + signed).toByteArray()
    }

    private val genuine = seal("{\"kind\":\"content\",\"version\":4}\nhello\nthere")

    @Test fun `opens what the server signed`() {
        val pack = Pack.open(genuine, "content", key)!!
        assertEquals(4, pack.version)
        assertEquals("hello\nthere", String(pack.body))
    }

    @Test fun `refuses anything else`() {
        assertNull(Pack.open(genuine, "numbers", key))
        assertNull(Pack.open(genuine.copyOf().also { it[it.size - 1] = 'X'.code.toByte() }, "content", key))
        assertNull(Pack.open(genuine.copyOf(genuine.size - 2), "content", key))
        assertNull(Pack.open("<html>Sign in to this Wi-Fi</html>".toByteArray(), "content", key))
        assertNull(Pack.open(ByteArray(0), "content", key))
    }

    @Test fun `finds numbers in the list`() {
        val file = File.createTempFile("numbers", null).apply { deleteOnExit() }
        val list = NumberList(file)
        assertEquals(false, "8765432109" in list)
        val numbers = listOf(12025550123, 447700900123, 917012388812, 918765432109, 919820145210)
        list.replace(ByteBuffer.allocate(numbers.size * 8).apply { numbers.forEach(::putLong) }.array())
        listOf("+12025550123", "+447700900123", "7012388812", "8765432109", "9820145210").forEach { assertEquals(it, true, it in list) }
        listOf("8765432100", "+918", "+1", "9999999999", "+12025550124").forEach { assertEquals(it, false, it in list) }
    }

    @Test fun `a partial upload keeps the reports the server deferred`() {
        assertEquals(listOf(0, 2), acknowledged("""["accepted","deferred","invalid"]""", 3))
        assertThrows(IOException::class.java) { acknowledged("""["accepted"]""", 2) }
        assertThrows(IOException::class.java) { acknowledged("""["unknown"]""", 1) }
    }
}
