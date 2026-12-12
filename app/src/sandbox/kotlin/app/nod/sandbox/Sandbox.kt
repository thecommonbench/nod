package app.nod.sandbox

import android.content.Intent
import android.os.Bundle
import android.provider.CallLog.Calls
import android.widget.Toast
import androidx.core.net.toUri
import app.nod.App
import app.nod.BuildConfig
import app.nod.MainActivity
import app.nod.call.CallRecord
import app.nod.call.decide
import app.nod.call.normalize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private const val Checked = 5_000

class SandboxApp : App() {
    override fun onCreate() {
        super.onCreate()
        // The fake phone's process runs this too.
        if (getProcessName() != packageName) return
        prefs.setupDone = true
        scope.launch(Dispatchers.IO) { if (calls.all().first().isEmpty()) calls.add(*checked().toTypedArray()) }
    }

    // Gives the shield a history too: unknown callers from the log, judged by the real rules.
    private fun checked() = contentResolver.query(
        "content://${BuildConfig.APPLICATION_ID}.phone/calls?${Calls.LIMIT_PARAM_KEY}=$Checked".toUri(),
        arrayOf(Calls.NUMBER, Calls.DATE), "${Calls.CACHED_NAME} IS NULL AND ${Calls.TYPE} != ${Calls.OUTGOING_TYPE}", null, "${Calls.DATE} DESC",
    )!!.use { cursor ->
        List(cursor.count) {
            cursor.moveToPosition(it)
            val number = normalize(cursor.getString(0))
            val reported = number.hashCode() % 4 == 0
            val decision = decide(number, reported, null, false, prefs.level, prefs.extras, false, false, content.verified, content.promotion)
            CallRecord(number, cursor.getLong(1), decision.verdict, decision.handling, firstCall = true)
        }
    }
}

class SandboxActivity : MainActivity() {
    // Every way out of the app passes here. Made-up numbers may belong to real people, so nothing gets through.
    @Suppress("OVERRIDE_DEPRECATION")
    override fun startActivityForResult(intent: Intent, requestCode: Int, options: Bundle?) =
        Toast.makeText(this, "The sandbox doesn't call or open other apps", Toast.LENGTH_SHORT).show()
}
