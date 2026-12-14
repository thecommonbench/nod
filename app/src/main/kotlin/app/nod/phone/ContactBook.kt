package app.nod.phone

import android.content.ContentProviderOperation
import android.content.ContentUris
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.Photo
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.provider.ContactsContract.Contacts
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.Groups
import android.provider.ContactsContract.RawContacts
import android.provider.ContactsContract.RawContacts.DefaultAccount
import android.provider.ContactsContract.RawContacts.DefaultAccount.DefaultAccountAndState
import android.provider.SimPhonebookContract.ElementaryFiles
import android.provider.SimPhonebookContract.SimRecords
import app.nod.App
import app.nod.call.normalize
import java.io.Serializable

const val GoogleType = "com.google"
// Samsung's own name for contacts kept only on the phone.
private const val SamsungType = "vnd.sec.contact.phone"

// A Google account, or the phone itself when there is none.
data class Place(val google: String?) : Serializable

// The rows are the same number saved in more than one place.
data class SavedNumber(val rows: List<Long>, val number: String) : Serializable

// The parts of a contact Nod can change. Android shows linked copies as one person, so names maps each copy to the row holding its name.
data class SavedContact(val names: Map<Long, Long?>, val places: List<Place>, val name: String, val numbers: List<SavedNumber>) : Serializable

data class Change(val name: String?, val numbers: Map<Long, String>, val removed: List<Long>, val added: List<String>)

// Only what differs is written, so a photo, an email or a number's label is never lost.
fun SavedContact.changeTo(name: String, typed: List<SavedNumber>): Change {
    val before = numbers.associate { it.rows to it.number }
    val kept = typed.filter { it.number.any(Char::isDigit) }
    return Change(
        name.trim().takeIf { it != this.name },
        kept.filter { it.rows.isNotEmpty() && it.number != before[it.rows] }.flatMap { line -> line.rows.map { it to line.number.trim() } }.toMap(),
        numbers.flatMap { it.rows } - kept.flatMap { it.rows }.toSet(),
        kept.filter { it.rows.isEmpty() }.map { it.number.trim() },
    )
}

// One thing known about a person, such as an email. Kind is Android's number for home, work and so on.
class Detail(val type: String, val value: String, val kind: Int? = null, val photo: ByteArray? = null)

class NewContact(val name: String, val details: List<Detail>) {
    val numbers get() = details.filter { it.type == Phone.CONTENT_ITEM_TYPE }.map { it.value }
}

fun newContact(name: String, numbers: List<String>) =
    NewContact(name.trim(), numbers.filter { it.any(Char::isDigit) }.map { Detail(Phone.CONTENT_ITEM_TYPE, it.trim(), Phone.TYPE_MOBILE) })

// Skips people who are already saved, and the same person listed twice.
fun List<NewContact>.unsaved(saved: List<Contact>): List<NewContact> {
    val numbers = saved.flatMap { it.numbers }.map(::normalize).toMutableSet()
    val names = saved.map { it.name }.toMutableSet()
    return filter { person ->
        val mine = person.numbers.map(::normalize)
        val new = if (mine.isEmpty()) person.name !in names else mine.any { it !in numbers }
        numbers += mine
        names += person.name
        new
    }
}

// Android refuses more than 500 changes or about 1 MB at once.
fun List<NewContact>.inBatches(): List<List<NewContact>> {
    val batches = mutableListOf<MutableList<NewContact>>()
    var changes = 0
    var bytes = 0
    for (person in this) {
        val size = person.details.sumOf { it.value.length * 2 + (it.photo?.size ?: 0) }
        changes += person.details.size + 2
        bytes += size
        if (batches.isEmpty() || changes > 400 || bytes > 500_000) {
            batches += mutableListOf<NewContact>()
            changes = person.details.size + 2
            bytes = size
        }
        batches.last() += person
    }
    return batches
}

