package com.ruwano.launcher.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat

/**
 * Returns a function that asks Android for permission to show notifications (Android 13 and newer), when a
 * feature that notifies is switched on. Without it the time-limit warning and the daily line stay silent.
 */
@Composable
fun rememberNotificationAsk(): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    return {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            val prefs = context.getSharedPreferences(ASK_PREFS, android.content.Context.MODE_PRIVATE)
            val activity = context.findActivity()
            val askedBefore = prefs.getBoolean(KEY_ASKED, false)
            val canAsk = activity == null || !askedBefore ||
                androidx.core.app.ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.POST_NOTIFICATIONS)
            if (canAsk) {
                prefs.edit().putBoolean(KEY_ASKED, true).apply()
                runCatching { launcher.launch(Manifest.permission.POST_NOTIFICATIONS) }
            } else if (com.ruwano.launcher.MainActivity.passes(context, android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)) {
                // Not where that page would be closed again (Guardian mode without the PIN); Protection has the same step.
                runCatching {
                    context.startActivity(
                        android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
                            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
            }
        }
    }
}

private const val ASK_PREFS = "ruwano_asks"
private const val KEY_ASKED = "notifications_asked"

private tailrec fun android.content.Context.findActivity(): android.app.Activity? = when (this) {
    is android.app.Activity -> this
    is android.content.ContextWrapper -> baseContext.findActivity()
    else -> null
}
