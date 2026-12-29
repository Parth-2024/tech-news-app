package com.parth.technews.ui

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect

/** Whether the app may notify, and [ask] to change that. */
class NotificationAccess(val allowed: Boolean, val ask: () -> Unit)

@Composable
fun rememberNotificationAccess(): NotificationAccess {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(notificationsOn(context)) }
    // The reader may have just come back from the phone's settings.
    LifecycleResumeEffect(Unit) {
        allowed = notificationsOn(context)
        onPauseOrDispose {}
    }
    val openSettings = {
        context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
    }
    // Android stops asking after two refusals, so a refusal opens the settings page instead.
    val launcher = rememberLauncherForActivityResult(RequestPermission()) { granted -> allowed = granted; if (!granted) openSettings() }
    return NotificationAccess(allowed) {
        if (Build.VERSION.SDK_INT >= 33) launcher.launch(Manifest.permission.POST_NOTIFICATIONS) else openSettings()
    }
}

private fun notificationsOn(context: Context) = context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
