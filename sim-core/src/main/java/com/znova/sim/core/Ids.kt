package com.znova.sim.core

import kotlinx.serialization.Serializable

@JvmInline
@Serializable
value class EntityId(val raw: Int)

@JvmInline
@Serializable
value class JournalId(val raw: Int)

@JvmInline
@Serializable
value class ModuleId(val id: String)

/** The only unit of time the core knows. A pack decides what one tick means. */
@JvmInline
@Serializable
value class Tick(val raw: Long) : Comparable<Tick> {
    operator fun plus(delta: Long): Tick = Tick(raw + delta)

    operator fun minus(delta: Long): Tick = Tick(raw - delta)

    operator fun minus(other: Tick): Long = raw - other.raw

    override fun compareTo(other: Tick): Int = raw.compareTo(other.raw)
}
