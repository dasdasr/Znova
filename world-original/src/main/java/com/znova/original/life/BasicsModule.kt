package com.znova.original.life

import com.znova.engine.life.InteractKind
import com.znova.engine.life.InteractionDef
import com.znova.engine.life.LifeContentBuilder
import com.znova.engine.life.LifeModule
import com.znova.engine.life.LifeRoles
import com.znova.engine.life.LifeScenario
import com.znova.engine.life.ChangeAttitudeOf
import com.znova.engine.life.LeaveRule
import com.znova.engine.life.ScenarioPerson
import com.znova.engine.rules.AddMoney
import com.znova.engine.rules.AgeBetween
import com.znova.engine.rules.Chance
import com.znova.engine.rules.ChangeStat
import com.znova.engine.rules.MoneyBetween
import com.znova.engine.rules.When
import com.znova.original.Act
import com.znova.original.Flag
import com.znova.original.Role
import com.znova.original.Scn
import com.znova.original.Skills
import com.znova.original.Stats
import com.znova.original.activity
import com.znova.original.grow

// Chain: SELF_STUDY / TRAIN raise skills -> open checks for jobs (WorkModule).
//        Monthly upkeep -> broke -> spirit loss -> pressure to take any job.
object BasicsModule : LifeModule {
    override fun register(builder: LifeContentBuilder) {
        builder.activity(
            activity(
                Act.TRAIN, "Hit the gym", "body", 6,
                initiative = true,
                conditions = listOf(AgeBetween(10, 80)),
                monthlyCost = 15,
                onMonth = listOf(Chance(0.25, ChangeStat(Stats.BODY, 1)), grow(Skills.PHYSICALITY, 0.08)),
                onSuccess = listOf(ChangeStat(Stats.BODY, 2)),
                leave = LeaveRule(keepPercent = 50, restartCooldownMonths = 3),
                text = "You are visibly stronger. Nobody noticed but the mirror.",
            ),
        )
        builder.activity(
            activity(
                Act.SELF_STUDY, "Read at the library", "study", 6,
                initiative = true,
                conditions = listOf(AgeBetween(8, 90)),
                onMonth = listOf(grow(Skills.INTELLECT, 0.08), Chance(0.1, ChangeStat(Stats.SPIRIT, 1))),
                onSuccess = listOf(grow(Skills.INTELLECT, 0.4)),
            ),
        )
        builder.activity(
            activity(
                Act.REST, "Do nothing, on purpose", "body", 2,
                initiative = true,
                conditions = listOf(AgeBetween(6, 100)),
                onMonth = listOf(ChangeStat(Stats.BODY, 2), ChangeStat(Stats.SPIRIT, 3)),
            ),
        )

        // Rent and food. Upkeep must be registered here, not in the catalog.
        builder.upkeep(When(AgeBetween(16), AddMoney(-20)))
        builder.upkeep(When(MoneyBetween(max = -1), ChangeStat(Stats.SPIRIT, -1)))

        for (role in listOf(Role.FRIEND, Role.COLLEAGUE)) {
            builder.interaction(
                InteractionDef(
                    kind = InteractKind.TALK,
                    npcRole = role,
                    effects = listOf(ChangeAttitudeOf(LifeRoles.TARGET, 1)),
                    remember = "talked",
                    resultText = "You talk with {npc.target}. Nothing happens, which is the point.",
                ),
            )
        }

        builder.scenario(
            LifeScenario(
                id = Scn.YOUNG_ADULT,
                startAgeYears = 18..24,
                skills = mapOf(Skills.INTELLECT to 2, Skills.RAPPORT to 2, Skills.PHYSICALITY to 1),
                money = 250,
                flags = setOf(Flag.HOME_PARENTS, Flag.REGISTERED),
                people = listOf(
                    ScenarioPerson(Role.FRIEND, attitude = 3),
                    ScenarioPerson(Role.PARENT, attitude = 2),
                ),
            )
        )
    }
}
