package app.nod.setup

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.nod.BuildConfig
import app.nod.R
import app.nod.app
import app.nod.ui.Mood
import app.nod.ui.Nod
import app.nod.ui.NodButton
import app.nod.ui.NodFace
import app.nod.ui.Paragraph
import app.nod.ui.RadioDot
import app.nod.ui.Screen
import app.nod.ui.SwitchLook
import app.nod.ui.Tone
import app.nod.ui.rise
import app.nod.ui.softShadow

// In the order they are asked for. Screen, row and the two taps name what Android shows next.
enum class Permission(
    @StringRes val task: Int,
    @StringRes val screen: Int,
    @StringRes val row: Int,
    @StringRes val dialogTap: Int,
    @StringRes val settingsTap: Int,
    @StringRes val dialogHint: Int,
    @StringRes val settingsHint: Int,
    @StringRes val title: Int,
    @StringRes val reason: Int,
) {
    CheckCalls(R.string.check_task, R.string.check_screen, R.string.check_row, R.string.check_row, R.string.check_list, R.string.check_hint, R.string.check_hint_settings, R.string.check_title, R.string.check_reason),
    ShowLabels(R.string.labels_task, R.string.labels_screen, R.string.labels_row, R.string.labels_row, R.string.labels_row, R.string.labels_hint, R.string.labels_hint, R.string.labels_title, R.string.labels_reason),
    Notify(R.string.notify_task, R.string.notify_screen, R.string.notify_row, R.string.notify_allow, R.string.notify_row, R.string.notify_hint, R.string.hint_turn_on, R.string.notify_title, R.string.notify_reason);

    fun allowed(context: Context) = when (this) {
        CheckCalls -> context.getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_CALL_SCREENING)
        ShowLabels -> Settings.canDrawOverlays(context)
        Notify -> NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun settings(context: Context) = when (this) {
        CheckCalls -> Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
        ShowLabels -> Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, "package:${context.packageName}".toUri())
        Notify -> Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    }
}

fun nextPermission(context: Context) = if (BuildConfig.SANDBOX) null else Permission.entries.find { !it.allowed(context) }

// Without onBack it stands alone: setup is over, but a permission was taken away since.
@Composable
fun PermissionScreen(onBack: (() -> Unit)? = null, onDone: () -> Unit) {
    val context = LocalContext.current
    var step by remember { mutableStateOf(nextPermission(context) ?: Permission.Notify) }
    // After repeated refusals Android stops showing its dialogs, so a refused step switches to the settings page instead.
    var refused by rememberSaveable(step) { mutableStateOf(false) }
    val askActivity = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { refused = !step.allowed(context) }
    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refused = !step.allowed(context) }
    // Permissions can change in Android's settings at any time, so look again on every return.
    LifecycleResumeEffect(Unit) {
        nextPermission(context)?.let { step = it } ?: onDone()
        onPauseOrDispose {}
    }
    val viaSettings = refused || step == Permission.ShowLabels || (step == Permission.Notify && Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU)
    val ask = {
        when {
            viaSettings -> askActivity.launch(step.settings(context))
            step == Permission.CheckCalls -> askActivity.launch(context.getSystemService(RoleManager::class.java).createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING))
            else -> askPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    Screen(
        header = { if (onBack != null) SetupHeader(2, onBack) },
        footer = { NodButton(stringResource(if (viaSettings) R.string.open_settings else R.string.continue_), ask) },
    ) {
        if (viaSettings) SystemPreview(step, step.settingsHint, step.settingsTap) else SystemPreview(step, step.dialogHint, step.dialogTap)
        Column(Modifier.rise(2).padding(start = 24.dp, top = 28.dp, end = 24.dp), Arrangement.spacedBy(8.dp)) {
            Text(stringResource(step.title), Modifier.semantics { heading() }, style = Nod.type.display)
            Paragraph(stringResource(step.reason))
        }
        Column(Modifier.rise(3).padding(horizontal = 24.dp, vertical = 24.dp), Arrangement.spacedBy(12.dp)) {
            Permission.entries.forEach { Task(it, step) }
        }
    }
}

@Composable
private fun Task(permission: Permission, current: Permission) =
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        when {
            permission < current -> Box(Modifier.size(24.dp).background(Nod.colors.tone(Tone.Verified).icon, CircleShape), Alignment.Center) {
                Icon(painterResource(R.drawable.ic_check_bold), null, Modifier.size(14.dp), Nod.colors.surface)
            }
            permission == current -> RadioDot(true, 24.dp)
            else -> Box(Modifier.size(24.dp).border(2.dp, Nod.colors.off, CircleShape))
        }
        val now = permission == current
        Text(stringResource(permission.task), color = if (now) Nod.colors.text else Nod.colors.secondary, fontWeight = if (now) FontWeight.SemiBold else null)
    }

// A picture of Android's own screen, so people recognise it. TalkBack skips the fake controls and reads the hint.
@Composable
private fun SystemPreview(step: Permission, @StringRes hint: Int, @StringRes tap: Int) = Column(
    Modifier.rise(1).padding(start = 12.dp, top = 8.dp, end = 12.dp).fillMaxWidth()
        .background(Nod.colors.divider, RoundedCornerShape(24.dp)).padding(20.dp),
    Arrangement.spacedBy(16.dp),
) {
    val card = RoundedCornerShape(20.dp)
    // Android speaks the phone's language, even when Nod has been set to another one.
    val phone = LocalContext.current.app
    Text(stringResource(R.string.permission_preview), style = Nod.type.caption, fontWeight = FontWeight.SemiBold)
    Column(
        Modifier.clearAndSetSemantics {}.softShadow(card, 12.dp).background(Nod.colors.surface, card).padding(16.dp),
        Arrangement.spacedBy(12.dp),
    ) {
        Text(phone.getString(step.screen), color = Nod.colors.secondary, style = Nod.type.caption)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            NodFace(Mood.Calm, 36.dp)
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.app_name), fontWeight = FontWeight.SemiBold)
                Text(phone.getString(step.row), color = Nod.colors.secondary, style = Nod.type.caption)
            }
            if (step == Permission.CheckCalls) RadioDot(true) else Box(Modifier.border(4.dp, Nod.colors.off, CircleShape).padding(4.dp)) { SwitchLook(true) }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(R.drawable.ic_info), null, Modifier.size(16.dp))
        Text(stringResource(hint, phone.getString(tap)), style = Nod.type.caption)
    }
}
