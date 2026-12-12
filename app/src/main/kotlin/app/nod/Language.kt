package app.nod

import android.annotation.SuppressLint
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.content.res.Resources
import androidx.annotation.StringRes
import java.util.Locale

enum class Language(val code: String, @StringRes val label: Int) { English("en", R.string.english), Tamil("ta", R.string.tamil) }

// The language Nod's text is really in, which can differ from the phone's when Nod doesn't speak that one.
val Context.language get() = Language.entries.find { it.code == getString(R.string.language) } ?: Language.English

// Applies the user's language choice and any wording the server has corrected. Null follows the phone.
fun App.localized(base: Context): Context {
    val chosen = prefs.language?.let { language -> base.createConfigurationContext(Configuration().apply { setLocale(Locale.forLanguageTag("${language.code}-IN")) }) } ?: base
    val texts = content.texts(chosen.language.code)
    if (texts.isEmpty()) return chosen
    val resources = CorrectedResources(chosen.resources, texts)
    return object : ContextWrapper(chosen) {
        override fun getResources() = resources
    }
}

@SuppressLint("DiscouragedApi")
@Suppress("DEPRECATION")
private class CorrectedResources(base: Resources, private val texts: Map<String, String>) : Resources(base.assets, base.displayMetrics, base.configuration) {
    // getString goes through here too. A correction that doesn't take the same values would crash, so it is ignored.
    override fun getText(id: Int): CharSequence {
        val text = super.getText(id)
        val corrected = texts[getResourceEntryName(id)] ?: return text
        return if (slots(corrected) == slots(text)) corrected else text
    }

    private fun slots(text: CharSequence) = Regex("%\\d\\$[sd]|%%").findAll(text).map { it.value }.toSet()
}
