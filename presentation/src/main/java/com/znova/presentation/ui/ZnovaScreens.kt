package com.znova.presentation.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.znova.app.GameViewModel
import com.znova.engine.life.ChoiceView
import com.znova.engine.life.DecisionPrompt
import com.znova.engine.life.FeedEntry
import com.znova.engine.state.Tier
import com.znova.presentation.ui.laboratory.LaboratoryScreen
import com.znova.presentation.ui.life.LifeScreen
import com.znova.presentation.ui.summary.SummaryScreen
import com.znova.presentation.ui.map.MapScreen

/** Bare Compose, no design: the goal is to play a full life by hand and see what is boring or broken. */
@Composable
fun ZnovaRoot(vm: GameViewModel) {
    val state by vm.state.collectAsState()

    MaterialTheme {
        Surface(Modifier.fillMaxSize()) {
            Box(Modifier.safeDrawingPadding()) {
                when (state.screen) {
                    GameViewModel.Screen.LABORATORY -> LaboratoryScreen(state, vm)
                    GameViewModel.Screen.LIFE -> LifeScreen(state, vm)
                    GameViewModel.Screen.SUMMARY -> SummaryScreen(state, vm)
                    GameViewModel.Screen.MAP ->
                        MapScreen(modifier = Modifier.fillMaxSize(), onBack = vm::closeMap)
                }
            }
        }
    }
}

@Composable
internal fun FeedRow(entry: FeedEntry) {
    val style =
        when (entry.tier) {
            Tier.MAJOR -> MaterialTheme.typography.titleLarge
            Tier.MEDIUM -> MaterialTheme.typography.bodyLarge
            Tier.MINOR -> MaterialTheme.typography.bodySmall
        }
    // System entries have empty text: show their kind code (the UI localizes it later).
    val text = entry.text.ifBlank { "${entry.kind}: ${entry.source}" }
    val check = entry.check?.let { " [check: $it]" }.orEmpty()
    Text("m${entry.month}  $text$check", style = style)
}

private fun ChoiceView.title(): String {
    val base = label.ifBlank { id }
    val chance = chance?.let { " (${it.chancePercent}%)" }.orEmpty()
    return base + chance
}

@Composable
internal fun DecisionPanel(
    decision: DecisionPrompt,
    queued: Int,
    onResolve: (decisionUid: String, choiceId: String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val head = decision.text.ifBlank { decision.kind.name }
        Text(
            if (queued > 0) "$head  (+$queued queued)" else head,
            style = MaterialTheme.typography.titleMedium,
        )
        decision.choices.forEach { choice ->
            Button(
                onClick = { onResolve(decision.uid, choice.id) },
                enabled = choice.enabled,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(choice.title()) }
            val hint = choice.lockedHint
            if (!choice.enabled && hint != null) Text(hint, style = MaterialTheme.typography.bodySmall)
        }
    }
}

internal fun LazyListScope.section(
    title: String,
    lines: List<String>,
) {
    if (lines.isEmpty()) return
    item { Text(title, style = MaterialTheme.typography.titleMedium) }
    items(lines) { Text("- $it") }
}
