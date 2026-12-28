package com.parth.technews.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.parth.technews.R
import com.parth.technews.data.Story
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@Composable
fun BoxScope.NewsScreen(
    state: MainState,
    list: LazyListState,
    openLink: (String) -> Unit,
    changeTime: () -> Unit,
    onAction: (Action) -> Unit,
) {
    val edition = state.edition
    val time = clockText(state.time)
    if (edition == null) {
        when {
            state.waiting -> Message(R.string.first_title, stringResource(R.string.first_waiting, time), stringResource(R.string.morning_change), changeTime)
            state.failed -> Message(R.string.none_title, stringResource(R.string.none_body), stringResource(R.string.try_again)) { onAction(Action.Refresh(true)) }
            state.refreshing -> Unit
            else -> CircularProgressIndicator(Modifier.align(Alignment.Center))
        }
        return
    }
    val count = edition.stories.size
    LazyColumn(
        Modifier.fillMaxSize(), list, PaddingValues(16.dp, 0.dp, 16.dp, 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item(key = "date") {
            Text(
                pluralStringResource(R.plurals.edition_line, count, count, dayText(edition.edition)),
                Modifier.readable, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (state.late) item(key = "late") {
            Text(stringResource(R.string.old_edition), Modifier.readable, style = MaterialTheme.typography.bodyMedium)
        }
        if (!state.timeChosen) item(key = "welcome") {
            Card(Modifier.readable, colors = CardDefaults.cardColors(MaterialTheme.colorScheme.primaryContainer), shape = MaterialTheme.shapes.large) {
                Column(Modifier.padding(16.dp, 16.dp, 16.dp, 8.dp)) {
                    Text(stringResource(R.string.welcome_title), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.welcome_body, time), Modifier.padding(top = 4.dp, bottom = 8.dp), style = MaterialTheme.typography.bodyMedium)
                    Row(Modifier.align(Alignment.End), Arrangement.spacedBy(8.dp)) {
                        TextButton({ onAction(Action.SetTime(state.time)) }) { Text(stringResource(R.string.keep_time, time)) }
                        Button(changeTime) { Text(stringResource(R.string.change_time)) }
                    }
                }
            }
        }
        items(edition.stories, { it.id }) { story ->
            val saved = story.id in state.savedIds
            StoryCard(story, saved, openLink) { onAction(if (saved) Action.Unsave(story) else Action.Save(story)) }
        }
        item(key = "end") {
            Text(
                stringResource(R.string.end_of_edition, time), Modifier.readable.padding(24.dp, 16.dp),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
fun BoxScope.SavedScreen(state: MainState, openLink: (String) -> Unit, remove: (Story) -> Unit) {
    if (state.saved.isEmpty()) {
        if (state.loaded) Message(R.string.saved_empty_title, stringResource(R.string.saved_empty_body))
        return
    }
    LazyColumn(
        Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        items(state.saved, { it.id }) { story ->
            StoryCard(story, true, openLink, Modifier.animateItem()) { remove(story) }
        }
    }
}

@Composable
private fun StoryCard(story: Story, saved: Boolean, openLink: (String) -> Unit, modifier: Modifier = Modifier, toggle: () -> Unit) {
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    Card(
        modifier.readable, shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLowest), elevation = CardDefaults.cardElevation(1.dp),
    ) {
        Column(Modifier.padding(16.dp, 16.dp, 16.dp, 4.dp), Arrangement.spacedBy(8.dp)) {
            Text(story.headline, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            Text(story.summary, style = MaterialTheme.typography.bodyLarge)
            if (story.why.isNotBlank()) Text(stringResource(R.string.why, story.why), style = MaterialTheme.typography.bodyMedium, color = quiet)
        }
        Row(Modifier.fillMaxWidth().padding(4.dp, 0.dp, 4.dp, 4.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            TextButton({ openLink(story.url) }, Modifier.weight(1f, fill = false)) { Text(stringResource(R.string.open_story, story.source)) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(story.topic, style = MaterialTheme.typography.labelLarge, color = quiet)
                IconToggleButton(saved, { toggle() }) {
                    Icon(
                        painterResource(if (saved) R.drawable.ic_bookmark_filled else R.drawable.ic_bookmark),
                        stringResource(if (saved) R.string.unsave_story else R.string.save_story),
                    )
                }
            }
        }
    }
}

@Composable
fun clockText(time: LocalTime): String {
    val pattern = if (android.text.format.DateFormat.is24HourFormat(LocalContext.current)) "HH:mm" else "h:mm a"
    return time.format(DateTimeFormatter.ofPattern(pattern, LocalConfiguration.current.locales[0]))
}

@Composable
fun dayText(date: String): String =
    LocalDate.parse(date).format(DateTimeFormatter.ofPattern("EEEE d MMMM", LocalConfiguration.current.locales[0]))
