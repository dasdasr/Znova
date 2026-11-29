package com.znova.sim.core

import java.util.TreeMap
import java.util.TreeSet

/** Read-only view of the world */
interface WorldView {
    val now: Tick
    val seed: Long
    val protagonist: EntityId?
    val ending: Ending?
    val journal: List<JournalEntry>

    fun <T : Any> get(key: ComponentKey<T>, entity: EntityId): T?

    fun <T : Any> getValue(key: ComponentKey<T>, entity: EntityId): T

    fun <T : Any> all(key: ComponentKey<T>): List<Pair<EntityId, T>>

    fun <T : Any> relation(key: RelationKey<T>, from: EntityId, to: EntityId): T?

    fun <T : Any> outgoing(key: RelationKey<T>, from: EntityId): List<Pair<EntityId, T>>

    fun <T : Any> incoming(key: RelationKey<T>, to: EntityId): List<Pair<EntityId, T>>

    fun entry(id: JournalId): JournalEntry
}

/**
 * All mutable state of one life. Storage is erased internally, but every access goes through a typed key
 * that was registered by a module, so a wrong type cannot be stored or read.
 */
internal class World(override val seed: Long) : WorldView {
    override var now: Tick = Tick(0)
    override var protagonist: EntityId? = null
    override var ending: Ending? = null
    override val journal: MutableList<JournalEntry> = ArrayList()

    var nextEntity = 1
    var nextScene = 1
    var nextJob = 1L
    val components = HashMap<String, TreeMap<Int, Any>>()
    val relations = HashMap<String, TreeMap<Long, Any>>()
    val jobs = TreeSet(compareBy<Job>({ it.due }, { it.seq }))
    val scenes = ArrayList<Scene>()
    val draws = HashMap<String, Long>()
    val decisions = ArrayList<Decision>()

    @Suppress("UNCHECKED_CAST")
    override fun <T : Any> get(key: ComponentKey<T>, entity: EntityId): T? =
        components[key.id]?.get(entity.raw) as T?

    override fun <T : Any> getValue(key: ComponentKey<T>, entity: EntityId): T =
        get(key, entity) ?: error("Entity ${entity.raw} has no component ${key.id}")

    @Suppress("UNCHECKED_CAST")
    override fun <T : Any> all(key: ComponentKey<T>): List<Pair<EntityId, T>> =
        components[key.id]?.map { (e, v) -> EntityId(e) to v as T } ?: emptyList()

    @Suppress("UNCHECKED_CAST")
    override fun <T : Any> relation(key: RelationKey<T>, from: EntityId, to: EntityId): T? =
        relations[key.id]?.get(edge(from, to)) as T?

    @Suppress("UNCHECKED_CAST")
    override fun <T : Any> outgoing(key: RelationKey<T>, from: EntityId): List<Pair<EntityId, T>> {
        val store = relations[key.id] ?: return emptyList()
        val low = from.raw.toLong() shl 32
        val high = ((from.raw.toLong() + 1) shl 32) - 1
        return store.subMap(low, true, high, true).map { (k, v) -> EntityId((k and MASK).toInt()) to v as T }
    }

    @Suppress("UNCHECKED_CAST")
    override fun <T : Any> incoming(key: RelationKey<T>, to: EntityId): List<Pair<EntityId, T>> {
        val store = relations[key.id] ?: return emptyList()
        return store.entries
            .filter { (it.key and MASK).toInt() == to.raw }
            .map { EntityId((it.key ushr 32).toInt()) to it.value as T }
    }

    override fun entry(id: JournalId): JournalEntry = journal[id.raw - 1]

    fun <T : Any> put(key: ComponentKey<T>, entity: EntityId, value: T) {
        require(entity.raw in 1 until nextEntity) { "Unknown entity ${entity.raw}" }
        components.getOrPut(key.id) { TreeMap() }[entity.raw] = value
    }

    fun remove(key: ComponentKey<*>, entity: EntityId) {
        components[key.id]?.remove(entity.raw)
    }

    fun <T : Any> link(key: RelationKey<T>, from: EntityId, to: EntityId, payload: T) {
        require(from.raw in 1 until nextEntity && to.raw in 1 until nextEntity) { "Unknown entity in link" }
        relations.getOrPut(key.id) { TreeMap() }[edge(from, to)] = payload
    }

    fun unlink(key: RelationKey<*>, from: EntityId, to: EntityId) {
        relations[key.id]?.remove(edge(from, to))
    }

    private fun edge(from: EntityId, to: EntityId): Long = (from.raw.toLong() shl 32) or (to.raw.toLong() and MASK)

    private companion object {
        const val MASK = 0xffffffffL
    }
}
