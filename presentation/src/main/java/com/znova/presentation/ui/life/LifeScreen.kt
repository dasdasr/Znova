@file:OptIn(ExperimentalMaterial3Api::class)

package com.znova.presentation.ui.life

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.znova.app.GameViewModel
import com.znova.app.GameViewModel.UiState
import com.znova.engine.core.ActivityId
import com.znova.engine.life.ChanceBreakdown
import com.znova.engine.life.FeedEntry
import com.znova.engine.life.InteractKind
import com.znova.engine.life.LifeView
import com.znova.engine.life.PersonView
import com.znova.engine.life.PursuitView
import com.znova.engine.life.Rarity
import com.znova.engine.life.StartOptionView
import com.znova.engine.state.LifeState
import com.znova.engine.state.Tier
import com.znova.presentation.model.keyLabel
import com.znova.presentation.ui.DecisionPanel
import kotlinx.coroutines.launch

private sealed interface Sel {
    data class P(val uid: String) : Sel
    data class O(val activity: ActivityId, val opportunity: String?) : Sel
    data object Add : Sel
}

@Composable
internal fun LifeScreen(
    state: UiState,
    vm: GameViewModel,
) {
    val life = state.life ?: return
    val view = state.view ?: return
    var debug by rememberSaveable { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Sel?>(null) }

    Row(Modifier
        .fillMaxSize()
        .padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        LeftPanel(Modifier
            .weight(0.24f)
            .fillMaxHeight(), state, life, view, vm, debug) { debug = it }
        CenterPanel(Modifier
            .weight(0.42f)
            .fillMaxHeight(), state, view, vm, debug)
        RightPanel(Modifier
            .weight(0.34f)
            .fillMaxHeight(), view) { selected = it }
    }
    selected?.let { DetailDialog(it, view, vm, onSelect = { s -> selected = s }) { selected = null } }
}


