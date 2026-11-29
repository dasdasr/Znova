package com.znova.sim.core

import kotlinx.serialization.Serializable

enum class Importance { MINOR, NOTABLE, MAJOR }

/** What happened and what it came from. The single source of "why". */
@Serializable
data class JournalEntry(
    val id: JournalId,
    val tick: Tick,
    val module: ModuleId,
    val kind: String,
    val subject: EntityId?,
    val importance: Importance,
    val args: Map<String, Arg>,
    val cause: JournalId?,
)

/** The entry and its causes, newest first. */
fun WorldView.chain(id: JournalId, depth: Int = 6): List<JournalEntry> {
    val out = ArrayList<JournalEntry>()
    var current: JournalId? = id
    while (current != null && out.size < depth) {
        val entry = entry(current)
        out += entry
        current = entry.cause
    }
    return out
}
