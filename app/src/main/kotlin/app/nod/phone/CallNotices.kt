package app.nod.phone

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.annotation.StringRes
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import app.nod.App
import app.nod.R
import app.nod.app
import app.nod.call.Handling
import app.nod.call.Verdict
import app.nod.call.displayNumber
import app.nod.call.look
import app.nod.localized

private const val Ringing = "ringing"
private const val Ongoing = "talking"

// Keeps one notice for a ringing call and one for the call in progress.
class CallNotices(private val app: App) {
    private val words get() = app.localized(app)
    private val posted = mutableMapOf<Int, List<Any?>?>()
    private val manager = app.getSystemService(NotificationManager::class.java)

    init {
        // Android plays the ringtone itself, so the notice stays silent.
        channel(Ringing, R.string.incoming_call, NotificationManager.IMPORTANCE_HIGH)
        channel(Ongoing, R.string.ongoing_call, NotificationManager.IMPORTANCE_DEFAULT)
    }

    private fun channel(id: String, @StringRes name: Int, importance: Int) = manager.createNotificationChannel(
        NotificationChannel(id, words.getString(name), importance).apply { setSound(null, null) },
    )

    fun show(line: Line) {
        val ringing = line.ringing
        val ongoing = line.ongoing
        post(R.string.incoming_call, ringing?.let { listOf(it, it.name(words), about(it)) }) { incoming(ringing!!) }
        post(R.string.ongoing_call, ongoing?.let { listOf(it, it.name(words), it.details.connectTimeMillis) }) { ongoing(ongoing!!) }
    }

    // Calls change many times a second, and Android drops notices from apps that post too often, so only visible changes count.
    private fun post(id: Int, looks: List<Any?>?, notice: () -> Notification) {
        if (looks == posted[id]) return
        posted[id] = looks
        if (looks == null) manager.cancel(id) else manager.notify(id, notice())
    }

    private fun incoming(live: LiveCall) = notice(Ringing, live).setContentText(about(live))
        .setStyle(NotificationCompat.CallStyle.forIncomingCall(person(live), hangUp(Ringing, live), open(CallActivity.Answer, live)))
        .setFullScreenIntent(open(), true).build()

    // Android allows the call style only with a full-screen intent. This channel isn't urgent enough to open it by itself.
    private fun ongoing(live: LiveCall) = notice(Ongoing, live).setContentText(words.getString(R.string.ongoing_call))
        .setStyle(NotificationCompat.CallStyle.forOngoingCall(person(live), hangUp(Ongoing, live))).setFullScreenIntent(open(), false)
        .setWhen(live.details.connectTimeMillis).setShowWhen(live.details.connectTimeMillis > 0).setUsesChronometer(live.details.connectTimeMillis > 0).build()

    private fun notice(channel: String, live: LiveCall) = NotificationCompat.Builder(app, channel).setSmallIcon(R.drawable.ic_notice)
        .setColor(app.getColor(R.color.ink)).setCategory(NotificationCompat.CATEGORY_CALL).setOngoing(true).setContentIntent(open())
        .addPerson(person(live)).setOnlyAlertOnce(true)

    private fun person(live: LiveCall) = Person.Builder().setName(live.name(words)).setImportant(true).build()

    // The warning comes first, because a banner shows only a few words.
    private fun about(live: LiveCall): String {
        val checked = live.checked?.takeIf { it.verdict != Verdict.Safe } ?: return words.getString(R.string.incoming_call)
        val muted = if (checked.handling == Handling.Mute) words.getString(R.string.muted) else null
        return listOfNotNull(words.getString(checked.verdict.look().name), muted, live.networkName).joinToString(" · ")
    }

    private fun open(action: String? = null, live: LiveCall? = null) = PendingIntent.getActivity(
        app, 0, CallActivity.intent(app).setAction(action).setIdentifier(live?.id), PendingIntent.FLAG_IMMUTABLE,
    )

    private fun hangUp(which: String, live: LiveCall) = PendingIntent.getBroadcast(
        app, 0, Intent(app, HangUpReceiver::class.java).setAction(which).setIdentifier(live.id), PendingIntent.FLAG_IMMUTABLE,
    )
}

class HangUpReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val line = context.app.line
        val ringing = intent.action == Ringing
        line.calls.find { it.id == intent.identifier && it.ringing == ringing && !it.over }?.hangUp()
    }
}

fun LiveCall.name(context: Context) = when {
    isConference -> context.getString(R.string.conference)
    else -> contact?.name?.ifEmpty { null } ?: displayNumber(context, number)
}
