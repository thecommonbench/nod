package app.nod.sandbox

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.CallLog.Calls
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import app.nod.BuildConfig
import java.io.File
import kotlin.math.pow
import kotlin.random.Random

private const val People = 10_000
private const val History = 100_000
private const val Photos = 100
private const val Year = 365 * 86_400_000L

// Answers the same questions as Android's contacts and call log, from a database on disk with the same column names.
class FakePhone : ContentProvider() {
    private val store by lazy { Store(context!!) }

    override fun onCreate() = true

    override fun query(uri: Uri, columns: Array<String>?, where: String?, args: Array<String>?, order: String?) = when (val path = uri.path) {
        "/contacts", "/data/phones", "/calls" ->
            store.readableDatabase.query(path.substringAfterLast('/'), columns, where, args, null, null, order, uri.getQueryParameter(Calls.LIMIT_PARAM_KEY))
        else -> null
    }

    // Everyone's photo has its own address, as on a real phone, though only some pictures exist.
    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val (size, id) = uri.pathSegments
        return ParcelFileDescriptor.open(File(context!!.filesDir, "$size${id.toInt() % Photos}.jpg"), ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun getType(uri: Uri) = null
    override fun insert(uri: Uri, values: ContentValues?) = null
    override fun delete(uri: Uri, where: String?, args: Array<String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, where: String?, args: Array<String>?) = 0
}

// Filled once, on the first read. Clearing the app's storage makes a new set.
private class Store(private val context: Context) : SQLiteOpenHelper(context, "phone.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE contacts (_id INTEGER PRIMARY KEY, display_name TEXT, sort_key TEXT, starred INTEGER, photo_uri TEXT, photo_thumb_uri TEXT)")
        db.execSQL("CREATE TABLE phones (contact_id INTEGER, data1 TEXT)")
        db.execSQL("CREATE TABLE calls (_id INTEGER PRIMARY KEY, number TEXT, type INTEGER, date INTEGER, duration INTEGER, presentation INTEGER, name TEXT)")
        repeat(Photos) { drawPhoto(it) }
        addCalls(db, addPeople(db))
        db.execSQL("CREATE INDEX by_name ON contacts (sort_key COLLATE LOCALIZED)")
        db.execSQL("CREATE INDEX by_date ON calls (date)")
    }

    override fun onUpgrade(db: SQLiteDatabase, from: Int, to: Int) = Unit

    private fun addPeople(db: SQLiteDatabase): List<Pair<String, String>> {
        val contact = db.compileStatement("INSERT INTO contacts VALUES (?, ?, ?, ?, ?, ?)")
        val phone = db.compileStatement("INSERT INTO phones VALUES (?, ?)")
        return List(People) { i ->
            val id = i + 1L
            val name = "${First.random()} ${Last.random()}"
            contact.clearBindings()
            contact.bindLong(1, id)
            contact.bindString(2, name)
            contact.bindString(3, name)
            contact.bindLong(4, if (i % 1000 == 0) 1 else 0)
            if (Random.nextBoolean()) {
                contact.bindString(5, "content://${BuildConfig.APPLICATION_ID}.phone/full/$id")
                contact.bindString(6, "content://${BuildConfig.APPLICATION_ID}.phone/thumb/$id")
            }
            contact.executeInsert()
            val numbers = List(if (i % 5 == 0) 2 else 1) { mobile() }
            for (number in numbers) {
                phone.bindLong(1, id)
                phone.bindString(2, number)
                phone.executeInsert()
            }
            name to numbers[0]
        }.shuffled()
    }

    private fun addCalls(db: SQLiteDatabase, people: List<Pair<String, String>>) {
        val call = db.compileStatement("INSERT INTO calls (number, type, date, duration, presentation, name) VALUES (?, ?, ?, ?, 1, ?)")
        val now = System.currentTimeMillis()
        repeat(History) {
            // Most calls are with the same few people, as in real life.
            val known = if (Random.nextInt(10) < 7) people[(People * Random.nextDouble().pow(4)).toInt()] else null
            val type = listOf(Calls.INCOMING_TYPE, Calls.OUTGOING_TYPE, Calls.MISSED_TYPE, Calls.REJECTED_TYPE).random()
            call.clearBindings()
            call.bindString(1, known?.second ?: stranger())
            call.bindLong(2, type.toLong())
            call.bindLong(3, now - Random.nextLong(3 * Year))
            call.bindLong(4, if (type <= Calls.OUTGOING_TYPE) Random.nextLong(1800) else 0)
            known?.let { call.bindString(5, it.first) }
            call.executeInsert()
        }
    }

    private fun drawPhoto(i: Int) {
        val full = createBitmap(720, 720)
        val paint = Paint().apply { shader = LinearGradient(0f, 0f, 720f, 720f, hue(i * 37), hue(i * 37 + 70), Shader.TileMode.CLAMP) }
        Canvas(full).apply {
            drawPaint(paint)
            paint.shader = null
            repeat(40) {
                paint.color = hue(Random.nextInt(360))
                paint.alpha = 90
                drawCircle(Random.nextFloat() * 720, Random.nextFloat() * 720, Random.nextFloat() * 120, paint)
            }
        }
        for ((name, size) in listOf("full" to 720, "thumb" to 96)) {
            File(context.filesDir, "$name$i.jpg").outputStream().use { full.scale(size, size).compress(Bitmap.CompressFormat.JPEG, 90, it) }
        }
    }
}

private fun hue(degrees: Int) = Color.HSVToColor(floatArrayOf(degrees % 360f, .5f, .8f))

private fun digits(count: Int) = buildString { repeat(count) { append(Random.nextInt(10)) } }

private fun mobile() = "${listOf("+91", "", "0").random()}${Random.nextInt(6, 10)}${digits(9)}"

private fun stranger() = when (Random.nextInt(10)) {
    0, 1 -> "+44${digits(10)}"
    2 -> "140${digits(7)}"
    3 -> "1600${digits(6)}"
    else -> mobile()
}

private val First = ("Aarthi Abdul Anitha Arjun Arun Bala Bhavani Charles Chitra Deepa Devi Dinesh Ezhil Farida Ganesh Gayathri Geetha Gopal Hari Indira Jaya John Kamal Karthik " +
    "Kavitha Keerthi Lakshmi Latha Madhavan Mani Meena Mohan Murali Nandhini Nila Nithya Padma Prakash Priya Raja Ramesh Ravi Rekha Sangeetha Saravanan Selvi Senthil Shanthi " +
    "Sivakumar Sneha Sundar Suresh Tamilselvi Uma Vani Vasanth Vijay Yamini Zara அருண் கவிதா செல்வி மணி லட்சுமி").split(' ')

private val Last = ("Anand Babu Balan Chandran Das Durai Ganesan Iyer Joseph Khan Krishnan Kumar Menon Moorthy Murugan Nadar Nair Natarajan Pandian Perumal Pillai Raghavan Raj Rajan Raman " +
    "Reddy Sekar Selvam Shankar Sharma Sridhar Subramanian Thomas Varma Velu Venkatesh குமார் ராஜன்").split(' ')
