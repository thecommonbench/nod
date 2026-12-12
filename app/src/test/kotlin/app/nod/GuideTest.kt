package app.nod

import app.nod.guide.Guide
import org.junit.Assert.assertEquals
import org.junit.Test

class GuideTest {
    private fun check(said: String, expected: Guide?) = assertEquals(said, expected, Guide.matching(said))

    @Test fun `finds the scam in plain words`() {
        check("They said I'm under digital arrest!", Guide.Arrest)
        check("Police say a parcel in my name has drugs", Guide.Arrest)
        check("Bank asked for my OTP", Guide.Otp)
        check("my account will be blocked, update KYC", Guide.Otp)
        check("My parcel is stuck in customs, pay a fee", Guide.Parcel)
        check("TRAI said my SIM will be cut in 2 hours", Guide.Sim)
        check("loan app says it will call my contacts", Guide.Loan)
        check("Missed call from +44", Guide.Abroad)
    }

    @Test fun `stays unsure about everyday calls`() {
        listOf("", "hello", "My bank sent a letter", "police passport verification", "a simple question", "parcel arrived").forEach { check(it, null) }
    }
}