// Changes the phone's own contact book, and only when the user asks. Android syncs what is saved in an account. Call these away from the main thread.
class ContactBook(private val app: App) {
    // Copies in places Nod doesn't recognise, such as WhatsApp's, are left out and never edited.
    fun find(id: Long): SavedContact {
        val places = app.people.read(RawContacts.CONTENT_URI, arrayOf(RawContacts._ID, RawContacts.ACCOUNT_NAME, RawContacts.ACCOUNT_TYPE), "contact_id = $id AND deleted = 0 AND data_set IS NULL") {
            getLong(0) to place(getString(1), getString(2))
        }.mapNotNull { (copy, place) -> place?.let { copy to it } }.toMap()
        val rows = app.people.read(Data.CONTENT_URI, arrayOf(Data._ID, Data.RAW_CONTACT_ID, Data.MIMETYPE, Data.DATA1), "contact_id = $id AND mimetype IN ('${StructuredName.CONTENT_ITEM_TYPE}', '${Phone.CONTENT_ITEM_TYPE}')", Data._ID) {
            Row(getLong(0), getLong(1), getString(2), getString(3).orEmpty())
        }.filter { it.copy in places }
        val (names, numbers) = rows.partition { it.type == StructuredName.CONTENT_ITEM_TYPE }
        val shown = app.people.read(Contacts.CONTENT_URI, arrayOf(Contacts.DISPLAY_NAME), "_id = $id") { getString(0) }.firstOrNull()
        return SavedContact(
            places.mapValues { (copy, _) -> names.find { it.copy == copy }?.id },
            places.values.distinct(),
            // A contact with no name is shown by its number, which isn't a name to edit.
            names.map { it.text }.let { all -> shown.takeIf { it in all } ?: all.firstOrNull().orEmpty() },
            numbers.groupBy { normalize(it.text) }.values.map { same -> SavedNumber(same.map { it.id }, same[0].text) },
        )
    }

    private class Row(val id: Long, val copy: Long, val type: String, val text: String)

    private fun place(name: String?, type: String?) = when (type) {
        GoogleType -> Place(name)
        null, SamsungType, localAccount?.second -> Place(null)
        else -> null
    }

    private val localAccount by lazy {
        if (Build.VERSION.SDK_INT < 30) null else RawContacts.getLocalAccountName(app)?.let { it to RawContacts.getLocalAccountType(app) }
    }

    // Where a new contact can go, best guess first: the phone's own default, or else the account with the most contacts.
    fun places(): List<Place> {
        val where = "account_type = '$GoogleType' AND deleted = 0"
        val used = app.people.read(RawContacts.CONTENT_URI, arrayOf(RawContacts.ACCOUNT_NAME), where) { getString(0) }.groupingBy { it }.eachCount()
        val accounts = (used.keys + app.people.read(Groups.CONTENT_URI, arrayOf(Groups.ACCOUNT_NAME), where) { getString(0) }).sortedByDescending { used[it] ?: 0 }
        val google = accounts.map(::Place)
        if (Build.VERSION.SDK_INT < 36) return google + Place(null)
        val default = runCatching { DefaultAccount.getDefaultAccountForNewContacts(app.contentResolver) }.getOrNull()
        return when (default?.state) {
            // Android then refuses contacts kept only on the phone.
            DefaultAccountAndState.DEFAULT_ACCOUNT_STATE_CLOUD -> google.sortedByDescending { it.google == default.account?.name }.ifEmpty { listOf(Place(null)) }
            DefaultAccountAndState.DEFAULT_ACCOUNT_STATE_LOCAL -> listOf(Place(null)) + google
            else -> google + Place(null)
        }
    }

