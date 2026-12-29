package com.parth.technews.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import com.parth.technews.data.Edition

/** Room at the end of a list, so the floating button never hides the last item. */
val FloatingButtonSpace = 136.dp

/** Floats above the tabs and reads only the headlines of [edition]. While they are on, it holds play or pause, and restart. */
@Composable
fun HeadlinesButton(edition: Edition, listening: Listening?, onAction: (Action) -> Unit) {
    val listen = { onAction(Action.ListenToHeadlines(edition)) }
    val mine = listening?.takeIf { it.id == edition.headlinesId }
    if (mine == null) {
        val label = stringResource(R.string.listen_headlines)
        ExtendedFloatingActionButton(
            text = { Text(stringResource(R.string.listen_now)) }, icon = { Icon(painterResource(R.drawable.ic_play), null) },
            onClick = listen, modifier = Modifier.semantics { contentDescription = label },
        )
        return
    }
    Surface(shape = FloatingActionButtonDefaults.extendedFabShape, color = MaterialTheme.colorScheme.primaryContainer, shadowElevation = 6.dp) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            PlayButtons(mine, listen, onAction)
        }
    }
}
