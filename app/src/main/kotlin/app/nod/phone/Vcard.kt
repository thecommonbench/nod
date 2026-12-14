package app.nod.phone

import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Event
import android.provider.ContactsContract.CommonDataKinds.Nickname
import android.provider.ContactsContract.CommonDataKinds.Note
import android.provider.ContactsContract.CommonDataKinds.Organization
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.Photo
import android.provider.ContactsContract.CommonDataKinds.StructuredPostal
import android.provider.ContactsContract.CommonDataKinds.Website
import java.io.ByteArrayOutputStream
import java.nio.charset.Charset
import java.util.Base64

private val Types = mapOf(
    "TEL" to Phone.CONTENT_ITEM_TYPE,
    "EMAIL" to Email.CONTENT_ITEM_TYPE,
    "ADR" to StructuredPostal.CONTENT_ITEM_TYPE,
    "ORG" to Organization.CONTENT_ITEM_TYPE,
    "BDAY" to Event.CONTENT_ITEM_TYPE,
    "NOTE" to Note.CONTENT_ITEM_TYPE,
    "URL" to Website.CONTENT_ITEM_TYPE,
    "NICKNAME" to Nickname.CONTENT_ITEM_TYPE,
    "PHOTO" to Photo.CONTENT_ITEM_TYPE,
)

// Larger photos wouldn't fit through Android's contact book in one go.
private const val LargestPhoto = 400_000

// The colon that ends a property's header can also appear inside a quoted setting.
private val Property = Regex("""^((?:"[^"]*"|[^":])+):(.*)$""", RegexOption.DOT_MATCHES_ALL)

// Reads the people in a contacts file. Phones write versions 2.1, 3.0 and 4.0, which differ mostly in how they encode text.
fun readVcards(text: String): List<NewContact> {
    val people = mutableListOf<NewContact>()
    var name = ""
    var parts = ""
    var details = mutableListOf<Detail>()
    for (line in unfold(text)) {
        val (header, raw) = Property.find(line)?.destructured ?: continue
        val settings = header.uppercase().split(';')
        // iPhones number some properties, as in "item1.TEL".
        val property = settings[0].substringAfter('.')
        val value = if (settings.any { "QUOTED-PRINTABLE" in it }) decode(raw, settings.find { it.startsWith("CHARSET=") }?.drop(8)) else raw
        when (property) {
            "BEGIN" -> {
                name = ""
                parts = ""
                details = mutableListOf()
            }
            "FN" -> name = plain(value)
            // Family name, given name, middle name, prefix, suffix.
            "N" -> parts = fields(value).let { n -> listOf(3, 1, 2, 0, 4).mapNotNull(n::getOrNull) }.filter(String::isNotBlank).joinToString(" ")
            "END" -> {
                val person = NewContact(name.ifBlank { parts }, details)
                if (person.name.isNotEmpty() || person.numbers.isNotEmpty()) people += person
            }
            else -> Types[property]?.let { type -> detail(type, value, settings)?.let(details::add) }
        }
    }
    return people
}

private fun detail(type: String, value: String, settings: List<String>): Detail? {
    if (type == Photo.CONTENT_ITEM_TYPE) {
        // A photo that is only a web address is skipped, because Nod never goes online for it.
        val photo = runCatching { Base64.getMimeDecoder().decode(value.substringAfter("base64,")) }.getOrNull()
        return photo?.takeIf { ':' !in value.substringBefore("base64,").removePrefix("data:") && it.size in 1..LargestPhoto }?.let { Detail(type, "", photo = it) }
    }
    val text = when (type) {
        Phone.CONTENT_ITEM_TYPE -> plain(value).removePrefix("tel:").takeIf { it.any(Char::isDigit) }
        StructuredPostal.CONTENT_ITEM_TYPE, Organization.CONTENT_ITEM_TYPE -> fields(value).filter(String::isNotBlank).joinToString(", ")
        Event.CONTENT_ITEM_TYPE -> value.substringBefore('T').replace(Regex("""^(\d{4})(\d\d)(\d\d)$"""), "$1-$2-$3")
        else -> plain(value)
    }?.ifBlank { null } ?: return null
    val kind = when (type) {
        Event.CONTENT_ITEM_TYPE -> Event.TYPE_BIRTHDAY
        Phone.CONTENT_ITEM_TYPE -> if (settings.any { "WORK" in it }) Phone.TYPE_WORK else if (settings.any { "HOME" in it }) Phone.TYPE_HOME else Phone.TYPE_MOBILE
        else -> null
    }
    return Detail(type, text, kind)
}

// Long lines continue on the next one, after a space, or after "=" in quoted-printable text.
private fun unfold(text: String): List<String> {
    val lines = mutableListOf<StringBuilder>()
    var open = false
    for (line in text.lineSequence()) {
        when {
            open -> lines.last().append(line)
            lines.isNotEmpty() && (line.startsWith(" ") || line.startsWith("\t")) -> lines.last().append(line, 1, line.length)
            else -> lines += StringBuilder(line)
        }
        val last = lines.last()
        open = last.endsWith("=") && last.substring(0, last.indexOf(":").coerceAtLeast(0)).contains("QUOTED-PRINTABLE", ignoreCase = true)
        if (open) last.setLength(last.length - 1)
    }
    return lines.map { it.toString() }
}

private fun decode(text: String, charset: String?): String {
    val bytes = ByteArrayOutputStream()
    var i = 0
    while (i < text.length) {
        val code = if (text[i] == '=') text.drop(i + 1).take(2).toIntOrNull(16) else null
        if (code == null) bytes.write(text[i].toString().toByteArray()) else bytes.write(code)
        i += if (code == null) 1 else 3
    }
    return String(bytes.toByteArray(), runCatching { Charset.forName(charset) }.getOrDefault(Charsets.UTF_8))
}

private fun fields(value: String) = value.split(Regex("""(?<!\\);""")).map(::plain)

private fun plain(value: String) = value.replace(Regex("""\\([\\,;:nN])""")) { if (it.groupValues[1].lowercase() == "n") "\n" else it.groupValues[1] }.trim()
