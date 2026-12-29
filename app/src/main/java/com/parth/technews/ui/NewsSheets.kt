package com.parth.technews.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.parth.technews.R
import com.parth.technews.data.AllTopics
import com.parth.technews.data.Edition
import com.parth.technews.data.KEPT_DAYS
import com.parth.technews.data.MAX_FOLLOWED
import com.parth.technews.data.SuggestedNames
import com.parth.technews.data.cleanName

/** Picks the latest edition or a past one. [pick] gets null for the latest. */
@Composable
fun DaysSheet(state: MainState, pastDay: Edition?, pick: (String?) -> Unit, openWeek: () -> Unit, close: () -> Unit) {
    val body = if (state.past.isEmpty()) stringResource(R.string.past_none, KEPT_DAYS) else stringResource(R.string.past_body, KEPT_DAYS)
    Sheet(stringResource(R.string.past_days), body, close) {
        state.week?.let { week ->
            ListItem(
                { Text(stringResource(R.string.week_title)) }, Modifier.clickable { openWeek(); close() },
                supportingContent = { Text(stringResource(R.string.week_days, dayText(week.monday), dayText(week.week))) },
                leadingContent = { Icon(painterResource(R.drawable.ic_news), null, Modifier.size(20.dp)) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            )
        }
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

/** Picks the companies, products and topics whose stories come first. */
@Composable
fun FollowSheet(followed: Set<String>, favourites: Set<String>, onAction: (Action) -> Unit, close: () -> Unit) {
    val access = rememberNotificationAccess()
    var typed by rememberSaveable { mutableStateOf("") }
    val full = followed.size >= MAX_FOLLOWED
    val add = {
        cleanName(typed)?.let { name -> onAction(Action.Follow(SuggestedNames.find { it.equals(name, ignoreCase = true) } ?: name)) }
        typed = ""
    }
    Sheet(stringResource(R.string.follow), stringResource(R.string.follow_body), close) {
        SheetHeading(R.string.follow_names)
        OutlinedTextField(
            typed, { typed = it }, Modifier.fillMaxWidth().padding(16.dp, 4.dp), enabled = !full, singleLine = true,
            label = { Text(stringResource(R.string.follow_hint)) },
            supportingText = if (full) ({ Text(stringResource(R.string.follow_full, MAX_FOLLOWED)) }) else null,
            trailingIcon = { if (cleanName(typed) != null) TextButton(add) { Text(stringResource(R.string.follow_add)) } },
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.Words, imeAction = ImeAction.Done), keyboardActions = KeyboardActions { add() },
        )
        val offered = if (full) emptyList() else SuggestedNames.filter { name -> followed.none { it.equals(name, ignoreCase = true) } }
        FlowRow(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
            for (name in followed.sortedBy { it.lowercase() }) {
                val remove = stringResource(R.string.unfollow, name)
                InputChip(
                    true, { onAction(Action.Unfollow(name)) }, { Text(name) }, Modifier.semantics { onClick(remove, null) },
                    trailingIcon = { Icon(painterResource(R.drawable.ic_close), null, Modifier.size(InputChipDefaults.IconSize)) },
                )
            }
            for (name in offered) SuggestionChip({ onAction(Action.Follow(name)) }, { Text(name) })
        }
        if (followed.isNotEmpty() && !access.allowed) ListItem(
            { Text(stringResource(R.string.follow_alerts_off)) }, supportingContent = { Text(stringResource(R.string.follow_alerts_body)) },
            trailingContent = { TextButton(access.ask) { Text(stringResource(R.string.allow)) } },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        )
        SheetHeading(R.string.follow_topics)
        for (topic in AllTopics) {
            val on = topic in favourites
            ListItem(
                { Text(topic) }, Modifier.toggleable(on, role = Role.Checkbox) { onAction(Action.SetFavourite(topic, it)) },
                leadingContent = { Checkbox(on, null) }, colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            )
        }
    }
}

@Composable
private fun SheetHeading(@StringRes title: Int) =
    Text(stringResource(title), Modifier.padding(16.dp, 12.dp, 16.dp, 0.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium)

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
