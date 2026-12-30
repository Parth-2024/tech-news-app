package com.parth.technews.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.parth.technews.R
import com.parth.technews.data.Feedback
import com.parth.technews.data.MAX_FEEDBACK
import com.parth.technews.data.MAX_QUESTION
import com.parth.technews.data.Story
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeParseException

/** A field for a question about [story], with the answers below it, newest first. */
@Composable
fun AskPart(story: Story, state: HelpState, onAction: (HelpAction) -> Unit) {
    var typed by rememberSaveable(story.id) { mutableStateOf("") }
    val asked = state.asked.filter { it.storyId == story.id }
    val waiting = asked.any { it.answer == null && it.problem == null }
    val focus = LocalFocusManager.current
    val type = MaterialTheme.typography
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    val ask: (String) -> Unit = { question ->
        if (question.isNotBlank() && !waiting) {
            onAction(HelpAction.Ask(story, question))
            typed = ""
            focus.clearFocus()
        }
    }
    Text(stringResource(R.string.ask_title), Modifier.padding(top = 28.dp).semantics { heading() }, style = type.titleMedium)
    OutlinedTextField(
        typed, { typed = it.take(MAX_QUESTION) }, Modifier.fillMaxWidth().padding(top = 4.dp), maxLines = 4,
        label = { Text(stringResource(R.string.ask_hint)) },
        trailingIcon = { if (typed.isNotBlank()) TextButton({ ask(typed) }, enabled = !waiting) { Text(stringResource(R.string.ask)) } },
        keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Send), keyboardActions = KeyboardActions { ask(typed) },
    )
    if (asked.isEmpty()) FlowRow(Modifier.padding(top = 4.dp), Arrangement.spacedBy(8.dp)) {
        for (idea in listOf(stringResource(R.string.ask_simply), stringResource(R.string.ask_short))) SuggestionChip({ ask(idea) }, { Text(idea) })
    }
    else Surface(Modifier.padding(top = 12.dp).fillMaxWidth(), MaterialTheme.shapes.large, MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(16.dp).semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(16.dp)) {
            asked.forEach {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(it.question, style = type.titleMedium)
                    when {
                        it.answer != null -> Text(it.answer, style = type.bodyLarge)
                        it.problem != null -> {
                            Text(stringResource(it.problem), style = type.bodyLarge, color = quiet)
                            if (it.problem == R.string.ask_failed) TextButton({ ask(it.question) }, enabled = !waiting) { Text(stringResource(R.string.try_again)) }
                        }
                        else -> Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                            Text(stringResource(R.string.ask_waiting), style = type.bodyLarge, color = quiet)
                        }
                    }
                }
            }
            if (asked.any { it.answer != null }) Text(stringResource(R.string.ask_note), style = type.bodySmall, color = quiet)
        }
    }
}

/** Writes to whoever runs the app, about [story] or about the app. What is typed stays until it has been sent. */
@Composable
fun FeedbackSheet(story: Story?, state: HelpState, onAction: (HelpAction) -> Unit, close: () -> Unit) {
    var typed by rememberSaveable { mutableStateOf("") }
    Sheet(stringResource(if (story == null) R.string.feedback else R.string.report), story?.headline, close) {
        OutlinedTextField(
            typed, { typed = it.take(MAX_FEEDBACK); if (state.sendProblem != null) onAction(HelpAction.Typing) },
            Modifier.fillMaxWidth().padding(16.dp, 8.dp), enabled = !state.sending, minLines = 4, maxLines = 10, isError = state.sendProblem != null,
            label = { Text(stringResource(if (story == null) R.string.feedback_hint else R.string.report_hint)) },
            supportingText = { Text(stringResource(state.sendProblem ?: R.string.feedback_note), Modifier.semantics { liveRegion = LiveRegionMode.Polite }) },
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences),
        )
        Button({ onAction(HelpAction.Send(typed, story)) }, Modifier.padding(16.dp, 4.dp).align(Alignment.End), enabled = typed.isNotBlank() && !state.sending) {
            Text(stringResource(if (state.sending) R.string.sending else R.string.send))
        }
    }
}

/** Everything readers wrote. Only the owner can open it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedbackScreen(state: HelpState, onAction: (HelpAction) -> Unit, close: () -> Unit) {
    var removing by rememberSaveable { mutableStateOf<Long?>(null) }
    LaunchedEffect(Unit) { onAction(HelpAction.LoadFeedback) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.readers), Modifier.semantics { heading() }) },
                navigationIcon = { IconButton(close) { Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back)) } },
                colors = TopAppBarDefaults.topAppBarColors(scrolledContainerColor = MaterialTheme.colorScheme.surface),
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), Alignment.TopCenter) {
            val list = state.feedback
            when {
                state.loadFailed && list.isNullOrEmpty() -> Message(R.string.readers_failed, stringResource(R.string.readers_failed_body), stringResource(R.string.try_again)) { onAction(HelpAction.LoadFeedback) }
                list == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                list.isEmpty() -> Message(R.string.readers_none, stringResource(R.string.readers_none_body))
                else -> LazyColumn(Modifier.readable()) {
                    if (state.loadFailed) item { Text(stringResource(R.string.readers_failed_body), Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    items(list, { it.id }) { one ->
                        FeedbackRow(one, !state.loading) { removing = one.id }
                        HorizontalDivider()
                    }
                }
            }
        }
    }
    removing?.let { id ->
        val done = { removing = null }
        AlertDialog(
            done, { TextButton({ onAction(HelpAction.Remove(id)); done() }) { Text(stringResource(R.string.remove)) } },
            dismissButton = { TextButton(done) { Text(stringResource(R.string.cancel)) } },
            title = { Text(stringResource(R.string.remove_title)) }, text = { Text(stringResource(R.string.remove_body)) },
        )
    }
}

@Composable
private fun FeedbackRow(one: Feedback, enabled: Boolean, remove: () -> Unit) = Column(Modifier.fillMaxWidth().padding(16.dp, 16.dp, 16.dp, 4.dp)) {
    val type = MaterialTheme.typography
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    Text(one.text, style = type.bodyLarge)
    if (one.headline != null) Text(stringResource(R.string.about_story, one.headline), Modifier.padding(top = 8.dp), style = type.bodyMedium)
    val day = remember(one.at) { localDay(one.at) }?.let { dayText(it) } ?: one.at
    Text(stringResource(R.string.sent_from, day, one.app), Modifier.padding(top = 8.dp), style = type.bodySmall, color = quiet)
    TextButton(remove, Modifier.align(Alignment.End), enabled = enabled) { Text(stringResource(R.string.remove)) }
}

/** The day of [at] on this phone, or null if it can't be read. */
private fun localDay(at: String): String? = try {
    OffsetDateTime.parse(at).atZoneSameInstant(ZoneId.systemDefault()).toLocalDate().toString()
} catch (_: DateTimeParseException) {
    null
}
