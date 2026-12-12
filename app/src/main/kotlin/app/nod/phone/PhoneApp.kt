package app.nod.phone

import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.telecom.TelecomManager
import androidx.core.content.ContextCompat
import app.nod.BuildConfig
import app.nod.guide.dial

// The sandbox build acts as the phone app for its own made-up phone, without holding the role.
val Context.isPhoneApp get() = BuildConfig.SANDBOX || getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_DIALER)

// Android accepts Nod as the phone app only while it opens phone numbers.
fun Context.openNumbers(on: Boolean) = packageManager.setComponentEnabledSetting(
    ComponentName(this, "app.nod.phone.Dialler"),
    if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DEFAULT,
    PackageManager.DONT_KILL_APP,
)

fun Context.may(permission: String) = BuildConfig.SANDBOX || ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

// Calls at once as the phone app, whose role brings the permission. Otherwise it fills in the number in the user's own phone app.
@Suppress("MissingPermission")
fun Context.call(number: String) =
    if (isPhoneApp && !BuildConfig.SANDBOX) getSystemService(TelecomManager::class.java).placeCall(Uri.fromParts("tel", number, null), Bundle()) else dial(number)

fun Context.appSettings() = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))

fun Context.message(number: String) = startActivity(Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null)))
