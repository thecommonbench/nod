package app.nod

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

enum class ThemeMode { Auto, Light, Dark }

enum class Extra { RingTwice, RingAbroad, QuietNights, MutePromo, BigLabels }

// Picking a level also switches on the extras that suit it, so setup needs no yes/no questions.
enum class Level(val extras: Set<Extra>) {
    Label(setOf(Extra.RingTwice, Extra.RingAbroad)),
    MuteScams(setOf(Extra.RingTwice, Extra.QuietNights)),
    MuteUnknowns(setOf(Extra.RingTwice, Extra.QuietNights, Extra.MutePromo, Extra.BigLabels)),
}

// Settings stay on the phone.
class Prefs(context: Context) {
    private val file = context.getSharedPreferences("nod", Context.MODE_PRIVATE)

    var setupDone by saved(file.getBoolean("setupDone", false)) { putBoolean("setupDone", it) }
    var paused by saved(file.getBoolean("paused", false)) { putBoolean("paused", it) }
    // Minutes after midnight: 10 pm to 7 am until the user changes it.
    var nightFrom by saved(file.getInt("nightFrom", 22 * 60)) { putInt("nightFrom", it) }
    var nightUntil by saved(file.getInt("nightUntil", 7 * 60)) { putInt("nightUntil", it) }
    // While this moment is ahead, the user is waiting for a call and everything rings.
    var ringUntil by saved(file.getLong("ringUntil", 0)) { putLong("ringUntil", it) }
    // The card that offers to bring contacts shows until there are more contacts than this. Closing it makes that always true.
    var offerUpTo by saved(file.getInt("offerUpTo", Int.MAX_VALUE)) { putInt("offerUpTo", it) }
    // Null follows the phone.
    var language by saved(enum<Language>(file.getString("language", null))) { putString("language", it?.name) }
    // Off until the user asks to help others.
    var sharing by saved(file.getBoolean("sharing", false)) { putBoolean("sharing", it) }
    // A random name for this phone's reports, made when the first one is sent and dropped when sharing stops.
    var device by saved(file.getString("device", null).orEmpty()) { putString("device", it) }
    var pendingForget by saved(file.getStringSet("pendingForget", null).orEmpty().toSet()) { putStringSet("pendingForget", it) }
    var numbersVersion by saved(file.getLong("numbersVersion", 0)) { putLong("numbersVersion", it) }
    var lastNumbersCheck by saved(file.getLong("lastNumbersCheck", 0)) { putLong("lastNumbersCheck", it) }
    var theme by saved(enum(file.getString("theme", null)) ?: ThemeMode.Auto) { putString("theme", it.name) }
    var level by saved(enum(file.getString("level", null)) ?: Level.MuteScams) { putString("level", it.name) }
    var extras by saved(file.getStringSet("extras", null)?.mapNotNull { enum<Extra>(it) }?.toSet() ?: level.extras) { on ->
        putStringSet("extras", on.mapTo(mutableSetOf()) { it.name })
    }

    fun set(extra: Extra, on: Boolean) {
        extras = if (on) extras + extra else extras - extra
    }

    internal fun retireDevice() {
        if (device.isEmpty()) return
        pendingForget += device
        device = ""
    }

    private inline fun <reified T : Enum<T>> enum(name: String?) = enumValues<T>().find { it.name == name }

    // Mirrors the file in Compose state, so changing a setting redraws the app at once.
    private fun <T> saved(initial: T, write: SharedPreferences.Editor.(T) -> Unit) = object : ReadWriteProperty<Prefs, T> {
        private var state by mutableStateOf(initial)
        override fun getValue(thisRef: Prefs, property: KProperty<*>) = state
        override fun setValue(thisRef: Prefs, property: KProperty<*>, value: T) {
            state = value
            file.edit { write(value) }
        }
    }
}
