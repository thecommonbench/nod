package app.nod.phone

import android.Manifest.permission.READ_CALL_LOG
import android.Manifest.permission.READ_CONTACTS
import android.database.ContentObserver
import android.database.Cursor
import android.net.Uri
import android.provider.BaseColumns
import android.provider.CallLog.Calls
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract
import android.provider.ContactsContract.Contacts
import android.provider.ContactsContract.Groups
import android.provider.ContactsContract.PhoneLookup
import android.provider.ContactsContract.RawContacts
import androidx.core.net.toUri
import app.nod.App
import app.nod.BuildConfig
import app.nod.call.normalize
import app.nod.call.searchForms
import app.nod.localized
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

// Numbers keep the spelling they were saved with, because that is what gets dialled.
data class Contact(val id: Long, val name: String, val photo: Uri?, val starred: Boolean, val numbers: List<String>, val thumb: Uri? = null) {
    // Worked out once, when the contact is read, so searching stays instant with thousands of people.
    val searchNumbers = numbers.flatMap { searchForms(normalize(it)) + it.filter(Char::isDigit) }
    val keys = name.lowercase().split(' ').map { word -> word.map { if (it in 'a'..'z') Keys[it - 'a'] else it }.joinToString("") }
        .let { words -> words.indices.map { words.drop(it).joinToString("") } }
}

// Account means Google is set up on the phone but has brought no contacts.
enum class Google { Absent, Account, Contacts }

enum class Kind { Incoming, Outgoing, Missed, Declined, Blocked }

data class LoggedCall(val id: Long, val dialString: String?, val kind: Kind, val at: Long, val seconds: Long, val cachedName: String? = null) {
    val number = dialString?.let(::normalize)?.takeIf { it.any(Char::isDigit) }
}

// Reads the phone's contacts and call log, which Android allows only while Nod is the phone app. Nod keeps no copy and sends nothing.
class People(private val app: App) {
    // Most people look at their newest calls, so older ones are read only when needed.
    private val wanted = MutableStateFlow(100)
    private val opened = MutableStateFlow(0)

    // Null until the first read finishes. The last result is kept in memory, so a tab shows at once and then catches up.
    val contacts = watch(READ_CONTACTS, Contacts.CONTENT_URI, ::readContacts).keep()
    val google = watch(READ_CONTACTS, Contacts.CONTENT_URI) { listOf(readGoogle()) }.map { it.firstOrNull() ?: Google.Absent }.keep()
    @OptIn(ExperimentalCoroutinesApi::class)
    val log = wanted.flatMapLatest { count -> watch(READ_CALL_LOG, Calls.CONTENT_URI) { readLog(count) } }.keep()
    val calls = combine(log.filterNotNull(), contacts.map { it?.byNumber() }, app.calls.all(), opened) { log, people, checked, _ ->
        callList(app.localized(app), log, people, checked, whole = log.size < wanted.value)
    }.flowOn(Dispatchers.Default).keep()

    // Starts reading while the logo is still on screen. Opening again also picks up a changed language or clock style.
    fun open() {
        if (!app.isPhoneApp) return
        opened.value++
        app.scope.launch {
            withTimeoutOrNull(10_000) {
                calls.filterNotNull().first()
                contacts.filterNotNull().first()
            }
        }
    }

    // Doubling means a long history takes only a few reads, and a short visit never pays for it.
    fun readMore() {
        if ((log.value?.size ?: 0) >= wanted.value) wanted.value *= 2
    }

    fun readAll() {
        wanted.value = Int.MAX_VALUE
    }

