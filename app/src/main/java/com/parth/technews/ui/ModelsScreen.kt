package com.parth.technews.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.parth.technews.R
import com.parth.technews.data.AiModel
import com.parth.technews.data.paidModels
import com.parth.technews.data.startPair
import com.parth.technews.data.unconfirmed

@Composable
fun BoxScope.ModelsScreen(
    state: MainState,
    fieldId: String?,
    pickField: (String) -> Unit,
    openLink: (String) -> Unit,
    compare: (Pair<String, String>) -> Unit,
    onAction: (Action) -> Unit,
) {
    val guide = state.guide
    if (guide == null) {
        if (state.failed) Message(R.string.models_none_title, stringResource(R.string.models_none_body), stringResource(R.string.try_again)) { onAction(Action.Refresh(true)) }
        else CircularProgressIndicator(Modifier.align(Alignment.Center))
        return
    }
    val field = guide.fields.find { it.id == fieldId } ?: guide.fields.first()
    var free by rememberSaveable { mutableStateOf(false) }
    var detail by remember { mutableStateOf<AiModel?>(null) }
    val card = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLowest)
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant

    LazyColumn(
        Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = FloatingButtonSpace),
        verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item {
            LazyRow(Modifier.readable(), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(guide.fields, { it.id }) {
                    FilterChip(it.id == field.id, { pickField(it.id) }, { Text(it.name) })
                }
            }
        }
        item {
            SecondaryTabRow(if (free) 1 else 0, Modifier.readable(), containerColor = Color.Transparent) {
                Tab(!free, { free = false }, text = { Text(stringResource(R.string.tab_paid)) }, unselectedContentColor = quiet)
                Tab(free, { free = true }, text = { Text(stringResource(R.string.tab_free)) }, unselectedContentColor = quiet)
            }
        }
        item {
            val name = field.name.lowercase()
            val models = if (free) field.free else field.paidModels
            ModelList(
                stringResource(if (free) R.string.free_for else R.string.paid_for, name), models,
                when {
                    models.isNotEmpty() -> field.about
                    free && field.noFree != null -> field.noFree
                    else -> stringResource(if (free) R.string.free_none else R.string.paid_none)
                },
            ) { detail = it }
        }
        guide.startPair(field)?.let { pair ->
            item { OutlinedButton({ compare(pair) }, Modifier.padding(horizontal = 16.dp).readable()) { Text(stringResource(R.string.compare_two)) } }
        }
        if (!free && field.unconfirmed.isNotEmpty()) item {
            ModelList(stringResource(R.string.unconfirmed_title), field.unconfirmed, stringResource(R.string.unconfirmed_body)) { detail = it }
        }
        if (free) field.bestOpen?.let { model ->
            item {
                Card({ detail = model }, Modifier.padding(horizontal = 16.dp).readable(), shape = MaterialTheme.shapes.large, colors = card, elevation = CardDefaults.cardElevation(1.dp)) {
                    Column(Modifier.padding(16.dp), Arrangement.spacedBy(4.dp)) {
                        Text(stringResource(R.string.open_title), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                        Text(model.name, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                stringResource(R.string.open_rank, model.maker, model.rank), Modifier.weight(1f).alignByBaseline(),
                                style = MaterialTheme.typography.bodyMedium, color = quiet,
                            )
                            changeText(model)?.let { Text(it, Modifier.alignByBaseline(), style = MaterialTheme.typography.labelLarge) }
                        }
                        Text(stringResource(R.string.open_body), Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
        item {
            Column(Modifier.padding(horizontal = 16.dp).readable()) {
                Text(
                    stringResource(R.string.ranking_from, guide.credit.name, dayText(field.rankingDate), guide.credit.license),
                    style = MaterialTheme.typography.bodyMedium, color = quiet,
                )
                if (field.comparedTo != null) Text(
                    stringResource(R.string.compared_to, dayText(field.comparedTo)), Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.bodyMedium, color = quiet,
                )
                TextButton({ openLink(field.sourceUrl) }, contentPadding = PaddingValues(0.dp)) { Text(stringResource(R.string.see_ranking)) }
            }
        }
    }
    detail?.let { model ->
        val pair = guide.startPair(field, model.name)?.takeIf { it.first == model.name }
        ModelSheet(model, openLink, pair?.let { { detail = null; compare(it) } }) { detail = null }
    }
}

@Composable
private fun ModelList(title: String, models: List<AiModel>, body: String, open: (AiModel) -> Unit) {
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    Card(
        Modifier.padding(horizontal = 16.dp).readable(), MaterialTheme.shapes.large,
        CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLowest), CardDefaults.cardElevation(1.dp),
    ) {
        Column(Modifier.padding(16.dp, 16.dp, 16.dp, if (models.isEmpty()) 16.dp else 8.dp)) {
            Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = quiet)
        }
        models.forEachIndexed { index, model ->
            if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp))
            Column(Modifier.fillMaxWidth().clickable(role = Role.Button) { open(model) }.padding(16.dp, 12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(model.name, Modifier.weight(1f).alignByBaseline(), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.rank, model.rank), Modifier.alignByBaseline(), style = MaterialTheme.typography.bodyMedium, color = quiet)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(costLine(model), Modifier.weight(1f).alignByBaseline(), style = MaterialTheme.typography.bodyMedium, color = quiet)
                    changeText(model)?.let { Text(it, Modifier.alignByBaseline(), style = MaterialTheme.typography.labelLarge) }
                }
            }
        }
    }
}

