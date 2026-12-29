package com.parth.technews.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.parth.technews.R
import com.parth.technews.data.PhonePhotos
import com.parth.technews.data.Story
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@Composable
fun BoxScope.NewsScreen(
    state: MainState,
    list: LazyListState,
    open: (Story) -> Unit,
    photo: PhotoModifier,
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
                Modifier.readable(), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (state.late) item(key = "late") {
            Text(stringResource(R.string.old_edition), Modifier.readable(), style = MaterialTheme.typography.bodyMedium)
        }
        if (!state.timeChosen) item(key = "welcome") {
            Card(Modifier.readable(), colors = CardDefaults.cardColors(MaterialTheme.colorScheme.primaryContainer), shape = MaterialTheme.shapes.large) {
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
        items(edition.stories, { it.id }) { StoryCard(it, open, photo) }
        item(key = "end") {
            Text(
                stringResource(R.string.end_of_edition, time), Modifier.readable().padding(24.dp, 16.dp),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
fun BoxScope.SavedScreen(state: MainState, list: LazyListState, open: (Story) -> Unit, photo: PhotoModifier) {
    if (state.saved.isEmpty()) {
        if (state.loaded) Message(R.string.saved_empty_title, stringResource(R.string.saved_empty_body))
        return
    }
    LazyColumn(
        Modifier.fillMaxSize(), list, PaddingValues(16.dp, 0.dp, 16.dp, 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        items(state.saved, { it.id }) { StoryCard(it, open, photo) }
    }
}

/** Joins a story's photo in the list to the one on its page, so it grows into place. */
typealias PhotoModifier = @Composable (Story) -> Modifier

@Composable
private fun StoryCard(story: Story, open: (Story) -> Unit, photo: PhotoModifier) {
    Card(
        { open(story) }, Modifier.readable(), shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLowest), elevation = CardDefaults.cardElevation(1.dp),
    ) {
        StoryPhoto(story, photo(story))
        Text(story.headline, Modifier.padding(16.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
    }
}

/** The publisher's photo. Takes no space when there is none or it can't be loaded. */
@Composable
fun StoryPhoto(story: Story, modifier: Modifier = Modifier, onMissing: () -> Unit = {}) {
    val context = LocalContext.current
    val source = remember(story.id, story.image) { PhonePhotos.source(context, story) }
    var failed by remember(source) { mutableStateOf(source == null) }
    if (failed) return
    AsyncImage(
        source, null, modifier.fillMaxWidth().aspectRatio(16 / 9f).background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentScale = ContentScale.Crop, onError = { failed = true; onMissing() },
    )
}

@Composable
fun clockText(time: LocalTime): String {
    val pattern = if (android.text.format.DateFormat.is24HourFormat(LocalContext.current)) "HH:mm" else "h:mm a"
    return time.format(DateTimeFormatter.ofPattern(pattern, LocalConfiguration.current.locales[0]))
}

@Composable
fun dayText(date: String): String =
    LocalDate.parse(date).format(DateTimeFormatter.ofPattern("EEEE d MMMM", LocalConfiguration.current.locales[0]))
