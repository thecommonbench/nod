package app.nod

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit

enum class ThemeMode { Auto, Light, Dark }

// Settings stay on the phone. Compose state mirrors the file so a change redraws the app at once.
class Prefs(context: Context) {
    private val file = context.getSharedPreferences("nod", Context.MODE_PRIVATE)
    private var themeState by mutableStateOf(ThemeMode.valueOf(file.getString("theme", null) ?: ThemeMode.Auto.name))

    var theme
        get() = themeState
        set(value) {
            themeState = value
            file.edit { putString("theme", value.name) }
        }
}
