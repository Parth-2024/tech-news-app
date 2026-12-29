package com.parth.technews.ui

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.parth.technews.R
import java.time.LocalTime

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MorningSheet(time: LocalTime, onAction: (Action) -> Unit, close: () -> Unit) {
    val context = LocalContext.current
    var picking by rememberSaveable { mutableStateOf(false) }
    val access = rememberNotificationAccess()
    var exact by remember { mutableStateOf(exactAllowed(context)) }
    // The reader may have just come back from the phone's settings.
    LifecycleResumeEffect(Unit) {
        exact = exactAllowed(context)
        onAction(Action.AlarmAccessChanged)
        onPauseOrDispose {}
    }

    ModalBottomSheet(close) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp).navigationBarsPadding()) {
            Text(stringResource(R.string.channel_name), Modifier.padding(16.dp, 0.dp, 16.dp, 8.dp).semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
            val colors = ListItemDefaults.colors(containerColor = Color.Transparent)
            ListItem(
                { Text(stringResource(R.string.time_label)) }, Modifier.clickable(role = Role.Button) { picking = true }, colors = colors,
                trailingContent = { Text(clockText(time), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary) },
            )
            ListItem(
                { Text(stringResource(R.string.notify_title)) }, colors = colors,
                supportingContent = { Text(stringResource(if (access.allowed) R.string.notify_on else R.string.notify_off)) },
                trailingContent = {
                    if (!access.allowed) TextButton(access.ask) { Text(stringResource(R.string.allow)) }
                },
            )
            if (access.allowed) ListItem(
                { Text(stringResource(R.string.exact_title)) }, colors = colors,
                supportingContent = { Text(stringResource(if (exact) R.string.exact_on else R.string.exact_off)) },
                trailingContent = {
                    if (!exact && Build.VERSION.SDK_INT >= 31) TextButton({
                        context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, "package:${context.packageName}".toUri()))
                    }) { Text(stringResource(R.string.allow)) }
                },
            )
        }
    }
    if (picking) {
        val picker = rememberTimePickerState(time.hour, time.minute, android.text.format.DateFormat.is24HourFormat(context))
        TimePickerDialog(
            onDismissRequest = { picking = false },
            title = { Text(stringResource(R.string.time_label), Modifier.padding(bottom = 16.dp)) },
            confirmButton = {
                TextButton({ onAction(Action.SetTime(LocalTime.of(picker.hour, picker.minute))); picking = false }) { Text(stringResource(R.string.set_time)) }
            },
            dismissButton = { TextButton({ picking = false }) { Text(stringResource(R.string.cancel)) } },
        ) { TimePicker(picker) }
    }
}

private fun exactAllowed(context: Context) =
    Build.VERSION.SDK_INT < 31 || context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
