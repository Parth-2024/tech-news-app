package com.parth.technews.ui

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.text.format.DateUtils
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.parth.technews.BuildConfig
import com.parth.technews.R
import com.parth.technews.account.SyncState
import com.parth.technews.account.askGoogle
import com.parth.technews.data.Look
import java.io.IOException
import java.time.LocalTime
import kotlinx.coroutines.launch

private enum class Asking { Time, Look, Speed, SignOut, Delete, Privacy }

private val Look.label: Int
    @StringRes get() = when (this) {
        Look.System -> R.string.look_system
        Look.Light -> R.string.look_light
        Look.Dark -> R.string.look_dark
    }

/** Everything the reader can change, on one page. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    main: MainState,
    state: SettingsState,
    help: HelpState,
    snackbar: SnackbarHostState,
    openFollow: () -> Unit,
    writeFeedback: () -> Unit,
    readFeedback: () -> Unit,
    openLink: (String) -> Unit,
    onMain: (Action) -> Unit,
    onAction: (SettingsAction) -> Unit,
    close: () -> Unit,
) {
    val context = LocalContext.current
    var asking by rememberSaveable { mutableStateOf<Asking?>(null) }
    val access = rememberNotificationAccess()
    var exact by remember { mutableStateOf(exactAllowed(context)) }
    // The reader may have just come back from the phone's settings.
    LifecycleResumeEffect(Unit) {
        exact = exactAllowed(context)
        onMain(Action.AlarmAccessChanged)
        onPauseOrDispose {}
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings), Modifier.semantics { heading() }) },
                navigationIcon = { IconButton(close) { Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back)) } },
                colors = TopAppBarDefaults.topAppBarColors(scrolledContainerColor = MaterialTheme.colorScheme.surface),
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding), Alignment.TopCenter) {
            Column(Modifier.readable().padding(bottom = 24.dp)) {
                if (state.account.available) AccountPart(state.account, onAction, { asking = Asking.SignOut }, { asking = Asking.Delete })

                Part(R.string.channel_name) {
                    Choice(stringResource(R.string.time_label), clockText(main.time)) { asking = Asking.Time }
                    if (access.allowed && state.alerts.morning) ListItem(
                        { Text(stringResource(R.string.exact_title)) },
                        supportingContent = { Text(stringResource(if (exact) R.string.exact_on else R.string.exact_off)) },
                        trailingContent = if (exact || Build.VERSION.SDK_INT < 31) null else ({
                            TextButton({
                                context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, "package:${context.packageName}".toUri()))
                            }) { Text(stringResource(R.string.allow)) }
                        }),
                        colors = plain(),
                    )
                }

                Part(R.string.notifications) {
                    if (!access.allowed) ListItem(
                        { Text(stringResource(R.string.notify_off_title)) },
                        supportingContent = { Text(stringResource(R.string.notify_off)) },
                        trailingContent = { TextButton(access.ask) { Text(stringResource(R.string.allow)) } }, colors = plain(),
                    )
                    SwitchRow(R.string.channel_name, R.string.alert_morning, state.alerts.morning, access.allowed) { onAction(SettingsAction.SetMorning(it)) }
                    SwitchRow(R.string.evening_title, R.string.alert_evening, state.alerts.evening, access.allowed) { onAction(SettingsAction.SetEvening(it)) }
                    SwitchRow(R.string.channel_followed, R.string.alert_names, state.alerts.names, access.allowed) { onAction(SettingsAction.SetNames(it)) }
                    if (state.account.reader?.owner == true) SwitchRow(R.string.late_title, R.string.late_about, state.alerts.late, access.allowed) { onAction(SettingsAction.SetLate(it)) }
                }

                Part(R.string.reading) {
                    val names = main.followed.size
                    val topics = main.favourites.size
                    Choice(
                        stringResource(R.string.follow_row),
                        if (names + topics == 0) stringResource(R.string.follow_body)
                        else stringResource(R.string.follow_count, pluralStringResource(R.plurals.names, names, names), pluralStringResource(R.plurals.topics, topics, topics)),
                        openFollow,
                    )
                    Choice(stringResource(R.string.look), stringResource(state.look.label)) { asking = Asking.Look }
                    Choice(stringResource(R.string.listen_speed_row), speedText(state.speed)) { asking = Asking.Speed }
                }

                Part(R.string.about) {
                    val update = main.newest
                    ListItem(
                        { Text(stringResource(R.string.version, BuildConfig.VERSION_NAME)) },
                        supportingContent = { Text(if (update == null) stringResource(R.string.version_latest) else stringResource(R.string.update_title, update.versionName)) },
                        trailingContent = update?.let { { TextButton({ openLink(it.url) }) { Text(stringResource(R.string.update_get)) } } }, colors = plain(),
                    )
                    if (help.available) Choice(stringResource(R.string.feedback), stringResource(R.string.feedback_about), writeFeedback)
                    if (help.owner) Choice(stringResource(R.string.readers), stringResource(R.string.readers_about), readFeedback)
                    // The accounts and the crash reports are in the same place, so a build has both or neither.
                    if (state.account.available) SwitchRow(R.string.crash_title, R.string.crash_about, state.crashReports, true) { onAction(SettingsAction.SetCrashReports(it)) }
                    Choice(stringResource(R.string.privacy), stringResource(R.string.privacy_short)) { asking = Asking.Privacy }
                }
            }
        }
    }

    val done = { asking = null }
    when (asking) {
        Asking.Time -> TimeDialog(main.time, { onMain(Action.SetTime(it)) }, done)
        Asking.Look -> PickDialog(R.string.look, Look.entries, state.look, { stringResource(it.label) }, { onAction(SettingsAction.SetLook(it)) }, done)
        Asking.Speed -> PickDialog(R.string.listen_speed_row, Speeds, state.speed, { speedText(it) }, { onMain(Action.SetSpeed(it)) }, done)
        Asking.SignOut -> AlertDialog(
            done, { TextButton({ onAction(SettingsAction.SignOut); done() }) { Text(stringResource(R.string.sign_out)) } },
            dismissButton = { TextButton(done) { Text(stringResource(R.string.cancel)) } },
            title = { Text(stringResource(R.string.sign_out_title)) }, text = { Text(stringResource(R.string.sign_out_body)) },
        )
        Asking.Delete -> {
            val google = rememberGoogle({ onAction(SettingsAction.DeleteAccount(it)); done() }) { onAction(SettingsAction.GoogleFailed); done() }
            AlertDialog(
                done, { TextButton(google) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) } },
                dismissButton = { TextButton(done) { Text(stringResource(R.string.cancel)) } },
                title = { Text(stringResource(R.string.delete_title)) }, text = { Text(stringResource(R.string.delete_body)) },
            )
        }
        Asking.Privacy -> AlertDialog(
            done, { TextButton(done) { Text(stringResource(R.string.close)) } }, title = { Text(stringResource(R.string.privacy)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.privacy_phone))
                    if (state.account.available) {
                        Text(stringResource(R.string.privacy_account))
                        Text(stringResource(R.string.privacy_crashes))
                    }
                    if (help.available) Text(stringResource(R.string.privacy_help))
                    Text(stringResource(R.string.privacy_sites))
                }
            },
        )
        null -> {}
    }
}

@Composable
private fun AccountPart(state: AccountState, onAction: (SettingsAction) -> Unit, signOut: () -> Unit, delete: () -> Unit) = Part(R.string.account) {
    val reader = state.reader
    val busy: @Composable () -> Unit = { CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp) }
    if (reader == null) {
        val google = rememberGoogle({ onAction(SettingsAction.SignIn(it)) }) { onAction(SettingsAction.GoogleFailed) }
        ListItem(
            { Text(stringResource(R.string.signed_out_title)) }, supportingContent = { Text(stringResource(R.string.signed_out_body)) },
            trailingContent = busy.takeIf { state.busy }, colors = plain(),
        )
        Button(google, Modifier.padding(16.dp, 4.dp, 16.dp, 8.dp), enabled = !state.busy) { Text(stringResource(R.string.sign_in)) }
        return@Part
    }
    ListItem(
        { Text(reader.name?.ifBlank { null } ?: reader.email.orEmpty()) },
        supportingContent = if (reader.name.isNullOrBlank()) null else ({ Text(reader.email.orEmpty()) }),
        trailingContent = busy.takeIf { state.busy }, colors = plain(),
    )
    ListItem(
        { Text(stringResource(R.string.sync)) },
        supportingContent = {
            Text(
                when {
                    state.sync == SyncState.Running -> stringResource(R.string.syncing)
                    state.sync == SyncState.Failed -> stringResource(R.string.sync_failed)
                    state.syncedAt == null -> stringResource(R.string.sync_waiting)
                    else -> stringResource(R.string.synced, DateUtils.getRelativeDateTimeString(LocalContext.current, state.syncedAt, DateUtils.DAY_IN_MILLIS, DateUtils.WEEK_IN_MILLIS, 0))
                }
            )
        },
        trailingContent = { TextButton({ onAction(SettingsAction.SyncNow) }, enabled = state.sync != SyncState.Running && !state.busy) { Text(stringResource(R.string.sync_now)) } },
        colors = plain(),
    )
    FlowRow(Modifier.padding(horizontal = 4.dp)) {
        TextButton(signOut, enabled = !state.busy) { Text(stringResource(R.string.sign_out)) }
        TextButton(delete, enabled = !state.busy) { Text(stringResource(R.string.delete_account), color = MaterialTheme.colorScheme.error) }
    }
}

/** Returns what opens Google's window. Closing the window does nothing. */
@Composable
private fun rememberGoogle(got: (String) -> Unit, failed: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    return {
        if (!open) {
            open = true
            scope.launch {
                try {
                    askGoogle(context)?.let(got)
                } catch (_: IOException) {
                    failed()
                } finally {
                    open = false
                }
            }
        }
    }
}

