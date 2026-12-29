package com.parth.technews.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.parth.technews.R
import com.parth.technews.data.AllTopics
import com.parth.technews.data.Edition
import com.parth.technews.data.KEPT_DAYS

/** Picks the latest edition or a past one. [pick] gets null for the latest. */
@Composable
fun DaysSheet(state: MainState, pastDay: Edition?, pick: (String?) -> Unit, close: () -> Unit) {
    val body = if (state.past.isEmpty()) stringResource(R.string.past_none, KEPT_DAYS) else stringResource(R.string.past_body, KEPT_DAYS)
    Sheet(stringResource(R.string.past_days), body, close) {
        for (edition in listOfNotNull(state.edition) + state.past) {
            val latest = edition === state.edition
            val selected = if (pastDay == null) latest else edition.edition == pastDay.edition
            ListItem(
                { Text(dayText(edition.edition)) },
                Modifier.selectable(selected, role = Role.RadioButton) { pick(edition.edition.takeUnless { latest }); close() },
                overlineContent = if (latest) ({ Text(stringResource(R.string.latest)) }) else null,
                supportingContent = { Text(edition.stories.first().headline, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                leadingContent = { RadioButton(selected, null) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            )
        }
    }
}

@Composable
fun TopicsSheet(favourites: Set<String>, onAction: (Action) -> Unit, close: () -> Unit) {
    Sheet(stringResource(R.string.favourite_topics), stringResource(R.string.favourite_body), close) {
        for (topic in AllTopics) {
            val on = topic in favourites
            ListItem(
                { Text(topic) }, Modifier.toggleable(on, role = Role.Checkbox) { onAction(Action.SetFavourite(topic, it)) },
                leadingContent = { Checkbox(on, null) }, colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Sheet(title: String, body: String, close: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(close) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp).navigationBarsPadding()) {
            Text(title, Modifier.padding(horizontal = 16.dp).semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
            Text(body, Modifier.padding(16.dp, 4.dp, 16.dp, 8.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            content()
        }
    }
}
