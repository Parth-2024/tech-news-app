package com.parth.technews.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.parth.technews.R
import com.parth.technews.audio.Listening
import com.parth.technews.audio.Queue
import com.parth.technews.data.Story
import java.text.NumberFormat

private val Speeds = listOf(0.75f, 1f, 1.25f, 1.5f, 2f)

/** Reads every story in [stories] aloud, one after another. While [key] is on, it pauses and resumes. */
@Composable
fun PlayAllButton(key: String, stories: List<Story>, listening: Listening?, onAction: (Action) -> Unit) {
    val recorded = stories.filter { it.audio != null }
    if (recorded.size < 2) return
    val on = listening?.takeIf { it.queue?.key == key }
    val minutes = (recorded.sumOf { it.audioSeconds ?: 0 } + 59) / 60
    OutlinedButton({ onAction(Action.ListenToAll(key, recorded)) }, contentPadding = ButtonDefaults.ButtonWithIconContentPadding) {
        Icon(painterResource(if (on?.playing == true) R.drawable.ic_pause else R.drawable.ic_play), null, Modifier.size(ButtonDefaults.IconSize))
        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        Text(
            when {
                on == null -> pluralStringResource(R.plurals.listen_all, minutes, recorded.size, minutes)
                on.playing -> stringResource(R.string.listen_pause)
                else -> stringResource(R.string.listen_play)
            }
        )
    }
}

/** Floats above the tabs while the stories play in a row: which one is on, skip, speed and stop. */
@Composable
fun EditionPlayer(on: Listening, queue: Queue, onAction: (Action) -> Unit) {
    Surface(
        Modifier.padding(horizontal = 16.dp).widthIn(max = 480.dp).fillMaxWidth(), MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.primaryContainer, shadowElevation = 6.dp,
    ) {
        Column {
            Column(Modifier.fillMaxWidth().clickable(onClickLabel = stringResource(R.string.open_playing)) { onAction(Action.OpenStory(on.id)) }.padding(16.dp, 12.dp, 16.dp, 4.dp)) {
                Text(stringResource(R.string.listen_position, queue.number, queue.count), style = MaterialTheme.typography.labelMedium)
                Text(queue.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
            }
            Row(Modifier.fillMaxWidth().padding(4.dp, 0.dp, 4.dp, 4.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                SpeedButton(queue.speed) { onAction(Action.SetSpeed(it)) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton({ onAction(Action.PreviousStory) }) { Icon(painterResource(R.drawable.ic_previous), stringResource(R.string.listen_previous)) }
                    PlayButton(on) { onAction(Action.PlayOrPause) }
                    IconButton({ onAction(Action.NextStory) }, enabled = queue.number < queue.count) {
                        Icon(painterResource(R.drawable.ic_next), stringResource(R.string.listen_next))
                    }
                }
                Box(Modifier.width(72.dp), Alignment.CenterEnd) {
                    IconButton({ onAction(Action.StopListening) }) { Icon(painterResource(R.drawable.ic_close), stringResource(R.string.listen_stop)) }
                }
            }
        }
    }
}

@Composable
private fun SpeedButton(speed: Float, pick: (Float) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val about = stringResource(R.string.listen_speed, speedText(speed))
    Box(Modifier.widthIn(min = 72.dp)) {
        TextButton({ open = true }, Modifier.semantics { contentDescription = about }, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onPrimaryContainer)) {
            Text(speedText(speed))
        }
        DropdownMenu(open, { open = false }) {
            for (choice in Speeds) DropdownMenuItem(
                { Text(speedText(choice), color = if (choice == speed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface) },
                { open = false; pick(choice) }, Modifier.semantics { selected = choice == speed },
            )
        }
    }
}

@Composable
private fun speedText(speed: Float): String =
    stringResource(R.string.speed_times, NumberFormat.getInstance(LocalConfiguration.current.locales[0]).format(speed))