    // Used while a call rings, when the full list may not be loaded.
    fun find(number: String): Contact? {
        if (!allowed(READ_CONTACTS)) return null
        val columns = arrayOf(PhoneLookup.CONTACT_ID, PhoneLookup.DISPLAY_NAME, PhoneLookup.PHOTO_URI, PhoneLookup.STARRED, PhoneLookup.NUMBER)
        // Android finds some numbers only by the spelling they were saved in, and also returns near matches, which a scammer could use.
        return spellings(number).firstNotNullOfOrNull { spelling ->
            read(Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(spelling)), columns) {
                Contact(getLong(0), getString(1).orEmpty(), getString(2)?.toUri(), getInt(3) == 1, listOf(getString(4).orEmpty()))
            }.find { normalize(it.numbers[0]) == number }
        }
    }

    fun readContacts(): List<Contact> {
        val numbers = read(Phone.CONTENT_URI, arrayOf(Phone.CONTACT_ID, Phone.NUMBER)) {
            getLong(0) to getString(1)
        }.groupBy({ it.first }, { it.second })
        val columns = arrayOf(Contacts._ID, Contacts.DISPLAY_NAME, Contacts.PHOTO_URI, Contacts.STARRED, Contacts.PHOTO_THUMBNAIL_URI)
        return read(Contacts.CONTENT_URI, columns, order = "${Contacts.SORT_KEY_PRIMARY} COLLATE LOCALIZED") {
            val id = getLong(0)
            Contact(id, getString(1).orEmpty(), getString(2)?.toUri(), getInt(3) == 1, numbers[id].orEmpty().filterNotNull().distinctBy(::normalize), getString(4)?.toUri())
        }
    }

    // Contacts access shows which account each contact came from, so Nod doesn't need access to the accounts themselves.
    private fun readGoogle(): Google {
        fun has(uri: Uri) = read(uri.buildUpon().appendQueryParameter(ContactsContract.LIMIT_PARAM_KEY, "1").build(), arrayOf(BaseColumns._ID), "account_type = 'com.google' AND deleted = 0") {}.isNotEmpty()
        return when {
            has(RawContacts.CONTENT_URI) -> Google.Contacts
            has(Groups.CONTENT_URI) -> Google.Account
            else -> Google.Absent
        }
    }

    private fun readLog(count: Int) = read(
        Calls.CONTENT_URI.buildUpon().appendQueryParameter(Calls.LIMIT_PARAM_KEY, count.toString()).build(),
        arrayOf(Calls._ID, Calls.NUMBER, Calls.TYPE, Calls.DATE, Calls.DURATION, Calls.NUMBER_PRESENTATION, Calls.CACHED_NAME),
        order = "${Calls.DATE} DESC",
    ) {
        val kind = when (getInt(2)) {
            Calls.OUTGOING_TYPE -> Kind.Outgoing
            Calls.MISSED_TYPE -> Kind.Missed
            Calls.REJECTED_TYPE -> Kind.Declined
            Calls.BLOCKED_TYPE -> Kind.Blocked
            else -> Kind.Incoming
        }
        val number = getString(1)?.takeIf { getInt(5) == Calls.PRESENTATION_ALLOWED && it.any(Char::isDigit) }
        LoggedCall(getLong(0), number, kind, getLong(3), getLong(4), getString(6)?.ifBlank { null })
    }

    fun <T> read(uri: Uri, columns: Array<String>, where: String? = null, order: String? = null, row: Cursor.() -> T): List<T> = try {
        app.contentResolver.query(uri.source(), columns, where, null, order)?.use { cursor ->
            buildList { while (cursor.moveToNext()) add(cursor.row()) }
        }.orEmpty()
    } catch (_: SecurityException) {
        // The role or its permission can be revoked while a provider query is in progress.
        emptyList()
    }

    private fun allowed(permission: String) = app.isPhoneApp && app.may(permission)

    private fun <T> watch(permission: String, uri: Uri, load: () -> List<T>) = callbackFlow {
        val observer = object : ContentObserver(null) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        // Even watching for changes needs the permission.
        val watching = try {
            allowed(permission).also { if (it) app.contentResolver.registerContentObserver(uri.source(), true, observer) }
        } catch (_: SecurityException) {
            false
        }
        trySend(Unit)
        awaitClose { if (watching) app.contentResolver.unregisterContentObserver(observer) }
    }.conflate().map { if (allowed(permission)) load() else emptyList() }.flowOn(Dispatchers.IO)

    // Losing the phone app role restarts Nod, which forgets everything kept here.
    private fun <T> Flow<T>.keep() = stateIn(app.scope, SharingStarted.WhileSubscribed(5_000), null)
}

// The sandbox build has its own contacts and call log, read the same way as Android's.
fun Uri.source() = if (BuildConfig.SANDBOX) buildUpon().authority("${BuildConfig.APPLICATION_ID}.phone").build() else this

private fun spellings(number: String) = if (number.length == 10) listOf("+91$number", number, "0$number") else listOf(number)

fun List<Contact>.byNumber() = flatMap { contact -> contact.numbers.map { normalize(it) to contact } }.toMap()

// Calls in a row from one number on one day become a single line with a count.
fun <T> List<LoggedCall>.inRows(day: (Long) -> T): List<List<LoggedCall>> = fold(mutableListOf<MutableList<LoggedCall>>()) { rows, call ->
    val last = rows.lastOrNull()?.last()
    if (last != null && last.number == call.number && last.kind == call.kind && day(last.at) == day(call.at)) rows.last() += call else rows += mutableListOf(call)
    rows
}

private const val Keys = "22233344455566677778889999"
