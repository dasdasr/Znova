package com.znova.engine.life

import com.znova.engine.content.isAvailable
import com.znova.engine.core.NpcId
import com.znova.engine.core.Rng
import com.znova.engine.meta.ConcludeResult
import com.znova.engine.meta.LaboratoryView
import com.znova.engine.meta.LifeSetup
import com.znova.engine.meta.LifeSummary
import com.znova.engine.meta.MetaProfile
import com.znova.engine.rules.Bindings
import com.znova.engine.state.Character
import com.znova.engine.state.ChronicleEntry
import com.znova.engine.state.LifeState
import com.znova.engine.state.Npc
import com.znova.engine.state.World
import com.znova.engine.state.WorldDate
import com.znova.engine.state.mapCharacter

/**
 * The monthly life cycle. Pure functions over [LifeState].
 */
class LifeSimEngine(
    val content: LifeContent,
    val config: LifeConfig,
) {
    private val core = LifeCore(content, config)
    private val executor = Executor(core)
    private val viewer = ViewBuilder(core)

    /**
     * Scenario skills and views are absolute levels.
     * Scenario people get ids after the ones the start created.
     */
    fun start(
        setup: LifeSetup,
        meta: MetaProfile = MetaProfile(),
    ): LifeState {
        val scenario =
            setup.scenario?.let {
                content.scenarios[it] ?: error("Unknown scenario: $it")
            }

        val base = birth(setup, meta)
        val rng = Rng(setup.seed, base.rngDraws)
        val range = scenario?.startAgeYears ?: config.defaultStartAgeYears

        val age =
            setup.startAgeYears
                ?: if (range.first == range.last) {
                    range.first
                } else {
                    range.first + rng.nextInt(range.last - range.first + 1)
                }

        require(age >= 0) { "Start age must not be negative" }

        var s =
            base.copy(
                character = base.character.copy(ageMonths = age * MONTHS_PER_YEAR),
                monthly = MonthlyState(limits = config.limits()),
            )

        if (scenario != null) {
            s = applyScenario(s, scenario, age, rng)
        }

        return s.copy(rngDraws = rng.draws)
    }

    private fun birth(
        setup: LifeSetup,
        meta: MetaProfile,
    ): LifeState {
        val pack = content.pack
        val rng = Rng(setup.seed)
        val schema = pack.schema

        val starts =
            pack.places.values.filter {
                it.startable && it.isAvailable(meta.unlocks)
            }

        val start =
            setup.place?.let {
                pack.places[it] ?: error("Unknown start place: ${it.id}")
            } ?: rng.weighted(starts) { it.weight }
            ?: error("No available start places in ContentPack")

        require(start.startable) {
            "Place ${start.id.id} is not startable"
        }

        require(start.isAvailable(meta.unlocks)) {
            "Place ${start.id.id} is locked"
        }

        val names =
            pack.namesOf(start.id)
                ?: error("Place ${start.id.id} has no name pool")

        val skills =
            schema.skills.keys
                .associateWith { 0 }
                .toMutableMap()

        repeat(schema.startSkillPoints) {
            val open =
                schema.skills.keys.filter {
                    skills.getValue(it) < schema.startSkillCap
                }

            check(open.isNotEmpty()) {
                "Not enough skill capacity for startSkillPoints"
            }

            val key = open[rng.nextInt(open.size)]
            skills[key] = skills.getValue(key) + 1
        }

        val views =
            schema.views.keys.associateWith {
                rng.nextInt(schema.viewSpread * 2 + 1) - schema.viewSpread
            }

        val years =
            pack.startYearsOf(start.id)
                ?: config.defaultStartYears

        var state =
            LifeState(
                packId = pack.packId,
                seed = setup.seed,
                character =
                    Character(
                        name = setup.name ?: names.pick(rng),
                        ageMonths = 0,
                        money = 0,
                        stats =
                            schema.stats.values.associate {
                                it.key to it.start
                            },
                        skills = skills,
                        views = views,
                    ),
                world =
                    pack.moveWorld(
                        World(
                            startDate =
                                setup.startDate
                                    ?: WorldDate(
                                        year = years.first + rng.nextInt(years.last - years.first + 1),
                                        month = 1,
                                    ),
                            placeId = start.id,
                        ),
                        start.id,
                    ),
                unlocks = meta.unlocks,
                focus =
                    setup.focus?.takeIf {
                        pack.foci[it]?.isAvailable(meta.unlocks) == true
                    },
                pastLives = meta.archive.takeLast(config.maxPastLives),
            )

        val chosen =
            setup.legacies
                .mapNotNull { pack.legacies[it] }
                .filter { it.isAvailable(meta.unlocks) }
                .distinct()
                .take(config.legacySlots)

        state = state.copy(
            legacies = chosen.map { it.id }.toSet(),
        )

        val placeEffects =
            pack.pathOf(start.id)
                .reversed()
                .flatMap { it.onStart }

        state =
            core.apply(
                state,
                chosen.flatMap { it.onStart } + placeEffects,
                rng,
                Bindings.EMPTY,
            )

        val requestedOrigin =
            setup.origin
                ?.let { pack.origins[it] }
                ?.takeIf { it.isAvailable(meta.unlocks) }

        val origin =
            requestedOrigin ?: run {
                val candidates =
                    pack.origins.values.filter { origin ->
                        origin.isAvailable(meta.unlocks) &&
                            origin.conditions.all { it.test(state) }
                    }

                rng.weighted(candidates) { it.weight }
            }

        if (origin != null) {
            state = state.copy(origin = origin.id)
            state =
                core.apply(
                    state,
                    origin.effects,
                    rng,
                    Bindings.EMPTY,
                )
        }

        return state.copy(rngDraws = rng.draws)
    }

    private fun applyScenario(
        state: LifeState,
        sc: LifeScenario,
        age: Int,
        rng: Rng,
    ): LifeState {
        val schema = content.pack.schema

        var s =
            state.mapCharacter { c ->
                c.copy(
                    skills = c.skills + sc.skills.mapValues { (k, v) -> schema.clampSkill(k, v) },
                    views = c.views + sc.views.mapValues { (k, v) -> schema.clampView(k, v) },
                    tags = c.tags + sc.tags,
                    flags = c.flags + sc.flags.associateWith { 0 },
                    money = sc.money ?: c.money,
                )
            }

        for (p in sc.people) {
            val name =
                p.name
                    ?: content.pack.namesOf(s.world.placeId)?.pick(rng)
                    ?: "Stranger"

            val npc = Npc(
                NpcId("npc-${s.npcs.size + 1}"),
                name,
                p.role,
                p.attitude,
                p.tags,
            )

            s = s.copy(npcs = s.npcs + npc)

            for (mem in p.memories) {
                s = s.remember(
                    MemoryEntry(
                        npc.id,
                        mem.type,
                        -mem.monthsAgo,
                        "scenario",
                        mem.weight,
                    ),
                )
            }
        }

        val past =
            sc.past.map {
                ChronicleEntry(
                    -(age - it.ageYears) * MONTHS_PER_YEAR,
                    it.ageYears,
                    it.tier,
                    it.text,
                )
            }

        s = s.copy(chronicle = s.chronicle + past)

        return core.apply(s, sc.effects, rng, Bindings.EMPTY)
    }

    /** Exactly one month, or nothing if a decision is pending or the life has ended. */
    fun tick(state: LifeState): TickResult =
        MonthRunner(core, state).run()

    fun execute(
        state: LifeState,
        command: PlayerCommand,
    ): CommandResult =
        executor.execute(state, command)

    fun view(state: LifeState): LifeView =
        viewer.build(state)

    fun summarize(state: LifeState): LifeSummary {
        val ending = checkNotNull(state.ending) { "Life has not ended" }

        val title =
            content.pack.titles
                .firstOrNull { t -> t.conditions.all { it.test(state) } }
                ?.text
                ?: config.defaultTitle

        val byImportance =
            compareBy<ChronicleEntry> { it.tier.ordinal }
                .thenBy { it.month }

        val highlights =
            state.chronicle
                .sortedWith(byImportance)
                .take(config.highlightsInSummary)
                .sortedBy { it.month }

        return LifeSummary(
            name = state.character.name,
            packId = state.packId,
            placeId = state.world.placeId,
            title = title,
            ageYears = ending.ageMonths / MONTHS_PER_YEAR,
            cause = ending.cause,
            highlights = highlights,
            tags = state.character.tags.keys,
            seed = state.seed,
            flags = state.character.flags.keys,
            counters = state.character.counters,
        )
    }

    fun conclude(
        meta: MetaProfile,
        state: LifeState,
    ): ConcludeResult {
        val summary = summarize(state)

        val earned =
            content.pack.achievements.values.filter {
                it.id !in meta.achievements && it.condition.test(state)
            }

        val newUnlockIds =
            earned.flatMap { it.unlocks }.toSet() - meta.unlocks

        val earnedIds = earned.map { it.id }.toSet()

        val gaps =
            content.pack.achievements.values
                .filter {
                    it.hidden &&
                        it.id !in meta.achievements &&
                        it.id !in earnedIds &&
                        it.hintWhen?.test(state) == true
                }
                .mapNotNull { it.hint }

        val updated =
            meta.copy(
                unlocks = meta.unlocks + newUnlockIds,
                achievements = meta.achievements + earnedIds,
                archive = meta.archive + summary,
            )

        return ConcludeResult(
            updated,
            summary,
            earned,
            newUnlockIds.mapNotNull { content.pack.unlocks[it] },
            gaps,
        )
    }

    fun laboratory(meta: MetaProfile): LaboratoryView =
        LaboratoryView(
            places =
                content.pack.places.values.filter {
                    it.startable && it.isAvailable(meta.unlocks)
                },
            origins =
                content.pack.origins.values.filter {
                    it.isAvailable(meta.unlocks)
                },
            legacies =
                content.pack.legacies.values.filter {
                    it.isAvailable(meta.unlocks)
                },
            foci =
                content.pack.foci.values.filter {
                    it.isAvailable(meta.unlocks)
                },
            legacySlots = config.legacySlots,
            openGoals =
                content.pack.achievements.values.filter {
                    !it.hidden && it.id !in meta.achievements
                },
            archive = meta.archive,
        )

    fun validate(): List<String> =
        LifeValidator(content).run()

    private companion object {
        const val MONTHS_PER_YEAR = 12
    }
}
