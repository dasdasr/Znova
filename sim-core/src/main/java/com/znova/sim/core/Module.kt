package com.znova.sim.core

import kotlinx.serialization.Serializable

fun interface JobHandler {
    fun run(ctx: Ctx, job: Job)
}

fun interface ActionHandler {
    fun run(ctx: Ctx, scene: Scene, option: Option)
}

/** A self-contained mechanic. Dependencies are explicit; a pack without a module never loads it. */
interface SimModule {
    val id: ModuleId
    val version: Int get() = 1
    val dependsOn: Set<ModuleId> get() = emptySet()

    fun register(builder: ModuleBuilder)
}

internal data class Owned<T>(val owner: ModuleId, val value: T)

internal class Draft {
    val components = LinkedHashMap<String, ComponentKey<*>>()
    val relations = LinkedHashMap<String, RelationKey<*>>()
    val jobs = LinkedHashMap<String, Owned<JobHandler>>()
    val actions = LinkedHashMap<String, Owned<ActionHandler>>()
    val endReasons = LinkedHashMap<String, ModuleId>()
}

class ModuleBuilder internal constructor(private val owner: ModuleId, private val draft: Draft) {
    fun component(key: ComponentKey<*>) {
        check(draft.components.put(key.id, key) == null) { "Duplicate component '${key.id}' (module ${owner.id})" }
    }

    fun relation(key: RelationKey<*>) {
        check(draft.relations.put(key.id, key) == null) { "Duplicate relation '${key.id}' (module ${owner.id})" }
    }

    fun job(kind: String, handler: JobHandler) {
        check(draft.jobs.put(kind, Owned(owner, handler)) == null) { "Duplicate job '$kind' (module ${owner.id})" }
    }

    fun action(id: String, handler: ActionHandler) {
        check(draft.actions.put(id, Owned(owner, handler)) == null) { "Duplicate action '$id' (module ${owner.id})" }
    }

    fun endReason(reason: EndReason) {
        check(draft.endReasons.put(reason.code, owner) == null) { "Duplicate end reason '${reason.code}'" }
    }
}

@Serializable
data class Named(val text: String)

object Core {
    val NAMED = componentKey<Named>("core.named")
}

internal object CoreModule : SimModule {
    override val id = ModuleId("core")

    override fun register(builder: ModuleBuilder) {
        builder.component(Core.NAMED)
    }
}

/** What a pack's set of modules registered. Built once per run; modules are ordered by dependencies. */
internal class Registry private constructor(val modules: List<SimModule>, private val draft: Draft) {
    fun componentOrNull(id: String): ComponentKey<*>? = draft.components[id]

    fun component(id: String): ComponentKey<*> = draft.components[id] ?: error("Unknown component '$id'")

    fun relationOrNull(id: String): RelationKey<*>? = draft.relations[id]

    fun relation(id: String): RelationKey<*> = draft.relations[id] ?: error("Unknown relation '$id'")

    fun hasComponent(id: String): Boolean = id in draft.components

    fun hasRelation(id: String): Boolean = id in draft.relations

    fun hasAction(id: String): Boolean = id in draft.actions

    fun hasEndReason(code: String): Boolean = code in draft.endReasons

    fun job(kind: String): Owned<JobHandler> = draft.jobs[kind] ?: error("Unknown job '$kind'")

    fun action(id: String): Owned<ActionHandler> = draft.actions[id] ?: error("Unknown action '$id'")

    fun versions(): Map<String, Int> = modules.associate { it.id.id to it.version }

    companion object {
        fun build(packModules: List<SimModule>): Registry {
            val ordered = order(listOf(CoreModule) + packModules)
            val draft = Draft()
            ordered.forEach { it.register(ModuleBuilder(it.id, draft)) }
            return Registry(ordered, draft)
        }

        private fun order(all: List<SimModule>): List<SimModule> {
            val byId = LinkedHashMap<ModuleId, SimModule>()
            for (m in all) require(byId.put(m.id, m) == null) { "Duplicate module ${m.id.id}" }
            for (m in all) {
                for (d in m.dependsOn) {
                    require(d in byId) { "Module ${m.id.id} requires ${d.id}, which this pack does not include" }
                }
            }
            val result = ArrayList<SimModule>()
            val state = HashMap<ModuleId, Int>()

            fun visit(m: SimModule) {
                when (state[m.id]) {
                    2 -> return
                    1 -> error("Module dependency cycle at ${m.id.id}")
                }
                state[m.id] = 1
                m.dependsOn.forEach { visit(byId.getValue(it)) }
                state[m.id] = 2
                result += m
            }
            all.forEach { visit(it) }
            return result
        }
    }
}
