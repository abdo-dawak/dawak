package com.abdo.dawak.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Star
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abdo.dawak.R
import com.abdo.dawak.data.Warning
import com.abdo.dawak.data.Clinical
import com.abdo.dawak.data.Drug
import com.abdo.dawak.util.ClinicalText
import com.abdo.dawak.util.Fmt
import com.abdo.dawak.util.Look
import com.abdo.dawak.util.Typo
import com.abdo.dawak.vm.DetailUiState

/** One medicine: what the Egyptian source says about this product, then the facts and the price. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailScreen(state: DetailUiState, onBack: () -> Unit, onToggleFavorite: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
                    IconButton(onClick = onToggleFavorite) {
                        Icon(
                            if (state.favorite) Icons.Filled.Star else Icons.Outlined.Star,
                            contentDescription = stringResource(
                                if (state.favorite) R.string.fav_remove else R.string.fav_add,
                            ),
                            tint = if (state.favorite) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
            )
        },
    ) { pad ->
        val drug = state.drug
        if (drug == null && state.loading) {
            // the row and its clinical text are read off the main thread: say so instead of
            // drawing an empty medicine while it arrives
            Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }
        if (state.error || drug == null) {
            Column(Modifier.fillMaxSize().padding(pad).padding(20.dp)) {
                Text(
                    stringResource(if (state.error) R.string.detail_load_error else R.string.unknown_name),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            return@Scaffold
        }
        Column(
            Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = painterResource(Look.formIcon(drug.route, drug.en)),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(Look.classColor(drug.cls)),
                    modifier = Modifier.size(44.dp),
                )
                Column(Modifier.padding(start = 12.dp)) {
                    Text(
                        Typo.name(drug.name.ifEmpty { stringResource(R.string.unknown_name) }),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    if (drug.en.isNotEmpty()) {
                        Text(Typo.name(drug.en), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            // A substance withdrawn or restricted in other markets, or a product that is cancelled
            // or an illegal import: the product stays, the warning sits above everything else on
            // the card. A restriction abroad is stated calmly; a product you cannot buy is not.
            state.warning?.let { WarningCard(it) }
            // One uses card only, and it is the substances': the approved line the Egyptian Drug
            // Authority publishes for the product is not a card of its own. He asked for that from
            // the first round, and the note under the title says the card is the substance's.
            val uses = remember(state.ingredientUses) {
                groupByText(state.ingredientUses.map { it.prettyName() to it.ar })
            }
            if (uses.isNotEmpty()) {
                IngredientUsesCard(uses, state.ingredients.size)
            } else {
                // nothing is known for these substances: the card says so instead of disappearing,
                // so a gap in the data does not read as "this medicine has no uses"
                SectionCard(stringResource(R.string.ing_uses_title)) {
                    BodyText(stringResource(R.string.ing_uses_missing), 15)
                }
            }
            // the cleaning is fifteen regex passes per string: once per text, not per recomposition
            val contra = remember(state.clinical.contra) { ClinicalText.clean(state.clinical.contra) }
            if (contra.isNotEmpty()) {
                // cleaned first: a card with a heading and nothing under it claims a section exists
                SectionCard(stringResource(R.string.contraindications)) {
                    BodyText(contra, 15)
                }
            }
            PriceCard(drug)
            InfoCard(drug)
            if (state.showUs && state.ingredients.isNotEmpty()) {
                SectionCard(stringResource(R.string.us_label_title), secondaryHeading = true) {
                    BodyText(stringResource(R.string.us_label_warning), 12, secondary = true)
                    val multi = state.ingredients.size > 1
                    state.ingredients.forEach { ing ->
                        if (multi) BodyText(ing.prettyName(), 13, secondary = true)
                        val indEn = remember(ing.indEn) { ClinicalText.clean(ing.indEn) }
                        if (indEn.isNotEmpty()) {
                            BodyText(stringResource(R.string.us_label_uses_en), 11, secondary = true)
                            LatinText(indEn, 12)
                        }
                        val conEn = remember(ing.conEn) { ClinicalText.clean(ing.conEn) }
                        if (conEn.isNotEmpty()) {
                            BodyText(stringResource(R.string.us_label_con_en), 11, secondary = true)
                            LatinText(conEn, 12)
                        }
                    }
                }
            }
            Text(
                stringResource(R.string.detail_disclaimer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}

/** One line of a card, and the substances that carry it: two substances saying the same thing
 *  share one block instead of printing the same sentence twice. */
private data class TextBlock(val text: String, val names: List<String>)

/** Past this many lines the substance names stop helping and turn the card into a wall. */
private const val NAMED_LIMIT = 6

/** Unique cleaned texts in first-seen order, each with the substances that carry it. */
private fun groupByText(items: List<Pair<String, String>>): List<TextBlock> {
    val order = LinkedHashMap<String, MutableList<String>>()
    for ((name, raw) in items) {
        val text = ClinicalText.clean(raw).trim()
        if (text.isEmpty()) continue
        val names = order.getOrPut(text) { mutableListOf() }
        if (name.isNotBlank() && !names.contains(name)) names.add(name)
    }
    return order.map { (text, names) -> TextBlock(text, names) }
}

