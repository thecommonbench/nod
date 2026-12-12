package app.nod

import app.nod.sync.Content
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class GuideTest {
    private val content = Content.parse(File("../content/content.json").readText())

    private fun check(said: String, expected: String?) = assertEquals(said, expected, content.matching(said)?.id)

    @Test fun `finds the scam in plain words`() {
        check("They said I'm under digital arrest!", "arrest")
        check("Police say a parcel in my name has drugs", "arrest")
        check("Bank asked for my OTP", "otp")
        check("my account will be blocked, update KYC", "otp")
        check("My parcel is stuck in customs, pay a fee", "parcel")
        check("TRAI said my SIM will be cut in 2 hours", "sim")
        check("loan app says it will call my contacts", "loan")
        check("Missed call from +44", "abroad")
    }

    @Test fun `understands Tamil, also mixed with English`() {
        check("வங்கி என் OTP கேட்டது", "otp")
        check("+44 மிஸ்டு கால்", "abroad")
        check("நான் டிஜிட்டல் கைதில் இருப்பதாகச் சொன்னார்கள்", "arrest")
        check("பார்சல் கஸ்டம்ஸில் நிற்கிறது, பணம் கட்டச் சொன்னார்கள்", "parcel")
        check("என் சிம் துண்டிக்கப்படும் என்றார்கள்", "sim")
        check("கடன் ஆப் மிரட்டுகிறது", "loan")
    }

    @Test fun `stays unsure about everyday calls`() {
        listOf("", "hello", "My bank sent a letter", "police passport verification", "a simple question", "parcel arrived", "missed call from +91 87654 32109", "வணக்கம்", "பார்சல் வந்தது").forEach { check(it, null) }
    }
}
