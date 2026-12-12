package app.nod.sync

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.util.Log
import app.nod.App
import app.nod.BuildConfig
import app.nod.app
import app.nod.call.SharedTag
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom

private const val JobId = 1
private const val Day = 86_400_000L
private const val Batch = 50

// Talks to the server once a day in the background. Calls never wait for it: they only use what is already on the phone.
class Sync : JobService() {
    private var work: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        work = app.scope.launch {
            val done = runCatching { withContext(Dispatchers.IO) { sync(app) } }.onFailure { Log.w("Nod", "Sync failed", it) }.isSuccess
            // Android tries a failed sync again later, waiting longer each time.
            jobFinished(params, !done)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        work?.cancel()
        return true
    }

    companion object {
        fun schedule(context: Context) {
            val jobs = context.getSystemService(JobScheduler::class.java)
            if (BuildConfig.SERVER.isEmpty() || jobs.getPendingJob(JobId) != null) return
            jobs.schedule(
                JobInfo.Builder(JobId, ComponentName(context, Sync::class.java))
                    .setPeriodic(Day).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setRequiresBatteryNotLow(true).build(),
            )
        }
    }
}

private suspend fun sync(app: App) {
    val prefs = app.prefs
    if (prefs.sharing) upload(app) else if (prefs.device.isNotEmpty()) {
        // Switching sharing off also takes back everything this phone has sent.
        send("DELETE", "devices/${prefs.device}")
        prefs.device = ""
    }
    download("numbers", prefs.numbersVersion)?.let {
        app.reported.replace(it.body)
        prefs.numbersVersion = it.version
    }
    download("content", app.content.version)?.let { app.updateContent(String(it.body)) }
}

private suspend fun upload(app: App) {
    val prefs = app.prefs
    if (prefs.device.isEmpty()) prefs.device = ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
    while (true) {
        val tags = app.calls.toShare(Batch).ifEmpty { return }
        val reports = JSONArray(tags.map { JSONObject().put("number", it.number).put("tag", it.tag?.name ?: JSONObject.NULL) })
        send("POST", "reports", JSONObject().put("device", prefs.device).put("reports", reports).toString())
        app.calls.shared(tags)
    }
}

private fun download(kind: String, have: Long): Pack? {
    val connection = connect(kind)
    connection.setRequestProperty("If-None-Match", "\"$have\"")
    return connection.use {
        if (responseCode == HttpURLConnection.HTTP_NOT_MODIFIED) return null
        if (responseCode != HttpURLConnection.HTTP_OK) throw IOException("$kind: $responseCode")
        val bytes = inputStream.readBytes()
        // An older file is refused even though it is genuine, or someone could replay it to undo an update.
        Pack.open(bytes, kind, BuildConfig.SERVER_KEY)?.takeIf { it.version > have }
    }
}

private fun send(method: String, path: String, json: String? = null) = connect(path).use {
    requestMethod = method
    if (json != null) {
        doOutput = true
        setRequestProperty("Content-Type", "application/json")
        outputStream.use { it.write(json.toByteArray()) }
    }
    // A refused message would be refused again, so only trouble on the way is worth another try.
    if (responseCode == 429 || responseCode >= 500) throw IOException("$path: $responseCode")
}

private fun connect(path: String) = (URL("${BuildConfig.SERVER}/v1/$path").openConnection() as HttpURLConnection).apply {
    connectTimeout = 15_000
    readTimeout = 30_000
    // Android's default names the phone model, which is nobody's business.
    setRequestProperty("User-Agent", "Nod")
}

private inline fun <T> HttpURLConnection.use(work: HttpURLConnection.() -> T) = try {
    work()
} finally {
    disconnect()
}
