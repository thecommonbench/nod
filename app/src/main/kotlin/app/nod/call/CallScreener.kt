package app.nod.call

import android.telecom.Call
import android.telecom.CallScreeningService

// Android only offers Nod the call-screening role if this service exists. It lets every call ring until the rules are added.
class CallScreener : CallScreeningService() {
    override fun onScreenCall(details: Call.Details) = respondToCall(details, CallResponse.Builder().build())
}
