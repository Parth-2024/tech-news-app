package com.parth.technews.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.parth.technews.R
import com.parth.technews.audio.Listening
import com.parth.technews.data.Story
import com.parth.technews.data.Telling
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeParseException

/** One story in full: photo, headline, summary, why it matters and every source. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoryScreen(
    story: Story,
    timeline: List<Telling>,
    saved: Boolean,
    listening: Listening?,
    help: HelpState,
    snackbar: SnackbarHostState,
    photo: PhotoModifier,
    openLink: (String) -> Unit,
    close: () -> Unit,
    report: () -> Unit,
    onHelp: (HelpAction) -> Unit,
    onAction: (Action) -> Unit,
) {
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    val type = MaterialTheme.typography
    Scaffold(
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = { IconButton(close) { Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back)) } },
                actions = {
                    ShareButton(story)
                    SaveButton(saved) { onAction(if (saved) Action.Unsave(story) else Action.Save(story)) }
                },
                colors = TopAppBarDefaults.topAppBarColors(scrolledContainerColor = MaterialTheme.colorScheme.surface),
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding().verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.readable()) {
                var hasPhoto by remember(story.id) { mutableStateOf(story.image != null) }
                StoryPhoto(story, photo(story)) { hasPhoto = it }
                Column(Modifier.padding(16.dp, 8.dp, 16.dp, 32.dp)) {
                    if (hasPhoto) Text(stringResource(R.string.photo_from, story.source), style = type.bodySmall, color = quiet)
                    Text(story.headline, Modifier.padding(top = 12.dp).semantics { heading() }, style = type.headlineSmall)
                    val day = publishedDay(story.publishedAt)
                    Text(
                        if (day == null) story.topic else stringResource(R.string.published, story.topic, dayText(day)),
                        Modifier.padding(top = 8.dp, bottom = 16.dp), style = type.bodyMedium, color = quiet,
                    )
                    if (story.audio != null) Row(Modifier.padding(bottom = 16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                        ListenControls(story, listening, onAction)
                        story.audioSeconds?.let { Text(stringResource(R.string.listen_about, it / 60, it % 60), style = type.bodyMedium, color = quiet) }
                    }
                    if (story.terms.isNotEmpty()) PlainWords(story)
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        story.summary.split("\n\n").forEach { Text(it, style = type.bodyLarge) }
                    }
                    if (story.why.isNotBlank()) {
                        Text(stringResource(R.string.why_title), Modifier.padding(top = 28.dp, bottom = 4.dp).semantics { heading() }, style = type.titleMedium)
                        Text(story.why, style = type.bodyLarge)
                    }
                    if (timeline.isNotEmpty()) Timeline(story, timeline) { onAction(Action.OpenTelling(it)) }
                    if (help.available) AskPart(story, help, onHelp)
                    Text(stringResource(R.string.sources_title), Modifier.padding(top = 28.dp, bottom = 8.dp).semantics { heading() }, style = type.titleMedium)
                    story.links.forEachIndexed { index, link ->
                        val label = @Composable { Text(stringResource(R.string.open_story, link.name)) }
                        if (index == 0) Button({ openLink(link.url) }, Modifier.fillMaxWidth()) { label() }
                        else OutlinedButton({ openLink(link.url) }, Modifier.fillMaxWidth()) { label() }
                    }
                    if (help.available) TextButton(report, Modifier.padding(top = 16.dp)) { Text(stringResource(R.string.report)) }
                }
            }
        }
    }
}

/** "Explain simply", which opens what the story's technical words mean, above the text that uses them. */
@Composable
private fun PlainWords(story: Story) {
    var open by rememberSaveable(story.id) { mutableStateOf(false) }
    val type = MaterialTheme.typography
    Column(Modifier.padding(bottom = 16.dp)) {
        OutlinedButton({ open = !open }) { Text(stringResource(if (open) R.string.terms_hide else R.string.terms_show)) }
        AnimatedVisibility(open) {
            Surface(Modifier.padding(top = 8.dp).fillMaxWidth(), MaterialTheme.shapes.large, MaterialTheme.colorScheme.surfaceContainer) {
                Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp)) {
                    story.terms.forEach {
                        Column(Modifier.semantics(mergeDescendants = true) {}) {
                            Text(it.term.replaceFirstChar(Char::uppercase), style = type.titleMedium)
                            Text(it.meaning, style = type.bodyLarge)
                        }
                    }
                    Text(stringResource(R.string.terms_note), style = type.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** What happened before and after [story], oldest first. The others open when tapped. */
@Composable
private fun Timeline(story: Story, timeline: List<Telling>, open: (Telling) -> Unit) {
    val type = MaterialTheme.typography
    val colors = MaterialTheme.colorScheme
    Text(stringResource(R.string.timeline_title), Modifier.padding(top = 28.dp, bottom = 4.dp).semantics { heading() }, style = type.titleMedium)
    timeline.forEachIndexed { index, telling ->
        val here = telling.id == story.id
        val dot = if (here) colors.onSurface else colors.outline
        val line = colors.outlineVariant
        Column(
            Modifier.fillMaxWidth()
                .then(if (here) Modifier.semantics(mergeDescendants = true) { } else Modifier.clickable(onClickLabel = stringResource(R.string.timeline_open)) { open(telling) })
                .drawBehind {
                    // The dot sits beside the date. The line joins it to the one before and the one after.
                    val at = Offset(6.dp.toPx(), 22.dp.toPx())
                    if (index > 0) drawLine(line, Offset(at.x, 0f), at, 2.dp.toPx())
                    if (index < timeline.lastIndex) drawLine(line, at, Offset(at.x, size.height), 2.dp.toPx())
                    drawCircle(dot, (if (here) 6.dp else 4.dp).toPx(), at)
                }
                .padding(start = 28.dp, top = 12.dp, bottom = 12.dp),
        ) {
            val day = dayText(telling.day)
            Text(if (here) stringResource(R.string.timeline_here, day) else day, style = type.bodyMedium, color = colors.onSurfaceVariant)
            Text(telling.headline, style = if (here) type.titleMedium else type.bodyLarge, color = if (here) colors.onSurface else colors.primary)
        }
    }
}

/** The day in the reader's time zone, like 2026-12-29. */
private fun publishedDay(time: String): String? = try {
    OffsetDateTime.parse(time).atZoneSameInstant(ZoneId.systemDefault()).toLocalDate().toString()
} catch (_: DateTimeParseException) {
    null
}
