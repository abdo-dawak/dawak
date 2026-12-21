package com.abdo.dawak.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.height
import androidx.compose.material3.OutlinedTextField
import com.abdo.dawak.R
import com.abdo.dawak.data.Drug
import com.abdo.dawak.util.Fmt
import com.abdo.dawak.util.Look
import com.abdo.dawak.util.Typo
import com.abdo.dawak.vm.HomeUiState

/**
 * The search screen: a text box, the favourites filter, and either the searches he ran before or
 * the rows a query found. There is no full list and no category chips.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: HomeUiState,
    listState: LazyListState,
    onQuery: (String) -> Unit,
    onHistory: (String) -> Unit,
    onToggleFavorites: () -> Unit,
    onOpen: (Long) -> Unit,
    onSettings: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name), fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(onClick = onToggleFavorites) {
                        Icon(
                            if (state.favoritesOnly) Icons.Filled.Star else Icons.Outlined.Star,
                            contentDescription = stringResource(
                                if (state.favoritesOnly) R.string.fav_filter_on else R.string.fav_filter_off,
                            ),
                            tint = if (state.favoritesOnly) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = onSettings) {
                        Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.settings))
                    }
                },
            )
        },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            OutlinedTextField(
                value = state.query,
                onValueChange = onQuery,
                singleLine = true,
                placeholder = { Text(stringResource(R.string.search_hint), style = MaterialTheme.typography.bodyMedium) },
                // a query of digits or Latin is typed left to right; an Arabic one stays right to left
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    textDirection = if (state.query.any { it in '\u0600'..'\u06FF' }) {
                        TextDirection.Content
                    } else {
                        TextDirection.Ltr
                    },
                ),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
            )
            if (!state.loading && !state.error && state.drugs.isNotEmpty()) {
                val capped = state.drugs.size >= 400
                Text(
                    text = stringResource(
                        if (capped) R.string.result_count_more else R.string.result_count,
                        if (capped) 400 else state.drugs.size,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 14.dp, top = 4.dp, bottom = 2.dp),
                )
            }
            Box(Modifier.fillMaxSize()) {
                when {
                    state.idle && state.history.isEmpty() -> Text(
                        stringResource(R.string.search_history_empty),
                        modifier = Modifier.padding(20.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    state.idle -> LazyColumn(Modifier.fillMaxSize()) {
                        item {
                            Text(
                                stringResource(R.string.search_history_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 6.dp),
                            )
                        }
                        items(state.history, key = { it }) { q ->
                            HistoryRow(q) { onHistory(q) }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                        }
                    }
                    state.error -> Text(
                        stringResource(R.string.search_error),
                        modifier = Modifier.padding(20.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    // an empty favourites filter is not an empty search: saying "no drug with this
                    // search" while nothing was searched makes the index look broken
                    state.drugs.isEmpty() && !state.loading && state.favoritesOnly -> Text(
                        stringResource(R.string.fav_empty),
                        modifier = Modifier.padding(20.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    state.drugs.isEmpty() && !state.loading -> Text(
                        stringResource(R.string.empty),
                        modifier = Modifier.padding(20.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    // the rows keep their place: opening a medicine and coming back must not put
                    // him at the top of a 400-row list again
                    else -> LazyColumn(Modifier.fillMaxSize(), state = listState) {
                        items(state.drugs, key = { it.id }) { d ->
                            DrugRow(d) { onOpen(d.id) }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                        }
                    }
                }
                // the overlay is for the first read, when the screen has nothing else to show:
                // a later search must not blank the rows and claim the index is being prepared
                if (state.loading && state.drugs.isEmpty()) {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background.copy(alpha = 0.85f)) {
                        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator()
                            Text(
                                stringResource(R.string.loading_index),
                                modifier = Modifier.padding(top = 12.dp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryRow(query: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Filled.Search,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
        Text(
            Typo.name(query),
            style = MaterialTheme.typography.bodyLarge,
            fontSize = 15.sp,
            lineHeight = 20.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(start = 10.dp),
        )
    }
}

@Composable
private fun DrugRow(d: Drug, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painter = painterResource(Look.formIcon(d.route, d.en)),
            contentDescription = null,
            colorFilter = ColorFilter.tint(Look.classColor(d.cls)),
            modifier = Modifier.size(26.dp),
        )
        Column(Modifier.weight(1f).clipToBounds().padding(start = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    Typo.name(d.name.ifEmpty { stringResource(R.string.unknown_name) }),
                    style = MaterialTheme.typography.bodyLarge,
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    softWrap = true,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f, fill = false),
                )
                // a product that is cancelled, an illegal import or withdrawn says so in the list
                // too: browsing by price, he must not meet one of them looking perfectly ordinary
                if (d.warnKind.isNotEmpty()) {
                    val calm = d.warnKind == "restricted"
                    Icon(
                        Icons.Filled.Warning,
                        contentDescription = stringResource(R.string.warn_row),
                        tint = if (calm) Color(0xFFB26A00) else MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(start = 6.dp).size(15.dp),
                    )
                }
            }
            if (d.en.isNotEmpty()) {
                Text(
                    Typo.name(d.en),
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            // the same trade name can belong to several products with different substances: the
            // company and the substance under the name are what tell them apart
            val sub = listOf(d.mfr, d.sci).filter { it.isNotBlank() }.joinToString(" · ")
            if (sub.isNotEmpty()) {
                Text(
                    Typo.name(sub),
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 10.5.sp,
                    lineHeight = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(start = 8.dp)) {
            Text(
                if (d.price > 0) "${Fmt.price(d.price)} ${stringResource(R.string.egp)}"
                else stringResource(R.string.price_unknown),
                style = MaterialTheme.typography.bodyMedium,
                fontSize = 13.sp,
                lineHeight = 17.sp,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
            )
            Fmt.formRes(d.en, d.ar, d.route)?.let {
                Text(
                    stringResource(it),
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 10.5.sp,
                    lineHeight = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