@Composable
private fun plain() = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface)

@Composable
private fun Part(@StringRes title: Int, content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
    SheetHeading(stringResource(title))
    content()
}

/** A row that shows what is chosen and opens a way to change it. */
@Composable
private fun Choice(title: String, chosen: String, open: () -> Unit) =
    ListItem({ Text(title) }, Modifier.clickable(role = Role.Button, onClick = open), supportingContent = { Text(chosen) }, colors = plain())

@Composable
private fun SwitchRow(@StringRes title: Int, @StringRes about: Int, on: Boolean, enabled: Boolean, set: (Boolean) -> Unit) = ListItem(
    { Text(stringResource(title)) }, Modifier.toggleable(on, enabled, Role.Switch, onValueChange = set),
    supportingContent = { Text(stringResource(about)) }, trailingContent = { Switch(on && enabled, null, enabled = enabled) }, colors = plain(),
)

@Composable
private fun <T> PickDialog(@StringRes title: Int, choices: List<T>, chosen: T, text: @Composable (T) -> String, pick: (T) -> Unit, close: () -> Unit) = AlertDialog(
    close, { TextButton(close) { Text(stringResource(R.string.cancel)) } }, title = { Text(stringResource(title)) },
    text = {
        Column(Modifier.selectableGroup().verticalScroll(rememberScrollState())) {
            for (choice in choices) ListItem(
                { Text(text(choice)) }, Modifier.selectable(choice == chosen, role = Role.RadioButton) { pick(choice); close() },
                leadingContent = { RadioButton(choice == chosen, null) }, colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
            )
        }
    },
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(time: LocalTime, set: (LocalTime) -> Unit, close: () -> Unit) {
    val picker = rememberTimePickerState(time.hour, time.minute, android.text.format.DateFormat.is24HourFormat(LocalContext.current))
    TimePickerDialog(
        onDismissRequest = close,
        title = { Text(stringResource(R.string.time_label), Modifier.padding(bottom = 16.dp)) },
        confirmButton = { TextButton({ set(LocalTime.of(picker.hour, picker.minute)); close() }) { Text(stringResource(R.string.set_time)) } },
        dismissButton = { TextButton(close) { Text(stringResource(R.string.cancel)) } },
    ) { TimePicker(picker) }
}

private fun exactAllowed(context: Context) =
    Build.VERSION.SDK_INT < 31 || context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
