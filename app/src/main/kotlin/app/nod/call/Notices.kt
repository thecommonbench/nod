package app.nod.call

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.text.format.DateUtils
import androidx.annotation.StringRes
import androidx.core.app.NotificationCompat
import androidx.core.net.toUri
import app.nod.App
import app.nod.MainActivity
import app.nod.R
import app.nod.app
import app.nod.localized
import app.nod.tag

private const val Channel = "calls"
private const val ExtraTag = "tag"

// Tells the user about calls they didn't hear. The channel is silent, because a muted call should stay quiet.
class Notices(private val app: App) {
    private val words get() = app.localized(app)
    private val manager = app.getSystemService(NotificationManager::class.java).apply {
        createNotificationChannel(NotificationChannel(Channel, words.getString(R.string.notice_channel), NotificationManager.IMPORTANCE_LOW))
    }

    suspend fun silenced(call: CallRecord) {
        val name = displayNumber(words, call.number)
        if (call.handling == Handling.Block) {
            val on = call.number?.let { app.calls.tagOf(it) }?.at ?: call.at
            val date = DateUtils.formatDateTime(words, on, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH)
            return post(call.number, R.string.notice_blocked, words.getString(R.string.notice_blocked_on, name, date)) { tag(R.string.notice_unblock, it, null) }
        }
        val title = when (call.verdict) {
            Verdict.LikelyScam -> R.string.notice_scam
            Verdict.Suspicious -> R.string.notice_suspicious
            Verdict.Promotion -> R.string.notice_promotion
            else -> R.string.notice_unknown
        }
        post(call.number, title, name) {
            if (call.verdict != Verdict.LikelyScam) callBack(it)
            if (call.verdict != Verdict.Promotion) tag(R.string.notice_genuine, it, Tag.Fine)
            if (call.verdict == Verdict.LikelyScam) tag(R.string.notice_block, it, Tag.Scam)
        }
    }

    fun offerScamBlock(number: String, name: String, declined: Boolean) {
        val label = if (app.prefs.sharing) R.string.ring_block_report else R.string.notice_block
        post(number, if (declined) R.string.ring_declined else R.string.notice_scam, words.getString(R.string.ring_block_title, name)) {
            tag(label, it, Tag.Scam)
        }
    }

    fun whoWasThat(number: String) = post(number, R.string.notice_who, words.getString(R.string.notice_who_text, displayNumber(words, number)), AfterCallActivity.intent(app, number)) {
        tag(R.string.after_scam, it, Tag.Scam)
        tag(R.string.notice_not_spam, it, Tag.Fine)
        addAction(0, words.getString(R.string.notice_more), open(AfterCallActivity.intent(app, it)))
    }

    fun clear(number: String) = manager.cancel(number.hashCode())

    // One notice per number, so a persistent caller can't fill the list.
    private fun post(number: String?, @StringRes title: Int, text: String, tap: Intent = MainActivity.intent(app, number), actions: NotificationCompat.Builder.(String) -> Unit) {
        val notice = NotificationCompat.Builder(app, Channel).setSmallIcon(R.drawable.ic_notice).setColor(app.getColor(R.color.ink))
            .setContentTitle(words.getString(title)).setContentText(text).setContentIntent(open(tap)).setAutoCancel(true)
        if (number != null) notice.actions(number)
        manager.notify(number.hashCode(), notice.build())
    }

    private fun NotificationCompat.Builder.callBack(number: String) =
        addAction(0, words.getString(R.string.notice_call_back), open(Intent(Intent.ACTION_DIAL, "tel:$number".toUri())))

    private fun NotificationCompat.Builder.tag(@StringRes label: Int, number: String, tag: Tag?) {
        val intent = Intent(app, NoticeReceiver::class.java).setData("tel:$number".toUri()).putExtra(ExtraTag, tag?.name)
        addAction(0, words.getString(label), PendingIntent.getBroadcast(app, label, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
    }

    private fun open(intent: Intent) = PendingIntent.getActivity(app, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
}

// Saves what the user tapped on a notice. No tag means unblock.
class NoticeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val number = intent.data?.schemeSpecificPart ?: return
        val work = goAsync()
        context.app.tag(number, intent.getStringExtra(ExtraTag)?.let { Tag.valueOf(it) }).invokeOnCompletion { work.finish() }
    }
}
