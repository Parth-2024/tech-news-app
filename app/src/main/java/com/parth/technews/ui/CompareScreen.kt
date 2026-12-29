package com.parth.technews.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.parth.technews.R
import com.parth.technews.data.AiModel
import com.parth.technews.data.ModelGuide
import com.parth.technews.data.RankedModel
import com.parth.technews.data.bestAt
import com.parth.technews.data.ranked
import com.parth.technews.data.startPair

/** Two AI models side by side: cost, what each is best at, and their rank for every use. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompareScreen(guide: ModelGuide, names: Pair<String, String>, change: (Pair<String, String>) -> Unit, openLink: (String) -> Unit, close: () -> Unit) {
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    val type = MaterialTheme.typography
    // A refresh can drop a model from the guide while this page is open.
    val pair = names.takeIf { guide.ranked(it.first) != null && guide.ranked(it.second) != null }
        ?: guide.startPair(guide.fields.first(), names.first.takeIf { guide.ranked(it) != null } ?: names.second)
    val left = guide.ranked(pair?.first)
    val right = guide.ranked(pair?.second)
    // Which side is being changed: 0, 1, or -1 for neither.
    var picking by rememberSaveable { mutableStateOf(-1) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.compare_title), Modifier.semantics { heading() }) },
                navigationIcon = { IconButton(close) { Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back)) } },
                colors = TopAppBarDefaults.topAppBarColors(scrolledContainerColor = MaterialTheme.colorScheme.surface),
            )
        },
    ) { padding ->
        if (left == null || right == null) return@Scaffold Box(Modifier.fillMaxSize().padding(padding)) {
            Message(R.string.models_none_title, stringResource(R.string.models_none_body))
        }
        Box(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.readable().padding(16.dp, 4.dp, 16.dp, 32.dp)) {
                Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(12.dp)) {
                    ModelCard(left.model) { picking = 0 }
                    ModelCard(right.model) { picking = 1 }
                }
                Heading(R.string.compare_cost)
                Sides { Cost(if (it == 0) left.model else right.model) }
                Heading(R.string.compare_best)
                Sides { side ->
                    val best = guide.bestAt(if (side == 0) left else right)
                    if (best == null) Text(stringResource(R.string.compare_unranked), style = type.bodyLarge, color = quiet)
                    else {
                        Text(best.first.mapIndexed { i, field -> if (i == 0) field.name else field.name.replaceFirstChar(Char::lowercase) }.joinToString(), style = type.bodyLarge)
                        Text(stringResource(R.string.rank, best.second), style = type.bodyMedium, color = quiet)
                    }
                }
                Heading(R.string.compare_ranks)
                val rows = guide.fields.filter { it.id in left.ranks || it.id in right.ranks }
                val common = rows.any { it.id in left.ranks && it.id in right.ranks }
                Text(stringResource(if (common) R.string.compare_ranks_body else R.string.compare_no_common), style = type.bodyMedium, color = quiet)
                rows.forEachIndexed { index, field ->
                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Column(Modifier.padding(vertical = 12.dp).semantics(mergeDescendants = true) {}) {
                        Text(field.name, style = type.bodyMedium, color = quiet)
                        Sides { side ->
                            val mine = (if (side == 0) left else right).ranks[field.id]
                            val other = (if (side == 0) right else left).ranks[field.id]
                            Rank((if (side == 0) left else right).model.name, mine, mine != null && other != null && mine < other)
                        }
                    }
                }
                if (rows.any { it.id !in left.ranks || it.id !in right.ranks }) {
                    Text(stringResource(R.string.compare_unranked_note), Modifier.padding(top = 8.dp), style = type.bodyMedium, color = quiet)
                }
                Text(stringResource(R.string.compare_credit, guide.credit.name, guide.credit.license), Modifier.padding(top = 8.dp), style = type.bodyMedium, color = quiet)
                TextButton({ openLink(guide.fields.first().sourceUrl) }, contentPadding = PaddingValues(0.dp)) { Text(stringResource(R.string.see_ranking)) }
            }
        }
        if (picking >= 0) PickModel(guide, if (picking == 0) left else right, if (picking == 0) right else left, {
            change(if (picking == 0) it to right.model.name else left.model.name to it)
        }) { picking = -1 }
    }
}

/** Says which model a column is about. Tapping it picks another. */
@Composable
private fun RowScope.ModelCard(model: AiModel, pick: () -> Unit) {
    val action = stringResource(R.string.compare_change, model.name)
    OutlinedCard(pick, Modifier.weight(1f).fillMaxHeight().semantics { onClick(action, null) }, shape = MaterialTheme.shapes.large) {
        Column(Modifier.padding(12.dp).fillMaxHeight(), Arrangement.SpaceBetween) {
            Column {
                Text(model.name, style = MaterialTheme.typography.titleMedium)
                Text(model.maker, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(stringResource(R.string.change_time), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun Heading(@StringRes title: Int) =
    Text(stringResource(title), Modifier.padding(top = 24.dp, bottom = 4.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium)

/** Two equal columns, lined up with the cards at the top. [content] gets 0 for the left and 1 for the right. */
@Composable
private fun Sides(content: @Composable (Int) -> Unit) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
    repeat(2) { side -> Column(Modifier.weight(1f)) { content(side) } }
}

@Composable
private fun Rank(model: String, rank: Int?, better: Boolean) {
    val said = when {
        rank == null -> stringResource(R.string.compare_unranked)
        better -> stringResource(R.string.compare_better, rank)
        else -> stringResource(R.string.rank, rank)
    }
    Text(
        if (rank == null) said else stringResource(R.string.rank, rank), Modifier.semantics { contentDescription = "$model: $said" },
        style = MaterialTheme.typography.bodyLarge, fontWeight = if (better) FontWeight.Bold else null,
        color = if (rank == null) MaterialTheme.colorScheme.onSurfaceVariant else Color.Unspecified,
    )
}

@Composable
private fun Cost(model: AiModel) {
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    Text(
        when {
            model.cost != null -> model.cost
            model.open -> stringResource(R.string.compare_open)
            model.freePlan == true && model.app != null -> stringResource(R.string.compare_free_plan, model.app)
            else -> stringResource(R.string.compare_unknown)
        },
        style = MaterialTheme.typography.bodyLarge,
    )
    if (model.priceUnsure) Text(stringResource(R.string.price_unsure), style = MaterialTheme.typography.bodyMedium, color = quiet)
    else if (model.priceWas != null) Text(stringResource(R.string.compare_was, model.priceWas), style = MaterialTheme.typography.bodyMedium, color = quiet)
}

/** Every model in the guide by maker, without the one on the other side. */
@Composable
private fun PickModel(guide: ModelGuide, now: RankedModel, other: RankedModel, pick: (String) -> Unit, close: () -> Unit) {
    Sheet(stringResource(R.string.compare_pick), null, close) {
        val makers = guide.compare.filter { it != other }.groupBy { it.model.maker }
        for (maker in makers.keys.sortedBy { it.lowercase() }) {
            SheetHeading(maker)
            for (it in makers.getValue(maker).sortedBy { it.model.name.lowercase() }) {
                ListItem(
                    { Text(it.model.name) }, Modifier.selectable(it == now, role = Role.RadioButton) { pick(it.model.name); close() },
                    supportingContent = guide.bestAt(it)?.let { (fields, rank) -> { Text(stringResource(R.string.week_move, fields.first().name, rank)) } },
                    leadingContent = { RadioButton(it == now, null) }, colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
            }
        }
    }
}
