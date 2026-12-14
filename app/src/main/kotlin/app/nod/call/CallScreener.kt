package app.nod.call

import android.os.Build
import android.telecom.Call
import android.telecom.CallScreeningService
import android.telecom.TelecomManager
import app.nod.App
import app.nod.Extra
import app.nod.app
import app.nod.phone.isPhoneApp
import java.time.LocalTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

class CallScreener : CallScreeningService() {
    override fun onScreenCall(details: Call.Details) {
        if (details.callDirection != Call.Details.DIRECTION_INCOMING) return
        val app = app
        // Paused means Nod steps aside completely, so even blocked numbers ring.
        if (app.prefs.paused) return respondToCall(details, response(Handling.Ring))
        val number = details.handle?.schemeSpecificPart?.let(::normalize)?.ifEmpty { null }
            ?.takeIf { details.handlePresentation == TelecomManager.PRESENTATION_ALLOWED }
        app.scope.launch {
            // Android allows 5 seconds. If the phone is too slow, the call rings as if Nod weren't there.
            val call = withTimeoutOrNull(3_000) { withContext(Dispatchers.IO) { check(app, number, details.creationTimeMillis) } }
            respondToCall(details, response(call?.handling ?: Handling.Ring))
            if (call == null) return@launch
            // As the phone app, Nod shows the card together with its own notice.
            if (call.handling != Handling.Block && !app.isPhoneApp) app.card.show(call)
            app.calls.add(call)
            // Android 10 doesn't say when a call ends, so its notice can't wait for that.
            if (call.handling == Handling.Block || (call.handling == Handling.Mute && Build.VERSION.SDK_INT < Build.VERSION_CODES.R && !app.isPhoneApp)) app.notices.silenced(call)
        }
    }

    private suspend fun check(app: App, number: String?, at: Long): CallRecord? {
        val tag = number?.let { app.calls.tagOf(it)?.tag }
        // As the phone app, Nod is asked about saved contacts too. They ring and aren't listed, unless the user blocked the number.
        if (number != null && tag?.blocks != true && app.people.find(number) != null) return null
        val lastCall = number?.let { app.calls.lastCallAt(it) }
        val (verdict, handling) = decide(
            number = number,
            reported = number != null && number in app.reported,
            tag = tag,
            calledJustNow = lastCall != null && at - lastCall in 0..RepeatWindow,
            level = app.prefs.level,
            extras = app.prefs.extras,
            night = Extra.QuietNights in app.prefs.extras && isNight(LocalTime.now().toSecondOfDay() / 60, app.prefs.nightFrom, app.prefs.nightUntil),
            expecting = at < app.prefs.ringUntil,
            verified = app.content.verified,
            promotion = app.content.promotion,
        )
        return CallRecord(number, at, verdict, handling, firstCall = lastCall == null)
    }

    // A blocked call still lands in the phone's call log, so nothing disappears without a trace.
    private fun response(handling: Handling) = CallResponse.Builder()
        .setSilenceCall(handling == Handling.Mute)
        .setDisallowCall(handling == Handling.Block)
        .setRejectCall(handling == Handling.Block)
        .setSkipNotification(handling == Handling.Block)
        .build()
}
