package com.znova.sim.core

import java.util.TreeMap
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

private val JSON = Json { encodeDefaults = true }

/** Complete, versioned state of a life. Contains no code. */
@Serializable
data class Snapshot(
    val format: Int,
    val packId: String,
    val packVersion: Int,
    val moduleVersions: Map<String, Int>,
    val seed: Long,
    val tick: Tick,
    val protagonist: EntityId?,
    val ending: Ending?,
    val nextEntity: Int,
    val nextScene: Int,
    val nextJob: Long,
    val draws: Map<String, Long>,
    val components: Map<String, Map<Int, JsonElement>>,
    val relations: Map<String, Map<Long, JsonElement>>,
    val jobs: List<Job>,
    val scenes: List<Scene>,
    val journal: List<JournalEntry>,
    val decisions: List<Decision>,
) {
    fun toJson(): String = JSON.encodeToString(Snapshot.serializer(), this)

    companion object {
        const val FORMAT = 1

        fun fromJson(text: String): Snapshot = JSON.decodeFromString(Snapshot.serializer(), text)
    }
}

/**
 * One running life. Time passes by itself inside [advance] until a scene needs the player or the life ends.
 * The same pack, seed and list of decisions always produce the same life.
 */
class Sim private constructor(
    val pack: Pack,
    private val registry: Registry,
    private val world: World,
) {
    val view: WorldView get() = world
    val ending: Ending? get() = world.ending
    val decisions: List<Decision> get() = world.decisions
    val scene: Scene? get() = world.scenes.firstOrNull()

    /** Runs scheduled work until a scene is open (returned) or the life has ended (null). */
    fun advance(maxJobs: Int = MAX_JOBS): Scene? {
        var steps = 0
        while (true) {
            if (world.ending != null) return null
            world.scenes.firstOrNull()?.let { return it }
            val job = world.jobs.pollFirst()
                ?: error("Simulation stalled at tick ${world.now.raw}: nothing is scheduled and the life has not ended")
            check(++steps <= maxJobs) { "More than $maxJobs jobs without a scene or an ending (last job '${job.kind}')" }
            if (job.due > world.now) world.now = job.due
            registry.job(job.kind).value.run(Ctx(world, registry, job.module, job.cause), job)
        }
    }

    fun choose(option: Int) {
        val scene = world.scenes.firstOrNull() ?: error("No open scene")
        val picked = scene.options.getOrNull(option) ?: error("Scene ${scene.id} has no option $option")
        check(picked.locked == null) { "Option $option of scene ${scene.id} is locked" }
        world.scenes.removeAt(0)
        world.decisions += Decision(scene.id, option)
        val action = registry.action(picked.action)
        val ctx = Ctx(world, registry, action.owner, scene.because.lastOrNull())
        ctx.cause = ctx.record(picked.action, scene.subject, Importance.NOTABLE, picked.args)
        action.value.run(ctx, scene, picked)
    }

    @Suppress("UNCHECKED_CAST")
    fun snapshot(): Snapshot {
        val comps = world.components.entries.sortedBy { it.key }.associate { (id, store) ->
            val serializer = registry.component(id).serializer as KSerializer<Any>
            id to store.entries.associate { (e, v) -> e to JSON.encodeToJsonElement(serializer, v) }
        }
        val rels = world.relations.entries.sortedBy { it.key }.associate { (id, store) ->
            val serializer = registry.relation(id).serializer as KSerializer<Any>
            id to store.entries.associate { (e, v) -> e to JSON.encodeToJsonElement(serializer, v) }
        }
        return Snapshot(
            format = Snapshot.FORMAT,
            packId = pack.id,
            packVersion = pack.version,
            moduleVersions = registry.versions(),
            seed = world.seed,
            tick = world.now,
            protagonist = world.protagonist,
            ending = world.ending,
            nextEntity = world.nextEntity,
            nextScene = world.nextScene,
            nextJob = world.nextJob,
            draws = world.draws.toSortedMap(),
            components = comps,
            relations = rels,
            jobs = world.jobs.toList(),
            scenes = world.scenes.toList(),
            journal = world.journal.toList(),
            decisions = world.decisions.toList(),
        )
    }

    companion object {
        private const val MAX_JOBS = 2_000_000

        fun start(pack: Pack, seed: Long): Sim {
            val registry = Registry.build(pack.modules)
            val world = World(seed)
            pack.populate(Ctx(world, registry, ModuleId(pack.id), null))
            check(world.protagonist != null) { "Pack ${pack.id}: populate must set a protagonist" }
            return Sim(pack, registry, world)
        }

        @Suppress("UNCHECKED_CAST")
        fun restore(pack: Pack, s: Snapshot): Sim {
            require(s.format == Snapshot.FORMAT) { "Unsupported save format ${s.format}" }
            require(s.packId == pack.id) { "Save belongs to pack ${s.packId}, not ${pack.id}" }
            require(s.packVersion == pack.version) { "Save needs migration: pack v${s.packVersion}, current v${pack.version}" }
            val registry = Registry.build(pack.modules)
            val current = registry.versions()
            require(s.moduleVersions == current) { "Save needs migration: modules ${s.moduleVersions} vs $current" }
            val world = World(s.seed)
            world.now = s.tick
            world.protagonist = s.protagonist
            world.ending = s.ending
            world.nextEntity = s.nextEntity
            world.nextScene = s.nextScene
            world.nextJob = s.nextJob
            world.draws.putAll(s.draws)
            for ((id, byEntity) in s.components) {
                val key = registry.componentOrNull(id) ?: error("Save has component '$id' but no loaded module provides it")
                val store = TreeMap<Int, Any>()
                for ((e, element) in byEntity) store[e] = JSON.decodeFromJsonElement(key.serializer as KSerializer<Any>, element)
                world.components[id] = store
            }
            for ((id, byEdge) in s.relations) {
                val key = registry.relationOrNull(id) ?: error("Save has relation '$id' but no loaded module provides it")
                val store = TreeMap<Long, Any>()
                for ((e, element) in byEdge) store[e] = JSON.decodeFromJsonElement(key.serializer as KSerializer<Any>, element)
                world.relations[id] = store
            }
            world.jobs.addAll(s.jobs)
            world.scenes.addAll(s.scenes)
            world.journal.addAll(s.journal)
            world.decisions.addAll(s.decisions)
            return Sim(pack, registry, world)
        }

        /** Same seed plus the same decisions gives the same life. */
        fun replay(pack: Pack, seed: Long, decisions: List<Decision>): Sim {
            val sim = start(pack, seed)

            for (d in decisions) {
                val scene = sim.advance()
                    ?: error("Life ended before decision ${d.scene}")

                check(scene.id == d.scene) {
                    "Replay diverged: expected scene ${d.scene}, got ${scene.id}"
                }

                sim.choose(d.option)
            }

            sim.advance()
            return sim
        }
    }
}
