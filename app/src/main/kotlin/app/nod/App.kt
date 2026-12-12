package app.nod

import android.app.Application
import android.content.Context
import androidx.compose.runtime.mutableStateOf
import androidx.room.Room
import app.nod.call.AddOutbox
import app.nod.call.CardWindow
import app.nod.call.NodDatabase
import app.nod.call.Notices
import app.nod.call.SharedTag
import app.nod.call.Tag
import app.nod.call.TaggedNumber
import app.nod.phone.Line
import app.nod.phone.People
import app.nod.phone.isPhoneApp
import app.nod.phone.openNumbers
import app.nod.sync.Content
import app.nod.sync.NumberList
import app.nod.sync.Sync
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

// The screens and the call screener share one copy of everything, so a changed setting applies to the next call.
open class App : Application() {
    // Outlives the call screener, which Android destroys as soon as it has answered.
    val scope = MainScope()
    val prefs by lazy { Prefs(this) }
    val calls by lazy { Room.databaseBuilder(this, NodDatabase::class.java, "nod.db").addMigrations(AddOutbox).build().calls() }
    val notices by lazy { Notices(this) }
    val card by lazy { CardWindow(this) }
    val people by lazy { People(this) }
    val line by lazy { Line() }
    val reported by lazy { NumberList(File(filesDir, "numbers")) }
    private val download by lazy { File(filesDir, "content.json") }
    // An app update can carry newer content than the last download, so the higher version wins.
    private val latest by lazy {
        val bundled = Content.parse(assets.open("content.json").bufferedReader().readText())
        mutableStateOf(runCatching { Content.parse(download.readText()) }.getOrNull()?.takeIf { it.version > bundled.version } ?: bundled)
    }
    val content get() = latest.value

    override fun onCreate() {
        super.onCreate()
        scope.launch(Dispatchers.IO) { Sync.schedule(this@App) }
        // The user may have chosen another phone app since. Android restarts Nod when that happens.
        if (!isPhoneApp) openNumbers(false)
    }

    fun updateContent(json: String) {
        // Parsed first, so a file this version can't read is never kept.
        latest.value = Content.parse(json)
        download.writeText(json)
    }
}

// No tag means the number is neither blocked nor trusted any more.
fun App.tag(number: String, tag: Tag?) = scope.launch {
    if (tag == null) calls.untag(number) else calls.tag(TaggedNumber(number, tag, System.currentTimeMillis()))
    notices.clear(number)
    if (prefs.sharing) calls.share(SharedTag(number, tag, System.currentTimeMillis()))
}

// Tags still waiting are dropped when sharing stops; the next sync asks the server to forget the rest.
fun App.share(on: Boolean) {
    prefs.sharing = on
    if (!on) scope.launch { calls.shareNothing() }
}

val Context.app get() = applicationContext as App
