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
import kotlinx.coroutines.launch

private const val Channel = "calls"
private const val ExtraTag = "tag"

// Tells the user about calls they didn't hear. The channel is silent, because a muted call should stay quiet.
class Notices(private val app: App) {
    private val manager = app.getSystemService(NotificationManager::class.java).apply {
        createNotificationChannel(NotificationChannel(Channel, app.getString(R.string.notice_channel), NotificationManager.IMPORTANCE_LOW))
    }

    suspend fun silenced(call: CallRecord) {
        val name = displayNumber(app, call.number)
        if (call.handling == Handling.Block) {
            val on = call.number?.let { app.calls.tagOf(it) }?.at ?: call.at
            val date = DateUtils.formatDateTime(app, on, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH)
            return post(call.number, R.string.notice_blocked, app.getString(R.string.notice_blocked_on, name, date)) { tag(R.string.notice_unblock, it, null) }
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

    fun whoWasThat(number: String) = post(number, R.string.notice_who, app.getString(R.string.notice_who_text, displayNumber(app, number)), AfterCallActivity.intent(app, number)) {
        tag(R.string.after_scam, it, Tag.Scam)
        tag(R.string.notice_not_spam, it, Tag.Fine)
        addAction(0, app.getString(R.string.notice_more), open(AfterCallActivity.intent(app, it)))
    }

    fun clear(number: String) = manager.cancel(number.hashCode())

    // One notice per number, so a persistent caller can't fill the list.
    private fun post(number: String?, @StringRes title: Int, text: String, tap: Intent = Intent(app, MainActivity::class.java), actions: NotificationCompat.Builder.(String) -> Unit) {
        val notice = NotificationCompat.Builder(app, Channel).setSmallIcon(R.drawable.ic_notice).setColor(app.getColor(R.color.ink))
            .setContentTitle(app.getString(title)).setContentText(text).setContentIntent(open(tap)).setAutoCancel(true)
        if (number != null) notice.actions(number)
        manager.notify(number.hashCode(), notice.build())
    }

    private fun NotificationCompat.Builder.callBack(number: String) =
        addAction(0, app.getString(R.string.notice_call_back), open(Intent(Intent.ACTION_DIAL, "tel:$number".toUri())))

    private fun NotificationCompat.Builder.tag(@StringRes label: Int, number: String, tag: Tag?) {
        val intent = Intent(app, NoticeReceiver::class.java).setData("tel:$number".toUri()).putExtra(ExtraTag, tag?.name)
        addAction(0, app.getString(label), PendingIntent.getBroadcast(app, label, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
    }

    private fun open(intent: Intent) = PendingIntent.getActivity(app, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
}

// Saves what the user tapped on a notice. No tag means unblock.
class NoticeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.app
        val number = intent.data?.schemeSpecificPart ?: return
        val tag = intent.getStringExtra(ExtraTag)
        val work = goAsync()
        app.scope.launch {
            if (tag == null) app.calls.untag(number) else app.calls.tag(TaggedNumber(number, Tag.valueOf(tag), System.currentTimeMillis()))
            app.notices.clear(number)
            work.finish()
        }
    }
}