@Composable
private fun LeftPanel(
    modifier: Modifier,
    state: UiState,
    life: LifeState,
    view: LifeView,
    vm: GameViewModel,
    debug: Boolean,
    onDebug: (Boolean) -> Unit,
) {
    val c = life.character
    val blocked = view.decision != null
    Card(modifier) {
        LazyColumn(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item { Text("ZNOVA", style = MaterialTheme.typography.titleLarge) }
            item {
                Text(
                    "${view.date.year}-${view.date.month.toString().padStart(2, '0')}",
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalButton(onClick = vm::togglePlay, enabled = !blocked) {
                        Text(if (state.playing) "■" else "▶")
                    }
                    OutlinedButton(onClick = vm::nextMonth, enabled = !blocked && !state.playing) { Text("+1") }
                    OutlinedButton(onClick = vm::cycleSpeed) { Text("x${state.speed}") }
                }
            }
            item { HorizontalDivider() }
            item { Text(c.name, style = MaterialTheme.typography.titleMedium) }
            item { Text("${view.ageYears} y · money ${c.money}") }
            if (c.tags.isNotEmpty()) {
                item {
                    Text(
                        c.tags.keys.joinToString(" · ") { it.keyLabel() },
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
            items(c.stats.entries.toList(), key = { "st:" + it.key.id }) { (k, v) -> Meter(k.keyLabel(), v, 100) }
            item { HorizontalDivider() }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Debug info", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    Switch(checked = debug, onCheckedChange = onDebug)
                }
            }
            if (debug) {
                item {
                    Text(
                        "seed ${life.seed} · slots ${view.slotsTotal - view.slotsFree}/${view.slotsTotal}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                items(
                    c.skills.entries.filter { it.value > 0 },
                    key = { "sk:" + it.key.id }) { (k, v) -> Meter(k.keyLabel(), v, 10) }
                item {
                    Text(
                        c.views.entries.joinToString("  ") { "${it.key.keyLabel()} ${it.value}" },
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                item {
                    Text(
                        "flags: " + c.flags.keys.joinToString { it.keyLabel() },
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            item { OutlinedButton(onClick = vm::openMap) { Text("Map") } }
        }
    }
}

@Composable
private fun Meter(label: String, value: Int, max: Int) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodySmall)
            Text("$value", style = MaterialTheme.typography.bodySmall)
        }
        LinearProgressIndicator(
            progress = { (value.toFloat() / max).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun CenterPanel(
    modifier: Modifier,
    state: UiState,
    view: LifeView,
    vm: GameViewModel,
    debug: Boolean,
) {
    val entries = remember(view.feed, debug) {
        view.feed.asReversed().filter { debug || it.text.isNotBlank() }
    }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var follow by remember { mutableStateOf(true) }

    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress to listState.firstVisibleItemIndex }
            .collect { (scrolling, index) -> if (scrolling) follow = index == 0 }
    }
    LaunchedEffect(entries.firstOrNull()?.seq) {
        if (follow) listState.scrollToItem(0)
    }

    Card(modifier) {
        Column(Modifier.padding(12.dp)) {
            Text("Life", style = MaterialTheme.typography.titleLarge)
            state.error?.let { Text("Rejected: $it", color = MaterialTheme.colorScheme.error) }
            view.intent?.let { i ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Leaning towards: ${i.label} (${i.monthsLeft} mo)", Modifier.weight(1f))
                    OutlinedButton(onClick = vm::dismissIntent) { Text("Not now") }
                }
            }
            Box(Modifier
                .weight(1f)
                .fillMaxWidth()) {
                LazyColumn(state = listState, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(entries, key = { it.seq }) { FeedCard(it, debug) }
                }
                if (!follow) {
                    FilledTonalButton(
                        onClick = {
                            follow = true
                            scope.launch { listState.animateScrollToItem(0) }
                        },
                        modifier = Modifier.align(Alignment.TopEnd),
                    ) { Text("↑ Latest") }
                }
            }
            view.decision?.let { d ->
                HorizontalDivider(Modifier.padding(vertical = 6.dp))
                DecisionPanel(d, view.queued, vm::resolve)
            }
        }
    }
}

@Composable
private fun FeedCard(entry: FeedEntry, debug: Boolean) {
    val text = entry.text.ifBlank { "${entry.kind}: ${entry.source}" }
    val check = entry.check?.let { "  [check: $it]" }.orEmpty()
    when (entry.tier) {
        Tier.MAJOR ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Column(Modifier
                    .padding(10.dp)
                    .fillMaxWidth()) {
                    Text("m${entry.month}", style = MaterialTheme.typography.labelSmall)
                    Text(text + check, style = MaterialTheme.typography.titleMedium)
                }
            }

        Tier.MEDIUM ->
            Column {
                Text("m${entry.month}", style = MaterialTheme.typography.labelSmall)
                Text(text + check, style = MaterialTheme.typography.bodyLarge)
            }

        Tier.MINOR ->
            Text(
                "m${entry.month}  $text$check",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
    }
}


@Composable
private fun RightPanel(
    modifier: Modifier,
    view: LifeView,
    onOpen: (Sel) -> Unit,
) {
    val offers = view.opportunities
    Card(modifier) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "h-act") {
                Text(
                    "Activities  ${view.slotsTotal - view.slotsFree}/${view.slotsTotal}",
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            gridItems(view.pursuits, key = { "p:" + it.uid }) { p -> ActivityCard(p) { onOpen(Sel.P(p.uid)) } }
            item(key = "add") { AddCard { onOpen(Sel.Add) } }
            item(span = { GridItemSpan(maxLineSpan) }, key = "h-opp") {
                Text("Opportunities", style = MaterialTheme.typography.titleMedium)
            }
            if (offers.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "none") {
                    Text("Nothing on the horizon.", style = MaterialTheme.typography.bodySmall)
                }
            }
            gridItems(
                offers,
                key = { "o:" + (it.opportunity ?: it.activity.id) },
                span = { GridItemSpan(maxLineSpan) },
            ) { o -> OpportunityStrip(o) { onOpen(Sel.O(o.activity, o.opportunity)) } }
        }
    }
}

private fun categoryIcon(category: String): String =
    when (category) {
        "work" -> "💼"
        "study" -> "📚"
        "body" -> "🏋"
        "home" -> "🏠"
        "money" -> "💰"
        "art" -> "🎸"
        "crime" -> "🕶"
        "social" -> "👥"
        else -> "◆"
    }

@Composable
private fun ActivityCard(p: PursuitView, onClick: () -> Unit) {
    Card(onClick = onClick) {
        Column(Modifier
            .padding(10.dp)
            .fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("◆", fontSize = 28.sp) // placeholder icon
            Text(p.label, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium, maxLines = 2)
            p.durationMonths?.let {
                LinearProgressIndicator(
                    progress = { (p.progress.toFloat() / it).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                )
                Text("${p.monthsLeft ?: 0} mo left", style = MaterialTheme.typography.labelSmall)
            } ?: Text("ongoing · ${p.progress} mo", style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun AddCard(onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = Modifier
        .fillMaxWidth()
        .padding(vertical = 4.dp)) {
        Text("+  new", style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun OpportunityStrip(o: StartOptionView, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(categoryIcon(o.category))
            Column(Modifier.weight(1f)) {
                Text(o.label, style = MaterialTheme.typography.bodyMedium)
                val tail = buildString {
                    if (o.rarity == Rarity.RARE) append("rare · ")
                    o.monthsLeft?.let { append("${it} mo left") }
                    if (!o.available) append(" · unavailable")
                }
                if (tail.isNotBlank()) Text(tail, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}


private fun signed(v: Int) = if (v >= 0) "+$v" else "$v"

private fun ChanceBreakdown.explain(): String =
    buildString {
        append("${skill.keyLabel()} $skillLevel")
        bonuses.forEach { append(" ${signed(it.amount)}") }
        if (modifierBonus != 0) append(" ${signed(modifierBonus)} (traits)")
        if (memoryBonus != 0) append(" ${signed(memoryBonus)} (history)")
        append(" vs $difficulty → $chancePercent%")
    }

@Composable
private fun DetailDialog(
    sel: Sel,
    view: LifeView,
    vm: GameViewModel,
    onSelect: (Sel) -> Unit,
    onClose: () -> Unit,
) {
    when (sel) {
        Sel.Add -> {
            val list = view.initiatives.filter { it.available }
            AlertDialog(
                onDismissRequest = onClose,
                confirmButton = { TextButton(onClick = onClose) { Text("Close") } },
                title = { Text("Always available") },
                text = {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(list, key = { "ad:" + it.activity.id }) { o ->
                            OpportunityStrip(o) { onSelect(Sel.O(o.activity, o.opportunity)) }
                        }
                    }
                },
            )
        }

        is Sel.P -> {
            val p = view.pursuits.firstOrNull { it.uid == sel.uid }
            if (p == null) {
                LaunchedEffect(Unit) { onClose() }
                return
            }
            AlertDialog(
                onDismissRequest = onClose,
                confirmButton = { TextButton(onClick = onClose) { Text("Close") } },
                dismissButton = {
                    TextButton(onClick = { vm.drop(p.uid); onClose() }) { Text("Drop") }
                },
                title = { Text(p.label) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Progress ${p.progress}" + (p.durationMonths?.let { " / $it" } ?: " (ongoing)"))
                        if (p.monthlyCost > 0) Text("Costs ${p.monthlyCost}/mo")
                        p.chance?.let { Text("At the end: ${it.explain()}") }
                        val l = p.leaveLoss
                        Text("If you quit: lose ${l.progressLost}, keep ${l.progressKept}, relations −${l.attitudeLoss}, cooldown ${l.restartCooldownMonths} mo")
                    }
                },
            )
        }

        is Sel.O -> {
            val o = (view.opportunities + view.initiatives)
                .firstOrNull { it.activity == sel.activity && it.opportunity == sel.opportunity }
            if (o == null) {
                LaunchedEffect(Unit) { onClose() }
                return
            }
            AlertDialog(
                onDismissRequest = onClose,
                confirmButton = {
                    Button(
                        enabled = o.available,
                        onClick = { vm.start(o.activity, o.opportunity); onClose() }) { Text("Start") }
                },
                dismissButton = { TextButton(onClick = onClose) { Text("Close") } },
                title = { Text(o.label) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        o.source?.takeIf { it.isNotBlank() }?.let { Text("From: $it") }
                        o.durationMonths?.let { Text("Takes $it mo") } ?: Text("Ongoing")
                        Text(
                            "Slots ${o.slotCost}" + if (o.moneyCost > 0) " · ${o.moneyCost} up front" else "" +
                                if (o.monthlyCost > 0) " · ${o.monthlyCost}/mo" else ""
                        )
                        o.chance?.let { Text("Chance: ${it.explain()}") }
                        if (!o.available) Text(
                            "Not now: ${o.whyNot.joinToString { it.reason.name }}",
                            color = MaterialTheme.colorScheme.error
                        )
                        o.replace.forEach { r ->
                            val label = view.pursuits.firstOrNull { it.uid == r.pursuit }?.label ?: r.pursuit
                            OutlinedButton(
                                enabled = r.canStartAfter,
                                onClick = { vm.replace(r.pursuit, o.activity, o.opportunity); onClose() },
                            ) { Text("Swap out $label (lose ${r.loss.progressLost})") }
                        }
                    }
                },
            )
        }
    }
}
