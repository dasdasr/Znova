package com.znova.presentation.model

import com.znova.engine.core.LegacyId
import com.znova.engine.meta.ConcludeResult
import com.znova.engine.meta.LaboratoryView
import com.znova.engine.state.LifeState

data class LegacyOption(
    val id: LegacyId,
    val label: String,
)

data class SummaryUi(
    val title: String,
    val cause: String,
    val ageYears: Int,
    val chronicle: List<String>,
    val achievements: List<String>,
    val unlocks: List<String>,
    val gaps: List<String>,
)

internal fun LaboratoryView.toLegacyOptions(): List<LegacyOption> =
    legacies.map { LegacyOption(it.id, it.id.id) }

internal fun ConcludeResult.toUi(life: LifeState): SummaryUi {
    val ending = checkNotNull(life.ending) { "conclude() called for a life that has not ended" }
    return SummaryUi(
        title = summary.title,
        cause = ending.cause,
        ageYears = ending.ageMonths / 12,
        chronicle = summary.highlights.map { "${it.ageYears}: ${it.text}" },
        achievements = newAchievements.map { it.toString() },
        unlocks = newUnlocks.map { it.toString() },
        gaps = archiveGaps,
    )
}

/** Normalizes key.toString() into a readable identifier */
internal fun Any.keyLabel(): String =
    toString().substringAfter('(', toString()).substringAfter('=').removeSuffix(")")
