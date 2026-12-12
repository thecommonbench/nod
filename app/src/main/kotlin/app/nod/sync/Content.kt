package app.nod.sync

import org.json.JSONArray
import org.json.JSONObject

enum class GuideTone { Scam, Suspicious }

class GuideText(text: JSONObject) {
    val phrase: String = text.getString("phrase")
    val who: String = text.getString("who")
    val summary: String = text.getString("summary")
    val never: String = text.getString("never")
    val giveaway: String = text.getString("giveaway")
    val act: String = text.getString("act")
    val story: String = text.getString("story")
    val flags: String = text.getString("flags")
    val verdict: String = text.getString("verdict")
    val why: String = text.getString("why")
}

// Signs are told apart by strength: one strong sign is enough, while a vague word like "bank" needs a second one.
// A space after a word stops it from matching longer ones, so "sim " doesn't find "simple".
class Guide(val id: String, val tone: GuideTone, private val strong: List<String>, private val weak: List<String>, private val text: Map<String, GuideText>) {
    fun text(language: String) = text[language] ?: text.getValue("en")

    fun score(said: String) = strong.count { " $it" in said } * 2 + weak.count { " $it" in said }
}

// Wording and rules that can change without an app update. The app carries a copy, so everything works before the first download.
class Content(val version: Long, val verified: List<String>, val promotion: List<String>, val guides: List<Guide>, private val texts: Map<String, Map<String, String>>) {
    fun texts(language: String) = texts[language].orEmpty()

    fun guide(id: String) = guides.find { it.id == id } ?: guides.first()

    // Runs on the phone. No match means Nod doesn't know, never that the call is safe.
    fun matching(said: String): Guide? {
        // A plus sign hints at a foreign number, so India's own code is left out.
        val words = " " + said.lowercase().replace("+91", " ").replace(Regex("[^\\p{L}\\p{M}\\p{N}+]+"), " ") + " "
        return guides.maxBy { it.score(words) }.takeIf { it.score(words) >= 2 }
    }

    companion object {
        fun parse(json: String): Content = JSONObject(json).run {
            Content(
                getLong("version"),
                getJSONArray("verified").strings(),
                getJSONArray("promotion").strings(),
                getJSONArray("guides").objects().map { guide ->
                    Guide(
                        guide.getString("id"),
                        if (guide.getString("tone") == "scam") GuideTone.Scam else GuideTone.Suspicious,
                        guide.getJSONArray("strong").strings(),
                        guide.getJSONArray("weak").strings(),
                        guide.getJSONObject("text").map { GuideText(getJSONObject(it)) },
                    )
                },
                getJSONObject("texts").map { language -> getJSONObject(language).map { getString(it) } },
            )
        }

        private fun JSONArray.strings() = List(length()) { getString(it) }
        private fun JSONArray.objects() = List(length()) { getJSONObject(it) }
        private fun <T> JSONObject.map(value: JSONObject.(String) -> T) = keys().asSequence().associateWith { value(it) }
    }
}
