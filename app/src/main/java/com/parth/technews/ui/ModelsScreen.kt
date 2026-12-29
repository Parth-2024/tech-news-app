package com.parth.technews.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.parth.technews.R
import com.parth.technews.data.AiModel

@Composable
fun BoxScope.ModelsScreen(
    state: MainState,
    fieldId: String?,
    pickField: (String) -> Unit,
    openLink: (String) -> Unit,
    onAction: (Action) -> Unit,
) {
    val guide = state.guide
    if (guide == null) {
        if (state.failed) Message(R.string.models_none_title, stringResource(R.string.models_none_body), stringResource(R.string.try_again)) { onAction(Action.Refresh(true)) }
        else CircularProgressIndicator(Modifier.align(Alignment.Center))
        return
    }
    val field = guide.fields.find { it.id == fieldId } ?: guide.fields.first()
    var detail by remember { mutableStateOf<AiModel?>(null) }
    val card = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLowest)
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant

    LazyColumn(
        Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp),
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
            Card(Modifier.padding(horizontal = 16.dp).readable(), MaterialTheme.shapes.large, card, CardDefaults.cardElevation(1.dp)) {
                Column(Modifier.padding(16.dp, 16.dp, 16.dp, 8.dp)) {
                    Text(stringResource(R.string.top_for, field.name.lowercase()), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                    Text(field.about, style = MaterialTheme.typography.bodyMedium, color = quiet)
                }
                field.top.forEachIndexed { index, model ->
                    if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    Column(Modifier.fillMaxWidth().clickable(role = Role.Button) { detail = model }.padding(16.dp, 12.dp)) {
                        Text(stringResource(R.string.rank_name, model.rank, model.name), style = MaterialTheme.typography.titleMedium)
                        Text(costLine(model), style = MaterialTheme.typography.bodyMedium, color = quiet)
                    }
                }
            }
        }
        if (field.free.isNotEmpty() || field.noFree != null) item {
            Card(Modifier.padding(horizontal = 16.dp).readable(), MaterialTheme.shapes.large, card, CardDefaults.cardElevation(1.dp)) {
                Text(
                    stringResource(R.string.free_title), Modifier.padding(16.dp, 16.dp, 16.dp, if (field.free.isEmpty()) 4.dp else 8.dp).semantics { heading() },
                    style = MaterialTheme.typography.titleLarge,
                )
                if (field.free.isEmpty()) Text(field.noFree.orEmpty(), Modifier.padding(16.dp, 0.dp, 16.dp, 16.dp), style = MaterialTheme.typography.bodyMedium)
                field.free.forEachIndexed { index, model ->
                    if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    Column(Modifier.fillMaxWidth().clickable(role = Role.Button) { detail = model }.padding(16.dp, 12.dp)) {
                        Text(model.name, style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.free_line, model.cost.orEmpty(), model.rank), style = MaterialTheme.typography.bodyMedium, color = quiet)
                    }
                }
            }
        }
        field.bestOpen?.let { model ->
            item {
                Card({ detail = model }, Modifier.padding(horizontal = 16.dp).readable(), shape = MaterialTheme.shapes.large, colors = card, elevation = CardDefaults.cardElevation(1.dp)) {
                    Column(Modifier.padding(16.dp), Arrangement.spacedBy(4.dp)) {
                        Text(stringResource(R.string.open_title), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                        Text(model.name, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.open_rank, model.maker, model.rank), style = MaterialTheme.typography.bodyMedium, color = quiet)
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
                TextButton({ openLink(field.sourceUrl) }, contentPadding = PaddingValues(0.dp)) { Text(stringResource(R.string.see_ranking)) }
            }
        }
    }
    detail?.let { ModelSheet(it, openLink) { detail = null } }
}

@Composable
private fun costLine(model: AiModel): String = when {
    model.cost != null -> stringResource(R.string.cost_line, model.maker, model.cost)
    model.open -> stringResource(R.string.cost_open, model.maker)
    model.freePlan == true && model.app != null -> stringResource(R.string.cost_free_plan, model.maker, model.app)
    else -> stringResource(R.string.cost_unknown, model.maker)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModelSheet(model: AiModel, openLink: (String) -> Unit, close: () -> Unit) {
    ModalBottomSheet(close) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(24.dp, 0.dp, 24.dp, 24.dp).navigationBarsPadding(), Arrangement.spacedBy(8.dp)) {
            Text(model.name, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
            Text(stringResource(R.string.detail_maker, model.maker), style = MaterialTheme.typography.bodyLarge)
            if (model.cost != null) Text(model.cost, style = MaterialTheme.typography.titleMedium)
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
                    stringResource(R.string.detail_checked, dayText(model.plansChecked)), Modifier.padding(bottom = 8.dp),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (model.app != null && model.appUrl != null) {
                Button({ openLink(model.appUrl) }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.open_app, model.app)) }
            }
            if (model.plansUrl != null) {
                OutlinedButton({ openLink(model.plansUrl) }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.see_plans)) }
            }
        }
    }
}