    // Returns the contact's ID, which a new name can change, or null if nothing was saved.
    fun save(contact: SavedContact, change: Change): Long? {
        val edits = ArrayList<ContentProviderOperation>()
        // If syncing replaced a row in the meantime, the count is wrong and Android undoes the whole change.
        fun row(id: Long) = ContentProviderOperation.newUpdate(ContentUris.withAppendedId(Data.CONTENT_URI, id)).withExpectedCount(1)
        fun add(copy: Long, type: String) = insert(Data.CONTENT_URI).withValue(Data.RAW_CONTACT_ID, copy).withValue(Data.MIMETYPE, type)
        change.name?.let { name ->
            contact.names.forEach { (copy, id) ->
                edits += (if (id == null) add(copy, StructuredName.CONTENT_ITEM_TYPE) else row(id)).withValue(StructuredName.DISPLAY_NAME, name).build()
            }
        }
        change.numbers.forEach { (id, number) -> edits += row(id).withValue(Phone.NUMBER, number).build() }
        change.removed.forEach { edits += ContentProviderOperation.newDelete(ContentUris.withAppendedId(Data.CONTENT_URI, it)).withExpectedCount(1).build() }
        val copy = contact.names.keys.first()
        change.added.forEach { edits += add(copy, Phone.CONTENT_ITEM_TYPE).withValue(Phone.NUMBER, it).withValue(Phone.TYPE, Phone.TYPE_MOBILE).build() }
        if (edits.isNotEmpty() && apply(edits) == null) return null
        return contactOf(copy)
    }

    fun add(person: NewContact, place: Place) = add(listOf(person), place).firstOrNull()?.let(::contactOf)

    // Returns the copies that were saved. A failed batch stops the rest, and trying again skips those already in.
    fun add(people: List<NewContact>, place: Place): List<Long> {
        val account = if (place.google == null) localAccount else place.google to GoogleType
        val saved = mutableListOf<Long>()
        for (batch in people.inBatches()) {
            val edits = ArrayList<ContentProviderOperation>()
            val starts = batch.map { person ->
                val start = edits.size
                fun detail(type: String) = insert(Data.CONTENT_URI).withValueBackReference(Data.RAW_CONTACT_ID, start).withValue(Data.MIMETYPE, type)
                edits += insert(RawContacts.CONTENT_URI).withValue(RawContacts.ACCOUNT_NAME, account?.first).withValue(RawContacts.ACCOUNT_TYPE, account?.second).build()
                if (person.name.isNotEmpty()) edits += detail(StructuredName.CONTENT_ITEM_TYPE).withValue(StructuredName.DISPLAY_NAME, person.name).build()
                person.details.forEach {
                    val row = detail(it.type)
                    if (it.photo != null) row.withValue(Photo.PHOTO, it.photo) else row.withValue(Data.DATA1, it.value).withValue(Data.DATA2, it.kind)
                    edits += row.build()
                }
                start
            }
            val results = apply(edits) ?: break
            saved += starts.mapNotNull { results[it].uri?.let(ContentUris::parseId) }
        }
        return saved
    }

    fun delete(id: Long) = runCatching { app.contentResolver.delete(ContentUris.withAppendedId(Contacts.CONTENT_URI, id).source(), null, null) }.getOrDefault(0) > 0

    // Android reads SIM cards for apps from version 12.
    fun onSim(): List<NewContact> {
        if (Build.VERSION.SDK_INT < 31) return emptyList()
        // A SIM that is missing, locked or still starting makes this fail.
        return runCatching {
            app.people.read(ElementaryFiles.CONTENT_URI, arrayOf(ElementaryFiles.SUBSCRIPTION_ID, ElementaryFiles.EF_TYPE)) { getInt(0) to getInt(1) }
                .filter { (_, type) -> type == ElementaryFiles.EF_ADN }
                .flatMap { (sim, type) ->
                    app.people.read(SimRecords.getContentUri(sim, type), arrayOf(SimRecords.NAME, SimRecords.PHONE_NUMBER)) { newContact(getString(0).orEmpty(), listOf(getString(1).orEmpty())) }
                }.filter { it.numbers.isNotEmpty() }
        }.getOrDefault(emptyList())
    }

    private fun insert(uri: Uri) = ContentProviderOperation.newInsert(uri.source())

    fun contactOf(copy: Long) = app.people.read(RawContacts.CONTENT_URI, arrayOf(RawContacts.CONTACT_ID), "_id = $copy") { getLong(0) }.firstOrNull()

    // All or nothing. Providers report trouble with many kinds of exception, and each means nothing was saved.
    private fun apply(edits: ArrayList<ContentProviderOperation>) =
        runCatching { app.contentResolver.applyBatch(ContactsContract.AUTHORITY_URI.source().authority!!, edits) }.getOrNull()
}
