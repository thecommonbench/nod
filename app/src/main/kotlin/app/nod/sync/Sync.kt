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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom
import kotlin.random.Random

private const val Periodic = 1
private const val Upload = 2
private const val CatchUp = 3
private const val Minute = 60_000L
private const val Hour = 60 * Minute
private const val Batch = 50

// Every call is checked against the last list already on the phone.
class Sync : JobService() {
    private val work = mutableMapOf<Int, Job>()

    override fun onStartJob(params: JobParameters): Boolean {
        work[params.jobId] = app.scope.launch {
            val done = syncing.withLock {
                val downloaded = if (params.jobId == Upload) true else {
                    attempt { downloadNumbers(app) } and attempt { downloadContent(app) }
                }
                val uploaded = params.jobId == CatchUp || attempt { syncReports(app) }
                downloaded && uploaded
            }
            work.remove(params.jobId)
            jobFinished(params, !done)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        work.remove(params.jobId)?.cancel()
        return true
    }

    companion object {
        // One request at a time keeps a pending deletion behind any upload already in flight.
        private val syncing = Mutex()
        private val enabled get() = !BuildConfig.SANDBOX && BuildConfig.SERVER.isNotEmpty()

        fun schedule(context: Context) {
            if (!enabled) return
            val jobs = context.getSystemService(JobScheduler::class.java)
            val current = jobs.getPendingJob(Periodic)
            if (current?.intervalMillis == Hour && current.isPersisted) return
            jobs.schedule(job(context, Periodic).setPeriodic(Hour, 20 * Minute).build())
        }

        fun sendSoon(context: Context, forget: Boolean = false) {
            if (!enabled) return
            // A deletion replaces an upload that is waiting or running, or it would wait along with it.
            if (forget) context.getSystemService(JobScheduler::class.java).cancel(Upload)
            once(context, Upload, if (forget) 0 else Random.nextLong(5 * Minute, 11 * Minute))
        }

        fun catchUp(context: Context) {
            if (enabled && System.currentTimeMillis() - context.app.prefs.lastNumbersCheck >= Hour) {
                once(context, CatchUp, Random.nextLong(10_000, Minute))
            }
        }

        private fun once(context: Context, id: Int, delay: Long) {
            val jobs = context.getSystemService(JobScheduler::class.java)
            if (jobs.getPendingJob(id) == null) jobs.schedule(job(context, id).setMinimumLatency(delay).build())
        }

        private fun job(context: Context, id: Int) = JobInfo.Builder(id, ComponentName(context, Sync::class.java))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setRequiresBatteryNotLow(true).setPersisted(true)
    }
}

private suspend fun attempt(work: suspend () -> Unit): Boolean = try {
    work()
    true
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (error: Exception) {
    Log.w("Nod", "Sync failed", error)
    false
}

private suspend fun downloadNumbers(app: App) {
    val have = app.prefs.numbersVersion
    withContext(Dispatchers.IO) {
        download("numbers", have)?.also { app.reported.replace(it.body) }
    }?.let { app.prefs.numbersVersion = it.version }
    app.prefs.lastNumbersCheck = System.currentTimeMillis()
}

private suspend fun downloadContent(app: App) = withContext(Dispatchers.IO) {
    download("content", app.content.version)?.let { app.updateContent(String(it.body)) }
    Unit
}

private suspend fun syncReports(app: App) {
    val prefs = app.prefs
    // Older builds kept the old ID until their first successful sync after opting out.
    if (!prefs.sharing || prefs.device in prefs.pendingForget) prefs.retireDevice()
    for (device in prefs.pendingForget) {
        withContext(Dispatchers.IO) { send("DELETE", "devices/$device") }
        prefs.pendingForget -= device
    }
    while (true) {
        val batch = app.outbox.withLock {
            if (!prefs.sharing || app.outboxConsent != app.consent || prefs.pendingForget.isNotEmpty()) return
            val consent = app.consent
            val tags = app.calls.toShare(Batch).ifEmpty { return }
            if (consent != app.consent) return
            if (prefs.device.isEmpty()) {
                prefs.device = ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
            }
            prefs.device to tags
        }
        val (device, tags) = batch
        if (!prefs.sharing || prefs.device != device) return
        val reports = JSONArray(tags.map { JSONObject().put("number", it.number).put("tag", it.tag?.name ?: JSONObject.NULL) })
        val payload = JSONObject().put("device", device).put("reports", reports).toString()
        val done = withContext(Dispatchers.IO) { acknowledged(send("POST", "reports", payload), tags.size) }
        app.outbox.withLock {
            if (prefs.device != device) return
            app.calls.shared(done.map { tags[it] })
        }
        // The server's daily limit has been reached. Leave the rest for an hourly sync.
        if (done.size != tags.size) return
    }
}

internal fun acknowledged(json: String, size: Int): List<Int> {
    val statuses = JSONArray(json)
    if (statuses.length() != size) throw IOException("Wrong number of report acknowledgements")
    return (0 until size).filter { i ->
        when (statuses.getString(i)) {
            "accepted", "invalid" -> true
            "deferred" -> false
            else -> throw IOException("Unknown report acknowledgement")
        }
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
        val pack = Pack.open(bytes, kind, BuildConfig.SERVER_KEY) ?: throw IOException("Invalid $kind signature")
        pack.takeIf { it.version > have }
    }
}

private fun send(method: String, path: String, json: String? = null) = connect(path).use {
    requestMethod = method
    if (json != null) {
        doOutput = true
        setRequestProperty("Content-Type", "application/json")
        outputStream.use { it.write(json.toByteArray()) }
    }
    val expected = if (method == "POST") HttpURLConnection.HTTP_OK else HttpURLConnection.HTTP_NO_CONTENT
    if (responseCode != expected) throw IOException("${path.substringBefore('/')}: $responseCode")
    if (method == "POST") inputStream.bufferedReader().use { it.readText() } else ""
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
