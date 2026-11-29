package com.znova.sim.core

/**
 * The only way to change the world. Handlers receive one. Reading is inherited from [WorldView].
 * [cause] is the journal entry this piece of work stems from; new entries and jobs inherit it by default.
 */
class Ctx internal constructor(
    private val world: World,
    private val registry: Registry,
    val module: ModuleId,
    cause: JournalId?,
) : WorldView by world {
    var cause: JournalId? = cause
        internal set

    fun create(): EntityId = EntityId(world.nextEntity++)

    fun setProtagonist(entity: EntityId) {
        require(entity.raw in 1 until world.nextEntity) { "Unknown entity ${entity.raw}" }
        world.protagonist = entity
    }

    fun <T : Any> set(key: ComponentKey<T>, entity: EntityId, value: T) {
        check(registry.hasComponent(key.id)) { "Component '${key.id}' is not registered: is its module part of this pack?" }
        world.put(key, entity, value)
    }

    fun <T : Any> update(key: ComponentKey<T>, entity: EntityId, change: (T) -> T) =
        set(key, entity, change(getValue(key, entity)))

    fun remove(key: ComponentKey<*>, entity: EntityId) {
        check(registry.hasComponent(key.id)) { "Component '${key.id}' is not registered" }
        world.remove(key, entity)
    }

    fun <T : Any> link(key: RelationKey<T>, from: EntityId, to: EntityId, payload: T) {
        check(registry.hasRelation(key.id)) { "Relation '${key.id}' is not registered: is its module part of this pack?" }
        world.link(key, from, to, payload)
    }

    fun unlink(key: RelationKey<*>, from: EntityId, to: EntityId) {
        check(registry.hasRelation(key.id)) { "Relation '${key.id}' is not registered" }
        world.unlink(key, from, to)
    }

    fun record(
        kind: String,
        subject: EntityId? = null,
        importance: Importance = Importance.MINOR,
        args: Map<String, Arg> = emptyMap(),
        cause: JournalId? = this.cause,
    ): JournalId {
        val id = JournalId(world.journal.size + 1)
        world.journal += JournalEntry(id, world.now, module, kind, subject, importance, args, cause)
        return id
    }

    fun schedule(
        kind: String,
        delay: Long,
        subject: EntityId? = null,
        args: Map<String, Arg> = emptyMap(),
        cause: JournalId? = this.cause,
    ) {
        require(delay >= 0) { "Delay must not be negative" }
        val owner = registry.job(kind).owner
        world.jobs += Job(world.nextJob++, world.now + delay, owner, kind, subject, args, cause)
    }

    /** Opens a decision. It is shown as soon as the current job ends. */
    fun offer(
        kind: String,
        subject: EntityId?,
        text: Text,
        because: List<JournalId>,
        options: List<Option>,
    ): Int {
        check(options.any { it.locked == null }) { "Scene '$kind' has no open option: the player would be stuck" }
        options.forEach { check(registry.hasAction(it.action)) { "Scene '$kind': unknown action '${it.action}'" } }
        val id = world.nextScene++
        world.scenes += Scene(id, kind, subject, text, because, options)
        return id
    }

    fun rng(stream: String): Rng = Rng(world.seed, stream, world.draws)

    fun roll(stream: String, odds: Odds): Boolean = rng(stream).nextInt(100) < odds.percent

    fun endLife(reason: EndReason, subject: EntityId, cause: JournalId? = this.cause) {
        check(registry.hasEndReason(reason.code)) { "End reason '${reason.code}' is not declared by any module" }
        if (world.ending != null) return
        val entry = record(reason.code, subject, Importance.MAJOR, emptyMap(), cause)
        world.ending = Ending(world.now, reason.code, subject, entry)
    }
}
