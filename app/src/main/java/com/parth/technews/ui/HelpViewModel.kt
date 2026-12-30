package com.parth.technews.ui

import android.os.Build
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.parth.technews.BuildConfig
import com.parth.technews.R
import com.parth.technews.account.Account
import com.parth.technews.account.AccountGoneException
import com.parth.technews.data.Feedback
import com.parth.technews.data.Help
import com.parth.technews.data.HelpException
import com.parth.technews.data.HelpProblem
import com.parth.technews.data.Settings
import com.parth.technews.data.Story
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A question about a story. With neither an answer nor a problem, it is still being answered. */
data class Asked(val storyId: String, val question: String, val answer: String? = null, @StringRes val problem: Int? = null)

data class HelpState(
    val available: Boolean = false,
    /** Newest first. */
    val asked: List<Asked> = emptyList(),
    val sending: Boolean = false,
    @StringRes val sendProblem: Int? = null,
    /** Whether this reader may read everyone's feedback. */
    val owner: Boolean = false,
    /** Null until it has been fetched. */
    val feedback: List<Feedback>? = null,
    val loading: Boolean = false,
    val loadFailed: Boolean = false,
)

sealed interface HelpAction {
    data class Ask(val story: Story, val question: String) : HelpAction
    data class Send(val text: String, val story: Story?) : HelpAction

    /** The reader is writing again, so an old problem no longer matters. */
    data object Typing : HelpAction
    data object LoadFeedback : HelpAction
    data class Remove(val id: Long) : HelpAction
    data object OpenFeedback : HelpAction
}

@HiltViewModel
class HelpViewModel @Inject constructor(private val help: Help, private val account: Account, private val settings: Settings) : ViewModel() {
    private val now = MutableStateFlow(HelpState(help.available))
    val state = combine(now, account.reader) { state, reader -> state.copy(owner = help.available && reader?.owner == true) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, HelpState(help.available))

    private val sentOnes = Channel<Unit>(Channel.CONFLATED)

    /** One item each time feedback has been sent. */
    val sent = sentOnes.receiveAsFlow()

    private val opened = Channel<Unit>(Channel.CONFLATED)

    /** One item each time the notification about new feedback is tapped. */
    val feedbackOpened = opened.receiveAsFlow()

    fun onAction(action: HelpAction) {
        when (action) {
            is HelpAction.Ask -> ask(action.story, action.question.trim())
            is HelpAction.Send -> send(action.text.trim(), action.story)
            HelpAction.Typing -> now.update { it.copy(sendProblem = null) }
            HelpAction.LoadFeedback -> load { }
            is HelpAction.Remove -> load { token -> help.remove(token, action.id) }
            HelpAction.OpenFeedback -> opened.trySend(Unit)
        }
    }

    private fun ask(story: Story, question: String) {
        val waiting = now.value.asked.any { it.storyId == story.id && it.answer == null && it.problem == null }
        if (question.isEmpty() || waiting) return
        val asked = Asked(story.id, question)
        // Asking the same again replaces the old answer.
        now.update { state -> state.copy(asked = listOf(asked) + state.asked.filterNot { it.storyId == story.id && it.question == question }) }
        viewModelScope.launch {
            val done = try {
                asked.copy(answer = help.ask(story, question))
            } catch (error: HelpException) {
                asked.copy(problem = error.problem.askText)
            }
            now.update { state -> state.copy(asked = state.asked.map { if (it === asked) done else it }) }
        }
    }

    private fun send(text: String, story: Story?) {
        if (text.isEmpty() || now.value.sending) return
        now.update { it.copy(sending = true, sendProblem = null) }
        viewModelScope.launch {
            val problem = try {
                help.send(text, story, "${BuildConfig.VERSION_NAME}, Android ${Build.VERSION.RELEASE}")
                null
            } catch (error: HelpException) {
                if (error.problem == HelpProblem.Offline) R.string.feedback_failed else R.string.feedback_limit
            }
            now.update { it.copy(sending = false, sendProblem = problem) }
            if (problem == null) sentOnes.trySend(Unit)
        }
    }

    private fun load(first: suspend (token: String) -> Unit) {
        if (now.value.loading) return
        now.update { it.copy(loading = true, loadFailed = false) }
        viewModelScope.launch {
            val got = try {
                account.pass()?.token?.let { token ->
                    first(token)
                    help.feedback(token)
                }
            } catch (_: HelpException) {
                null
            } catch (_: IOException) {
                null
            } catch (_: AccountGoneException) {
                null
            }
            now.update { it.copy(loading = false, loadFailed = got == null, feedback = got ?: it.feedback) }
            got?.maxOfOrNull { it.id }?.let { settings.setFeedbackSeen(it) }
        }
    }
}

private val HelpProblem.askText: Int
    @StringRes get() = when (this) {
        HelpProblem.Offline -> R.string.ask_failed
        HelpProblem.MyLimit -> R.string.ask_my_limit
        HelpProblem.EveryonesLimit -> R.string.ask_all_limit
        HelpProblem.StoryGone -> R.string.ask_gone
    }
