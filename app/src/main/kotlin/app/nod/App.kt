package app.nod

import android.app.Application
import android.content.Context
import androidx.room.Room
import app.nod.call.CardWindow
import app.nod.call.NodDatabase
import app.nod.call.Notices
import kotlinx.coroutines.MainScope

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

val Context.app get() = applicationContext as App
