package app.nod.phone

import android.Manifest.permission.READ_CALL_LOG
import android.Manifest.permission.READ_CONTACTS
import android.database.ContentObserver
import android.database.Cursor
import android.net.Uri
import android.provider.CallLog.Calls
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.PhoneLookup
import androidx.core.net.toUri
import app.nod.App
import app.nod.call.normalize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

// Numbers keep the spelling they were saved with, because that is what gets dialled.
data class Contact(val id: Long, val name: String, val photo: Uri?, val starred: Boolean, val numbers: List<String>)

enum class Kind { Incoming, Outgoing, Missed, Declined, Blocked }

data class LoggedCall(val id: Long, val number: String?, val kind: Kind, val at: Long, val seconds: Long)

// Reads the phone's contacts and call log, which Android allows only while Nod is the phone app. Nothing here is stored or sent.
class People(private val app: App) {
    // Null until the first read finishes. Kept for a while after a screen closes, so moving between tabs doesn't flash.
    val contacts = watch(READ_CONTACTS, Phone.CONTENT_URI, ::readContacts)
    val log = watch(READ_CALL_LOG, Calls.CONTENT_URI, ::readLog)

    // Used while a call rings, when the full list may not be loaded.
    fun find(number: String): Contact? {
        if (!app.may(READ_CONTACTS)) return null
        val columns = arrayOf(PhoneLookup.CONTACT_ID, PhoneLookup.DISPLAY_NAME, PhoneLookup.PHOTO_URI, PhoneLookup.STARRED, PhoneLookup.NUMBER)
        // Android finds some numbers only by the spelling they were saved in, and also returns near matches, which a scammer could use.
        return spellings(number).firstNotNullOfOrNull { spelling ->
            read(Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(spelling)), columns) {
                Contact(getLong(0), getString(1).orEmpty(), getString(2)?.toUri(), getInt(3) == 1, listOf(getString(4).orEmpty()))
            }.find { normalize(it.numbers[0]) == number }
        }
    }

    private fun readContacts(): List<Contact> {
        val columns = arrayOf(Phone.CONTACT_ID, Phone.DISPLAY_NAME, Phone.PHOTO_URI, Phone.STARRED, Phone.NUMBER)
        return read(Phone.CONTENT_URI, columns, order = "${Phone.SORT_KEY_PRIMARY} COLLATE LOCALIZED") {
            Contact(getLong(0), getString(1).orEmpty(), getString(2)?.toUri(), getInt(3) == 1, listOfNotNull(getString(4)))
        }.groupBy { it.id }.values.map { rows -> rows[0].copy(numbers = rows.flatMap { it.numbers }.distinctBy(::normalize)) }
    }

    private fun readLog() = read(Calls.CONTENT_URI, arrayOf(Calls._ID, Calls.NUMBER, Calls.TYPE, Calls.DATE, Calls.DURATION), order = "${Calls.DATE} DESC") {
        val kind = when (getInt(2)) {
            Calls.OUTGOING_TYPE -> Kind.Outgoing
            Calls.MISSED_TYPE -> Kind.Missed
            Calls.REJECTED_TYPE -> Kind.Declined
            Calls.BLOCKED_TYPE -> Kind.Blocked
            else -> Kind.Incoming
        }
        LoggedCall(getLong(0), getString(1)?.ifBlank { null }?.let(::normalize), kind, getLong(3), getLong(4))
    }

    private fun <T> read(uri: Uri, columns: Array<String>, order: String? = null, row: Cursor.() -> T): List<T> =
        app.contentResolver.query(uri, columns, null, null, order)?.use { cursor ->
            buildList { while (cursor.moveToNext()) add(cursor.row()) }
        }.orEmpty()

    private fun <T> watch(permission: String, uri: Uri, load: () -> List<T>) = callbackFlow {
        val observer = object : ContentObserver(null) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        // Even watching for changes needs the permission.
        val allowed = app.may(permission)
        if (allowed) app.contentResolver.registerContentObserver(uri, true, observer)
        trySend(Unit)
        awaitClose { if (allowed) app.contentResolver.unregisterContentObserver(observer) }
    }.conflate().map { if (app.may(permission)) load() else emptyList() }.flowOn(Dispatchers.IO)
        .stateIn(app.scope, SharingStarted.WhileSubscribed(5_000), null)
}

private fun spellings(number: String) = if (number.length == 10) listOf("+91$number", number, "0$number") else listOf(number)

fun List<Contact>.byNumber() = flatMap { contact -> contact.numbers.map { normalize(it) to contact } }.toMap()

// Calls in a row from one number on one day become a single line with a count.
fun <T> List<LoggedCall>.inRows(day: (Long) -> T): List<List<LoggedCall>> = fold(mutableListOf<MutableList<LoggedCall>>()) { rows, call ->
    val last = rows.lastOrNull()?.last()
    if (last != null && last.number == call.number && last.kind == call.kind && day(last.at) == day(call.at)) rows.last() += call else rows += mutableListOf(call)
    rows
}

private const val Keys = "22233344455566677778889999"

// Finds people by number, or by spelling a name on the keypad: 7284 finds Ravi.
fun Contact.matchesKeys(typed: String): Boolean {
    val digits = typed.filter { it.isDigit() }
    if (digits.isEmpty()) return false
    val words = name.lowercase().split(' ').map { word -> word.map { if (it in 'a'..'z') Keys[it - 'a'] else it }.joinToString("") }
    return words.indices.any { words.drop(it).joinToString("").startsWith(digits) } || matchesNumber(typed)
}

fun Contact.matchesText(typed: String) = name.contains(typed.trim(), ignoreCase = true) || matchesNumber(typed)

private fun Contact.matchesNumber(typed: String): Boolean {
    val digits = typed.filter { it.isDigit() }
    return digits.isNotEmpty() && numbers.any { number -> listOf(number.filter { it.isDigit() }, "0" + normalize(number)).any { digits in it } }
}
