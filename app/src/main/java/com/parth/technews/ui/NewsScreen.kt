package com.parth.technews.ui

import android.content.Intent
import androidx.annotation.StringRes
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import com.parth.technews.R
import com.parth.technews.audio.Listening
import com.parth.technews.data.Edition
import com.parth.technews.data.PhonePhotos
import com.parth.technews.data.Story
import com.parth.technews.data.mentions
import com.parth.technews.data.place
import com.parth.technews.data.Place
import com.parth.technews.data.yoursFirst
import com.parth.technews.data.topicsOf
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay

@Composable
fun BoxScope.NewsScreen(
    state: MainState,
    pastDay: Edition?,
    list: LazyListState,
    pickedTopic: String?,
    pickTopic: (String?) -> Unit,
    open: (Story) -> Unit,
    photo: PhotoModifier,
    changeTime: () -> Unit,
    openDays: () -> Unit,
    openTopics: () -> Unit,
    openWeek: () -> Unit,
    openLink: (String) -> Unit,
    onAction: (Action) -> Unit,
) {
    val edition = pastDay ?: state.edition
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
    val ordered = remember(edition, state.favourites, state.followed) { yoursFirst(edition.stories, state.favourites, state.followed) }
    val late = remember(edition, state.favourites, state.followed) { yoursFirst(edition.evening, state.favourites, state.followed) }
    val topics = remember(ordered, late) { topicsOf(late + ordered) }
    // A refresh can drop the picked topic, so fall back to every story.
    val topic = pickedTopic?.takeIf { it in topics }
    val stories = if (topic == null) ordered else ordered.filter { it.topic == topic }
    val evening = if (topic == null) late else late.filter { it.topic == topic }
    // Labels are only worth showing when they split the list.
    val groups = remember(stories, state.favourites, state.followed) {
        // Under a topic every story has that topic, so only followed names split the list.
        stories.groupBy { it.place(if (topic == null) state.favourites else emptySet(), state.followed) }.toList()
    }
    val count = evening.size + stories.size
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.readable(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                if (topics.size > 1) key(edition.edition) {
                    TopicFilter(topics, topic) {
                        pickTopic(it)
                        list.requestScrollToItem(0)
                    }
                }
            }
            val nothingFollowed = state.favourites.isEmpty() && state.followed.isEmpty()
            IconButton(openTopics, Modifier.padding(end = 4.dp)) {
                Icon(
                    painterResource(if (nothingFollowed) R.drawable.ic_star else R.drawable.ic_star_filled), stringResource(R.string.follow),
                    tint = if (nothingFollowed) LocalContentColor.current else MaterialTheme.colorScheme.primary,
                )
            }
        }
        LazyColumn(
            Modifier.fillMaxSize(), list, PaddingValues(16.dp, 0.dp, 16.dp, FloatingButtonSpace),
            verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item(key = "date") {
                Row(Modifier.readable(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    Text(
                        pluralStringResource(R.plurals.edition_line, count, count, dayText(edition.edition)),
                        Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(openDays) { Text(stringResource(R.string.past_days)) }
                }
            }
            item(key = "play") {
                Box(Modifier.readable()) { PlayAllButton("${edition.edition}/${topic.orEmpty()}", evening + stories, state.listening, onAction) }
            }
            if (pastDay == null && state.weekNew) state.week?.let { week ->
                item(key = "week") {
                    Notice(
                        stringResource(R.string.week_title), stringResource(R.string.week_card, week.stories.size, dayText(week.monday), dayText(week.week)),
                        stringResource(R.string.update_later), { onAction(Action.WeekSeen(week.week)) }, stringResource(R.string.week_open), openWeek,
                    )
                }
            }
            if (pastDay == null && state.late) item(key = "late") {
                Text(stringResource(R.string.old_edition), Modifier.readable(), style = MaterialTheme.typography.bodyMedium)
            }
            if (pastDay == null) state.update?.let { update ->
                item(key = "update") {
                    Notice(
                        stringResource(R.string.update_title, update.versionName), update.notes.ifEmpty { stringResource(R.string.update_body) },
                        stringResource(R.string.update_later), { onAction(Action.PutOffUpdate) }, stringResource(R.string.update_get), { openLink(update.url) },
                    )
                }
            }
            if (pastDay == null && !state.timeChosen) item(key = "welcome") {
                Notice(
                    stringResource(R.string.welcome_title), stringResource(R.string.welcome_body, time),
                    stringResource(R.string.keep_time, time), { onAction(Action.SetTime(state.time)) }, stringResource(R.string.change_time), changeTime,
                )
            }
            val cards: LazyListScope.(List<Story>) -> Unit = { some ->
                items(some, { it.id }) { story ->
                    val saved = story.id in state.savedIds
                    StoryCard(story, saved, state.followed, state.listening, open, photo, onAction) { onAction(if (saved) Action.Unsave(story) else Action.Save(story)) }
                }
            }
            if (evening.isNotEmpty()) {
                item(key = "evening") { SectionTitle(R.string.evening_title) }
                cards(evening)
                if (groups.size == 1) item(key = "morning") { SectionTitle(R.string.channel_name) }
            }
            for ((place, some) in groups) {
                if (groups.size > 1) item(key = place.name) {
                    SectionTitle(when (place) { Place.Followed -> R.string.your_names; Place.Topic -> R.string.your_topics; Place.Rest -> R.string.more_news })
                }
                cards(some)
            }
            item(key = "end") {
                Text(
                    when {
                        topic != null -> stringResource(R.string.end_of_topic, topic)
                        pastDay != null -> stringResource(R.string.end_of_past_day)
                        else -> stringResource(R.string.end_of_edition, time)
                    },
                    Modifier.readable().padding(24.dp, 16.dp),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun SectionTitle(@StringRes title: Int) =
    Text(stringResource(title), Modifier.readable().padding(top = 4.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium)

/** A coloured card with something to decide. */
@Composable
private fun Notice(title: String, body: String, later: String, onLater: () -> Unit, main: String, onMain: () -> Unit) {
    Card(Modifier.readable(), colors = CardDefaults.cardColors(MaterialTheme.colorScheme.primaryContainer), shape = MaterialTheme.shapes.large) {
        Column(Modifier.padding(16.dp, 16.dp, 16.dp, 8.dp)) {
            Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            Text(body, Modifier.padding(top = 4.dp, bottom = 8.dp), style = MaterialTheme.typography.bodyMedium)
            Row(Modifier.align(Alignment.End), Arrangement.spacedBy(8.dp)) {
                TextButton(onLater) { Text(later) }
                Button(onMain) { Text(main) }
            }
        }
    }
}

/** All, then the topics in this edition. It stays above the list, so the filter is always in reach. */
@Composable
private fun TopicFilter(topics: List<String>, topic: String?, pick: (String?) -> Unit) {
    // Coming back from a story, start near the picked topic so it's in view.
    val row = rememberLazyListState(initialFirstVisibleItemIndex = topics.indexOf(topic).coerceAtLeast(0))
    LazyRow(Modifier.fillMaxWidth(), row, PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item { FilterChip(topic == null, { pick(null) }, { Text(stringResource(R.string.all_topics)) }) }
        items(topics, { it }) { FilterChip(it == topic, { pick(it) }, { Text(it) }) }
    }
}

@Composable
fun BoxScope.SavedScreen(state: MainState, list: LazyListState, open: (Story) -> Unit, photo: PhotoModifier, onAction: (Action) -> Unit, remove: (Story) -> Unit) {
    if (state.saved.isEmpty()) {
        if (state.loaded) Message(R.string.saved_empty_title, stringResource(R.string.saved_empty_body))
        return
    }
    LazyColumn(
        Modifier.fillMaxSize(), list, PaddingValues(16.dp, 0.dp, 16.dp, if (state.listening?.queue == null) 24.dp else FloatingButtonSpace),
        verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        items(state.saved, { it.id }) { story -> StoryCard(story, true, emptySet(), state.listening, open, photo, onAction, Modifier.animateItem()) { remove(story) } }
    }
}

/** Joins a story's photo in the list to the one on its page, so it grows into place. */
typealias PhotoModifier = @Composable (Story) -> Modifier

@Composable
private fun StoryCard(
    story: Story,
    saved: Boolean,
    followed: Set<String>,
    listening: Listening?,
    open: (Story) -> Unit,
    photo: PhotoModifier,
    onAction: (Action) -> Unit,
    modifier: Modifier = Modifier,
    toggleSaved: () -> Unit,
) {
    Card(
        { open(story) }, modifier.readable(), shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLowest), elevation = CardDefaults.cardElevation(1.dp),
    ) {
        StoryPhoto(story, photo(story))
        val names = remember(story, followed) { story.mentions(followed) }
        val label = if (names.isEmpty()) story.topic else stringResource(R.string.topic_and_names, story.topic, names.joinToString())
        val topic = @Composable { modifier: Modifier -> Text(label, modifier, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        // With a recording, the topic makes room for the listening controls.
        if (story.audio != null) topic(Modifier.padding(16.dp, 12.dp, 16.dp, 0.dp))
        Text(story.headline, Modifier.padding(16.dp, if (story.audio != null) 4.dp else 16.dp, 16.dp, 0.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        Row(Modifier.fillMaxWidth().padding(16.dp, if (story.audio != null) 8.dp else 0.dp, 4.dp, 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (story.audio == null) topic(Modifier.weight(1f)) else Box(Modifier.weight(1f)) { ListenControls(story, listening, onAction) }
            ShareButton(story)
            SaveButton(saved, toggleSaved)
        }
    }
}

@Composable
fun SaveButton(saved: Boolean, toggle: () -> Unit) {
    IconToggleButton(saved, { toggle() }) {
        Icon(
            painterResource(if (saved) R.drawable.ic_bookmark_filled else R.drawable.ic_bookmark),
            stringResource(if (saved) R.string.unsave_story else R.string.save_story),
        )
    }
}

/** Opens Android's share menu with the headline and the article's link. */
@Composable
fun ShareButton(story: Story) {
    val context = LocalContext.current
    IconButton({
        val send = Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, story.headline)
            .putExtra(Intent.EXTRA_TEXT, "${story.headline}\n${story.url}")
        context.startActivity(Intent.createChooser(send, null))
    }) { Icon(painterResource(R.drawable.ic_share), stringResource(R.string.share_story)) }
}

/** The publisher's photo. Takes no space when there is none or it can't be loaded. */
@Composable
fun StoryPhoto(story: Story, modifier: Modifier = Modifier, onShown: (Boolean) -> Unit = {}) {
    val context = LocalContext.current
    var source by remember(story.id, story.image) { mutableStateOf(PhonePhotos.source(context, story)) }
    var failed by remember(source) { mutableStateOf(source == null) }
    // A photo often fails just because the connection was slow to start, so try a few more times.
    LaunchedEffect(source, failed) {
        if (failed && source != null) repeat(3) {
            delay(5_000)
            if (SingletonImageLoader.get(context).execute(ImageRequest.Builder(context).data(source).build()) is SuccessResult) {
                failed = false
                onShown(true)
                return@LaunchedEffect
            }
        }
    }
    if (failed) return
    AsyncImage(
        source, null, modifier.fillMaxWidth().aspectRatio(16 / 9f).background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentScale = ContentScale.Crop, onError = {
            // If the kept copy is damaged, use the publisher's.
            if (source != story.image && story.image != null) source = story.image else { failed = true; onShown(false) }
        },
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
