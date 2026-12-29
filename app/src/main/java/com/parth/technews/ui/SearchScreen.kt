package com.parth.technews.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.parth.technews.R
import com.parth.technews.data.HitDay
import com.parth.technews.data.KEPT_DAYS
import com.parth.technews.data.Story
import com.parth.technews.data.search
import com.parth.technews.data.searchWords
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Sits in the top bar. The keyboard opens with it, but not again on the way back from a story. */
@Composable
fun SearchField(query: String, setQuery: (String) -> Unit) {
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    LaunchedEffect(Unit) { if (query.isEmpty()) focus.requestFocus() }
    TextField(
        query, setQuery, Modifier.fillMaxWidth().focusRequester(focus), singleLine = true, textStyle = MaterialTheme.typography.bodyLarge,
        placeholder = { Text(stringResource(R.string.search_hint), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        trailingIcon = {
            if (query.isNotEmpty()) IconButton({ setQuery(""); focus.requestFocus() }) { Icon(painterResource(R.drawable.ic_close), stringResource(R.string.search_clear)) }
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
        ),
    )
}

@Composable
fun BoxScope.SearchScreen(state: MainState, query: String, list: LazyListState, open: (Story) -> Unit) {
    if (searchWords(query).isEmpty()) {
        Message(R.string.search_title, stringResource(R.string.search_body, KEPT_DAYS))
        return
    }
    val found by produceState<List<HitDay>?>(null, query, state.edition, state.past, state.saved) {
        value = withContext(Dispatchers.Default) { search(query, listOfNotNull(state.edition) + state.past, state.saved) }
    }
    val days = found ?: return
    if (days.isEmpty()) {
        Message(R.string.search_none, stringResource(R.string.search_none_body, query.trim(), KEPT_DAYS))
        return
    }
    val focusManager = LocalFocusManager.current
    LazyColumn(Modifier.fillMaxSize().imePadding(), list, PaddingValues(bottom = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        days.forEach { day ->
            item(key = "day ${day.date}") {
                Text(
                    if (day.date != null) dayText(day.date) else stringResource(R.string.search_saved),
                    Modifier.readable().padding(16.dp, 16.dp, 16.dp, 4.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium,
                )
            }
            items(day.hits, { "${day.date} ${it.story.id}" }) { hit ->
                ListItem(
                    { Text(hit.story.headline) },
                    Modifier.readable().clickable(role = Role.Button) { focusManager.clearFocus(); open(hit.story) },
                    overlineContent = { Text(hit.story.topic) },
                    supportingContent = hit.snippet?.let { { Text(it, maxLines = 2, overflow = TextOverflow.Ellipsis) } },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
                HorizontalDivider(Modifier.readable().padding(horizontal = 16.dp))
            }
        }
    }
}