/** "Up 2", "Down 1" or "New". Null when the model hasn't moved or nobody knows. */
@Composable
fun changeText(model: AiModel): String? {
    val change = model.change ?: 0
    return when {
        model.isNew -> stringResource(R.string.change_new)
        change > 0 -> stringResource(R.string.change_up, change)
        change < 0 -> stringResource(R.string.change_down, -change)
        else -> null
    }
}

@Composable
private fun costLine(model: AiModel): String = when {
    model.cost != null && model.priceUnsure -> stringResource(R.string.cost_line_unsure, model.maker, model.cost)
    model.cost != null && model.priceWas != null -> stringResource(R.string.cost_line_was, model.maker, model.cost, model.priceWas)
    model.cost != null -> stringResource(R.string.cost_line, model.maker, model.cost)
    model.open -> stringResource(R.string.cost_open, model.maker)
    model.freePlan == true && model.app != null -> stringResource(R.string.cost_free_plan, model.maker, model.app)
    else -> stringResource(R.string.cost_unknown, model.maker)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModelSheet(model: AiModel, openLink: (String) -> Unit, compare: (() -> Unit)?, close: () -> Unit) {
    // Opens in full, so no button starts out behind the edge of the screen.
    ModalBottomSheet(close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(24.dp, 0.dp, 24.dp, 24.dp).navigationBarsPadding(), Arrangement.spacedBy(8.dp)) {
            Text(model.name, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
            Text(stringResource(R.string.detail_maker, model.maker), style = MaterialTheme.typography.bodyLarge)
            if (model.cost != null) Text(model.cost, style = MaterialTheme.typography.titleMedium)
            if (model.priceUnsure) Text(stringResource(R.string.price_unsure), style = MaterialTheme.typography.bodyLarge)
            else if (model.priceWas != null && model.priceChanged != null) {
                Text(stringResource(R.string.price_changed, dayText(model.priceChanged), model.priceWas), style = MaterialTheme.typography.bodyLarge)
            }
            if (model.open) Text(stringResource(R.string.detail_licence, model.license), style = MaterialTheme.typography.bodyLarge)
            Text(
                when {
                    model.costNote != null -> model.costNote
                    model.open -> stringResource(R.string.open_body)
                    model.freePlan == true && model.app != null && model.plansChecked != null ->
                        stringResource(R.string.detail_free_plan, model.app, dayText(model.plansChecked))
                    else -> stringResource(R.string.detail_unknown)
                },
                Modifier.padding(bottom = 8.dp), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (model.cost != null && model.plansChecked != null) {
                Text(
                    if (model.priceChecked == null) stringResource(R.string.detail_checked, dayText(model.plansChecked))
                    else stringResource(R.string.detail_price_checked, dayText(model.priceChecked), dayText(model.plansChecked)),
                    Modifier.padding(bottom = 8.dp),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (model.app != null && model.appUrl != null) {
                Button({ openLink(model.appUrl) }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.open_app, model.app)) }
            }
            if (model.plansUrl != null) {
                OutlinedButton({ openLink(model.plansUrl) }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.see_plans)) }
            }
            if (compare != null) OutlinedButton(compare, Modifier.fillMaxWidth()) { Text(stringResource(R.string.compare_with)) }
        }
    }
}