@Composable
private fun IngredientUsesCard(blocks: List<TextBlock>, ingredientCount: Int) {
    SectionCard(stringResource(R.string.ing_uses_title)) {
        // the title says whose uses these are, and nothing sits between it and the first line: he
        // sent a screenshot of the card with a title and one line and asked for exactly that
        // The substance is named whenever the product has more than one: a product with three
        // substances whose list covers only one of them must not look like the whole product's
        // uses are that one substance's.
        BlockList(blocks, named = blocks.size > 1 || ingredientCount > 1)
    }
}

/**
 * The lines of a card, each under the substance it belongs to. Past six lines the names are drawn
 * once at the end instead: ORCINTA carries 26 substances, and 26 name lines is not a card a patient
 * reads.
 */
@Composable
private fun BlockList(blocks: List<TextBlock>, named: Boolean) {
    if (blocks.size > NAMED_LIMIT) {
        blocks.forEach { BodyText(it.text, 15) }
        val all = blocks.flatMap { it.names }.distinct()
        if (all.isNotEmpty()) {
            BodyText(stringResource(R.string.ing_uses_of_many, all.joinToString(", ")), 12, secondary = true)
        }
        return
    }
    blocks.forEachIndexed { i, block ->
        // a little air between substances: with several of them the block is otherwise one wall
        Column(Modifier.fillMaxWidth().padding(top = if (i == 0) 0.dp else 8.dp)) {
            if (named && block.names.isNotEmpty()) {
                BodyText(
                    if (block.names.size > 1) {
                        stringResource(R.string.ing_uses_of_many, block.names.joinToString(", "))
                    } else {
                        stringResource(R.string.ing_uses_of, block.names[0])
                    },
                    13,
                    secondary = true,
                )
            }
            BodyText(block.text, 15)
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    secondaryHeading: Boolean = false,
    accent: Color? = null,
    content: @Composable () -> Unit,
) {
    Card(
        Modifier.fillMaxWidth().padding(top = 10.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = accent ?: if (secondaryHeading) MaterialTheme.colorScheme.onSurfaceVariant
                else MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(bottom = 4.dp),
            )
            content()
        }
    }
}

/**
 * The warning card. A product that is only restricted in some countries is sold normally in
 * Egypt, so its line is amber and says so in words: a red warning on something he can buy in any
 * pharmacy would scare him off it for no reason. A product that is withdrawn, cancelled or an
 * illegal import keeps the firm red, because there the warning is the point.
 */
@Composable
private fun WarningCard(w: Warning) {
    val calm = w.kind == "restricted"
    val accent = if (calm) Color(0xFFB26A00) else MaterialTheme.colorScheme.error
    val title = if (w.isProductStatus) stringResource(R.string.warning_title_product)
    else stringResource(R.string.warning_title_substance)
    SectionCard(title, accent = accent) {
        Text(
            w.text,
            style = MaterialTheme.typography.bodyMedium,
            color = if (calm) MaterialTheme.colorScheme.onSurface else accent,
        )
    }
}

@Composable
private fun BodyText(text: String, size: Int, secondary: Boolean = false) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        fontSize = size.sp,
        color = if (secondary) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(top = 2.dp),
    )
}

/** English text laid out left to right inside the Arabic screen. */
@Composable
private fun LatinText(text: String, size: Int) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            fontSize = size.sp,
            textAlign = TextAlign.Start,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
        )
    }
}

@Composable
private fun PriceCard(drug: Drug) {
    Card(
        Modifier.fillMaxWidth().padding(top = 10.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.price),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Text(
                // a price the source does not carry must not read as "free"
                if (drug.price > 0) "${Fmt.price(drug.price)} ${stringResource(R.string.egp)}"
                else stringResource(R.string.price_unknown),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun InfoCard(drug: Drug) {
    Card(
        Modifier.fillMaxWidth().padding(top = 10.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(16.dp)) {
            InfoRow(stringResource(R.string.composition), drug.sci)
            InfoRow(stringResource(R.string.drug_class), Look.classText(drug.cls))
            InfoRow(stringResource(R.string.manufacturer), drug.mfr)
            Fmt.formRes(drug.en, drug.ar, drug.route)?.let { InfoRow(stringResource(R.string.route), stringResource(it)) }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    if (value.isBlank()) return
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        // a long Latin value wraps on word boundaries, and a short tail ("CO.") is kept with the
        // word before it instead of being left alone on its own line. The value also gets its own
        // left-to-right direction: in an Arabic paragraph the closing full stop of an English
        // name is neutral, so it jumps to the other end of the line.
        val latin = !ClinicalText.hasArabic(value)
        val body: @Composable () -> Unit = {
            Text(
                Typo.noOrphan(value),
                style = MaterialTheme.typography.bodyMedium,
                fontSize = 13.sp,
                lineHeight = 19.sp,
                textAlign = if (latin) TextAlign.Start else TextAlign.Start,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (latin) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) { body() }
        } else {
            body()
        }
    }
}
