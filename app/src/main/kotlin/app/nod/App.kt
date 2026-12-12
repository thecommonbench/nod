package app.nod

import android.app.Application
import android.content.Context
import androidx.room.Room
import app.nod.call.CardWindow
import app.nod.call.NodDatabase
import app.nod.call.Notices
import app.nod.call.Tag
import app.nod.call.TaggedNumber
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

// The screens and the call screener share one copy of everything, so a changed setting applies to the next call.
class App : Application() {
    // Outlives the call screener, which Android destroys as soon as it has answered.
    val scope = MainScope()
    val prefs by lazy { Prefs(this) }
    val calls by lazy { Room.databaseBuilder(this, NodDatabase::class.java, "nod.db").build().calls() }
    val notices by lazy { Notices(this) }
    val card by lazy { CardWindow(this) }
    val reported by lazy { resources.openRawResource(R.raw.reported_numbers).bufferedReader().readLines().filterNot { it.startsWith("#") }.toSet() }
}

// No tag means the number is neither blocked nor trusted any more.
fun App.tag(number: String, tag: Tag?) = scope.launch {
    if (tag == null) calls.untag(number) else calls.tag(TaggedNumber(number, tag, System.currentTimeMillis()))
    notices.clear(number)
}

val Context.app get() = applicationContext as App
