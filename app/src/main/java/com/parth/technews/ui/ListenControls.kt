package com.parth.technews.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.parth.technews.R
import com.parth.technews.audio.Listening
import com.parth.technews.data.Story

/** "Listen now". While its story is on, it becomes play or pause, and restart. Takes no space without a recording. */
@Composable
fun ListenControls(story: Story, listening: Listening?, onAction: (Action) -> Unit, modifier: Modifier = Modifier) {
    if (story.audio == null) return
    val mine = listening?.takeIf { it.id == story.id }
    if (mine == null) {
        FilledTonalButton({ onAction(Action.Listen(story)) }, modifier, contentPadding = ButtonDefaults.ButtonWithIconContentPadding) {
            Icon(painterResource(R.drawable.ic_play), null, Modifier.size(ButtonDefaults.IconSize))
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            Text(stringResource(R.string.listen_now))
        }
        return
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) { PlayButtons(mine, { onAction(Action.Listen(story)) }, onAction) }
}

/** Play or pause, and restart. */
@Composable
fun PlayButtons(on: Listening, toggle: () -> Unit, onAction: (Action) -> Unit) {
    PlayButton(on, toggle)
    IconButton({ onAction(Action.RestartListening) }) { Icon(painterResource(R.drawable.ic_restart), stringResource(R.string.listen_restart)) }
}

@Composable
fun PlayButton(on: Listening, toggle: () -> Unit) {
    FilledTonalIconButton(toggle) {
        if (on.playing && on.loading) {
            val loading = stringResource(R.string.listen_loading)
            CircularProgressIndicator(Modifier.size(20.dp).semantics { contentDescription = loading }, LocalContentColor.current, 2.dp)
        } else {
            Icon(painterResource(if (on.playing) R.drawable.ic_pause else R.drawable.ic_play), stringResource(if (on.playing) R.string.listen_pause else R.string.listen_play))
        }
    }
}
