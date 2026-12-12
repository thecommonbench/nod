package app.nod.guide

import android.content.Context
import androidx.annotation.ArrayRes
import app.nod.R
import app.nod.ui.Tone

// Signs are told apart by strength: one strong sign is enough, while a vague word like "bank" needs a second one.
// A space after a word stops it from matching longer ones, so "sim " doesn't find "simple".
enum class Guide(@ArrayRes val text: Int, val tone: Tone, private val strong: String, private val weak: String) {
    Arrest(R.array.guide_arrest, Tone.Scam, "arrest,cbi ,warrant,narcotics,money laundering,giraftar", "police,customs,drugs,court,crime,case ,video call,skype,officer,aadhaar"),
    Otp(R.array.guide_otp, Tone.Scam, "otp,kyc,cvv,upi pin,atm pin,screen share,anydesk,teamviewer", "bank,card ,pin ,account,password,sbi ,hdfc,icici,block"),
    Parcel(R.array.guide_parcel, Tone.Suspicious, "stuck in customs,parcel fee,customs fee,customs duty", "parcel,courier,package,customs,fedex,dhl ,delivery,fee ,pay "),
    Sim(R.array.guide_sim, Tone.Scam, "trai ,sim will,sim block,sim card will,press 9,sim band", "sim ,telecom,disconnect,block,cut ,number,jio ,airtel"),
    Loan(R.array.guide_loan, Tone.Suspicious, "loan app,call your contacts,call my contacts,morphed", "loan,recovery,emi ,threat,photos,contacts,pay ,abuse"),
    Abroad(R.array.guide_abroad, Tone.Suspicious, "missed call from +,missed call from abroad,one ring", "missed call,foreign,abroad,international,unknown country"),
    ;

    private fun score(said: String) = strong.split(",").count { " $it" in said } * 2 + weak.split(",").count { " $it" in said }

    companion object {
        // Runs on the phone. No match means Nod doesn't know, never that the call is safe.
        fun matching(said: String): Guide? {
            val words = " " + said.lowercase().replace(Regex("[^\\p{L}\\p{M}\\p{N}+]+"), " ") + " "
            return entries.maxBy { it.score(words) }.takeIf { it.score(words) >= 2 }
        }
    }
}

// The order of the items in each guide's string array.
class GuideText(context: Context, guide: Guide) {
    private val text = context.resources.getStringArray(guide.text)
    val phrase = text[0]
    val who = text[1]
    val summary = text[2]
    val never = text[3]
    val giveaway = text[4]
    val act = text[5]
    val story = text[6]
    val flags = text[7]
    val verdict = text[8]
    val why = text[9]
}
