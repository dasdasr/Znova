package com.znova.original

import com.znova.engine.content.ContentModule
import com.znova.engine.life.LifeConfig
import com.znova.engine.life.LifeModule
import com.znova.engine.life.SlotBand
import com.znova.engine.life.StopReason
import com.znova.engine.life.TierRates
import com.znova.engine.sim.GompertzMortality
import com.znova.engine.world.GameScenario

object OriginalScenario : GameScenario {
    override val id = "original"
    override val displayName = "Original"
    override val version = 1
    override val schema = OriginalSchema
    override val config = LifeConfig(
        mortality = GompertzMortality(schema.vitalStat),
        defaultStartYears = 1985..1989,
        slotBands = listOf(SlotBand(Int.MAX_VALUE, 3)),
        eventRates = TierRates(major = 0.01, medium = 0.05, minor = 0.08),
        opportunityChance = 0.10,
        intentChance = 0.06,
        stopOn = setOf(StopReason.DECISION_NEEDED, StopReason.MAJOR_EVENT, StopReason.RARE_EXPIRING, StopReason.DEATH),
    )
    override val catalog: List<ContentModule> = listOf(OriginalWorld)
    override val life: List<LifeModule> = listOf(OriginalLife)
}
