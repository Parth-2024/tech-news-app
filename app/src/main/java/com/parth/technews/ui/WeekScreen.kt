package com.parth.technews.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.parth.technews.R
import com.parth.technews.data.ModelGuide
import com.parth.technews.data.Story
import com.parth.technews.data.WeekRecap
import com.parth.technews.data.moves

/** The weekly recap: the biggest stories in order, then the AI models that moved. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeekScreen(week: WeekRecap, guide: ModelGuide?, list: LazyListState, open: (Story) -> Unit, openModels: () -> Unit, close: () -> Unit) {
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    val type = MaterialTheme.typography
    val moves = remember(guide) { guide?.moves().orEmpty() }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.week_title), Modifier.semantics { heading() }) },
                navigationIcon = { IconButton(close) { Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back)) } },
                colors = TopAppBarDefaults.topAppBarColors(scrolledContainerColor = MaterialTheme.colorScheme.surface),
            )
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), list, PaddingValues(bottom = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            item {
                Column(Modifier.readable().padding(16.dp, 0.dp, 16.dp, 8.dp)) {
                    Text(stringResource(R.string.week_days, dayText(week.monday), dayText(week.week)), style = type.bodyLarge, color = quiet)
                    Text(stringResource(R.string.week_stories), Modifier.padding(top = 24.dp).semantics { heading() }, style = type.titleLarge)
                }
            }
            itemsIndexed(week.stories, { _, it -> it.story.id }) { index, pick ->
                Row(Modifier.readable().clickable { open(pick.story) }.padding(16.dp, 14.dp), Arrangement.spacedBy(12.dp)) {
                    Text("${index + 1}", Modifier.widthIn(min = 24.dp).alignByBaseline(), style = type.titleLarge, color = MaterialTheme.colorScheme.primary)
                    Column(Modifier.weight(1f).alignByBaseline(), Arrangement.spacedBy(4.dp)) {
                        Text(pick.story.headline, style = type.titleMedium)
                        Text(pick.recap, style = type.bodyLarge)
                        Text(stringResource(R.string.published, pick.story.topic, dayText(pick.day)), style = type.bodySmall, color = quiet)
                    }
                }
                if (index < week.stories.lastIndex) HorizontalDivider(Modifier.readable().padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
            }
            item {
                Column(Modifier.readable().padding(16.dp, 32.dp, 16.dp, 0.dp)) {
                    Text(stringResource(R.string.week_models), Modifier.semantics { heading() }, style = type.titleLarge)
                    if (moves.isEmpty()) Text(stringResource(R.string.week_no_moves), Modifier.padding(top = 8.dp), style = type.bodyLarge)
                    else Text(stringResource(R.string.week_moves_body), Modifier.padding(top = 4.dp), style = type.bodyMedium, color = quiet)
                }
            }
            items(moves.size) { index ->
                val (field, model) = moves[index]
                Row(Modifier.readable().padding(16.dp, 10.dp), Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f).alignByBaseline()) {
                        Text(model.name, style = type.titleMedium)
                        Text(stringResource(R.string.week_move, field.name, model.rank), style = type.bodyMedium, color = quiet)
                    }
                    Text(changeText(model).orEmpty(), Modifier.alignByBaseline(), style = type.labelLarge)
                }
            }
            item { TextButton(openModels, Modifier.padding(top = 8.dp)) { Text(stringResource(R.string.week_all_models)) } }
        }
    }
}
