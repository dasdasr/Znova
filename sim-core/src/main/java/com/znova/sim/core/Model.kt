package com.znova.sim.core

import kotlinx.serialization.Serializable

@Serializable
data class Option(
    /** Id of a registered action. */
    val action: String,
    val label: Text,
    val args: Map<String, Arg> = emptyMap(),
    val odds: Odds? = null,
    /** If set, the option is visible but cannot be chosen; the text says what is missing. */
    val locked: Text? = null,
    /** Free labels for bots and analysis. */
    val tags: Set<String> = emptySet(),
)

/** A pending decision. */
@Serializable
data class Scene(
    val id: Int,
    val kind: String,
    val subject: EntityId?,
    val text: Text,
    val because: List<JournalId>,
    val options: List<Option>,
)

@Serializable
data class Decision(val scene: Int, val option: Int)

@Serializable
data class Ending(val tick: Tick, val reason: String, val subject: EntityId, val entry: JournalId)

/** A scheduled piece of work. Handled by the job handler registered under [kind]. */
@Serializable
data class Job(
    val seq: Long,
    val due: Tick,
    val module: ModuleId,
    val kind: String,
    val subject: EntityId?,
    val args: Map<String, Arg>,
    val cause: JournalId?,
)
