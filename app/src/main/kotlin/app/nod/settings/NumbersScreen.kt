package app.nod.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.nod.App
import app.nod.Page
import app.nod.R
import app.nod.call.Tag
import app.nod.call.TaggedNumber
import app.nod.call.Verdict
import app.nod.call.displayNumber
import app.nod.call.look
import app.nod.home.dayName
import app.nod.ui.CallRow
import app.nod.ui.Card
import app.nod.ui.GroupTitle
import app.nod.ui.Nod
import app.nod.ui.TopBar

@Composable
fun NumbersScreen(app: App, go: (Page) -> Unit, onBack: () -> Unit) = Column(Modifier.fillMaxSize().safeDrawingPadding()) {
    TopBar(onBack, stringResource(R.string.numbers_title))
    val tags by app.calls.tags().collectAsState(null)
    val (blocked, trusted) = (tags ?: return@Column).sortedByDescending { it.at }.partition { it.tag.blocks }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        if (blocked.isEmpty() && trusted.isEmpty()) Text(stringResource(R.string.numbers_none), Modifier.padding(24.dp), Nod.colors.secondary)
        Group(stringResource(R.string.blocked), blocked, Verdict.Blocked, go)
        Group(stringResource(R.string.numbers_trusted), trusted, Verdict.Safe, go)
    }
}

@Composable
private fun Group(title: String, numbers: List<TaggedNumber>, verdict: Verdict, go: (Page) -> Unit) {
    if (numbers.isEmpty()) return
    val look = verdict.look()
    GroupTitle(title)
    Card {
        numbers.forEachIndexed { i, it ->
            if (i > 0) HorizontalDivider(color = Nod.colors.divider)
            Box(Modifier.clickable(null, null, role = Role.Button) { go(Page.Caller(it.number)) }) {
                CallRow(look.icon, look.tone, displayNumber(it.number), stringResource(it.tag.label()), dayName(LocalContext.current, it.at)) {
                    Icon(painterResource(R.drawable.ic_caret_right), null, Modifier.size(18.dp), Nod.colors.ring)
                }
            }
        }
    }
}

@StringRes
private fun Tag.label() = when (this) {
    Tag.Scam -> R.string.after_scam
    Tag.Telemarketer -> R.string.tag_telemarketer
    Tag.LoanAgent -> R.string.tag_loan
    Tag.Delivery -> R.string.tag_delivery
    Tag.Fine -> R.string.safe
}
