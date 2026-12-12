package app.nod

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.nod.ui.Mood
import app.nod.ui.Nod
import app.nod.ui.NodFace
import app.nod.ui.NodTheme
import app.nod.ui.Tone

// Debug builds only: shows the design system on one page to compare with design/. Its text is never shipped or translated.
class GalleryActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val prefs = Prefs(this)
        setContent { NodTheme(prefs.theme) { Gallery(prefs) } }
    }
}

@Composable
private fun Gallery(prefs: Prefs) = Column(
    Modifier.fillMaxSize().background(Nod.colors.background).safeDrawingPadding().verticalScroll(rememberScrollState()).padding(12.dp),
    Arrangement.spacedBy(12.dp),
) {
    Card {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ThemeMode.entries.forEach { mode ->
                val on = mode == prefs.theme
                Box(
                    Modifier.clip(CircleShape).background(if (on) Nod.colors.raised else Nod.colors.fill)
                        .clickable { prefs.theme = mode }.padding(horizontal = 20.dp, vertical = 14.dp),
                ) { Text(mode.name, color = if (on) Nod.colors.onRaised else Nod.colors.text, style = Nod.type.small, fontWeight = FontWeight.SemiBold) }
            }
        }
    }
    Card {
        Mood.entries.chunked(3).forEach { moods ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                moods.forEach { mood ->
                    Column {
                        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            NodFace(mood, 80.dp)
                            NodFace(mood, 20.dp)
                        }
                        Text(mood.name, style = Nod.type.small, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        Row(
            Modifier.clip(RoundedCornerShape(20.dp)).background(Nod.colors.raised).padding(12.dp),
            Arrangement.spacedBy(10.dp),
            Alignment.CenterVertically,
        ) {
            NodFace(Mood.Calm, 32.dp, onRaised = true)
            Text("Ask Nod", color = Nod.colors.onRaised, fontWeight = FontWeight.SemiBold)
        }
    }
    Card {
        Text("Display 28 ₹ Nod", style = Nod.type.display)
        Text("Title 22 அழைப்பு", style = Nod.type.title)
        Text("Body 16 कॉल semibold", fontWeight = FontWeight.SemiBold)
        Text("Body 16 regular")
        Text("Small 14 secondary", color = Nod.colors.secondary, style = Nod.type.small)
        Text("Caption 13", color = Nod.colors.secondary, style = Nod.type.caption)
    }
    Card {
        Caller(R.drawable.ic_police_car_fill, Tone.Scam, "Likely scam")
        Caller(R.drawable.ic_airplane_tilt_fill, Tone.Suspicious, "Suspicious")
        Caller(R.drawable.ic_bank_fill, Tone.Verified, "Verified line")
        Caller(R.drawable.ic_package_fill, Tone.Verified, "Verified line")
        Caller(R.drawable.ic_megaphone_simple_fill, Tone.Neutral, "Promotion")
        Caller(R.drawable.ic_user_fill, Tone.Neutral, "Unknown")
        Caller(R.drawable.ic_hand_coins_fill, Tone.Blocked, "Blocked")
        Caller(R.drawable.ic_prohibit_fill, Tone.Blocked, "Blocked")
        Caller(R.drawable.ic_user_fill, Tone.Urgent, "May be urgent")
    }
}

@Composable
private fun Card(content: @Composable () -> Unit) = Column(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Nod.colors.surface).padding(16.dp),
    Arrangement.spacedBy(12.dp),
) { content() }

@Composable
private fun Caller(@DrawableRes icon: Int, tone: Tone, label: String) =
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        val colors = Nod.colors.tone(tone)
        Box(Modifier.size(44.dp).background(colors.tint, CircleShape), Alignment.Center) {
            Icon(painterResource(icon), null, Modifier.size(22.dp), colors.icon)
        }
        Text(label, color = colors.text, style = Nod.type.small, fontWeight = FontWeight.SemiBold)
    }
