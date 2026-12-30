package com.parth.technews.ui

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.parth.technews.R
import com.parth.technews.account.Account
import com.parth.technews.account.AccountGoneException
import com.parth.technews.account.AccountSync
import com.parth.technews.account.Reader
import com.parth.technews.account.SyncState
import com.parth.technews.data.Look
import com.parth.technews.data.Settings
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AccountState(
    /** False in a build that has no accounts. */
    val available: Boolean = false,
    val reader: Reader? = null,
    val sync: SyncState = SyncState.Idle,
    val syncedAt: Long? = null,
    /** Signing in, signing out or deleting. */
    val busy: Boolean = false,
)

data class Alerts(val morning: Boolean = true, val evening: Boolean = true, val names: Boolean = true, val late: Boolean = true)

data class SettingsState(val account: AccountState = AccountState(), val alerts: Alerts = Alerts(), val look: Look = Look.System, val speed: Float = 1f, val crashReports: Boolean = true)

sealed interface SettingsAction {
    /** [googleToken] comes from Google's window. */
    data class SignIn(val googleToken: String) : SettingsAction
    data object GoogleFailed : SettingsAction
    data object SignOut : SettingsAction
    data class DeleteAccount(val googleToken: String) : SettingsAction
    data object SyncNow : SettingsAction
    data class SetLook(val look: Look) : SettingsAction
    data class SetMorning(val on: Boolean) : SettingsAction
    data class SetEvening(val on: Boolean) : SettingsAction
    data class SetNames(val on: Boolean) : SettingsAction
    data class SetLate(val on: Boolean) : SettingsAction
    data class SetCrashReports(val on: Boolean) : SettingsAction
}

@HiltViewModel
class SettingsViewModel @Inject constructor(private val settings: Settings, private val account: Account, private val sync: AccountSync) : ViewModel() {
    private val busy = MutableStateFlow(false)
    private val told = Channel<Int>(Channel.CONFLATED)

    /** Short messages to show once, as string resources. */
    val messages = told.receiveAsFlow()

    private val accountState = combine(account.reader, sync.state, sync.lastDone, busy) { reader, sync, at, busy -> AccountState(account.available, reader, sync, at, busy) }
    private val alerts = combine(settings.morningAlerts, settings.eveningAlerts, settings.nameAlerts, settings.lateAlert, ::Alerts)

    val state = combine(accountState, alerts, settings.look, settings.speed, settings.crashReports, ::SettingsState).stateIn(viewModelScope, SharingStarted.Eagerly, SettingsState())

    /** The chosen look, or null until it has been read from the phone. */
    val look = settings.look.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun onAction(action: SettingsAction) {
        when (action) {
            is SettingsAction.SignIn -> work(R.string.sign_in_failed) { account.signIn(action.googleToken) }
            SettingsAction.GoogleFailed -> told.trySend(R.string.sign_in_failed)
            SettingsAction.SignOut -> work(R.string.sign_in_failed, R.string.signed_out) { sync.signOut() }
            is SettingsAction.DeleteAccount -> work(R.string.delete_failed, R.string.deleted) { sync.delete(action.googleToken) }
            SettingsAction.SyncNow -> viewModelScope.launch { sync.sync() }
            is SettingsAction.SetLook -> viewModelScope.launch { settings.setLook(action.look) }
            is SettingsAction.SetMorning -> viewModelScope.launch { settings.setMorningAlerts(action.on) }
            is SettingsAction.SetEvening -> viewModelScope.launch { settings.setEveningAlerts(action.on) }
            is SettingsAction.SetNames -> viewModelScope.launch { settings.setNameAlerts(action.on) }
            is SettingsAction.SetLate -> viewModelScope.launch { settings.setLateAlert(action.on) }
            is SettingsAction.SetCrashReports -> viewModelScope.launch { settings.setCrashReports(action.on) }
        }
    }

    private fun work(@StringRes failed: Int, @StringRes done: Int? = null, block: suspend () -> Unit) {
        if (busy.value) return
        busy.value = true
        viewModelScope.launch {
            val message = try {
                block()
                done
            } catch (_: IOException) {
                failed
            } catch (_: AccountGoneException) {
                failed
            }
            busy.value = false
            message?.let { told.trySend(it) }
        }
    }
}
