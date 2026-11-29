package com.znova.engine.sim

import com.znova.engine.core.StatKey
import com.znova.engine.state.LifeState
import kotlin.math.exp
import kotlin.math.pow

fun interface MortalityModel {
    fun deathChance(state: LifeState, months: Int): Double
}

class GompertzMortality(
    private val vital: StatKey,
) : MortalityModel {
    override fun deathChance(
        state: LifeState,
        months: Int,
    ): Double {
        val years = state.character.ageMonths / 12.0
        val body = state.character.stat(vital)
        val bodyFactor = (2.0 - body / 50.0).coerceIn(0.4, 3.0)
        val perYear = (0.00005 * exp(0.1 * years) * bodyFactor).coerceIn(0.0, 0.95)
        return 1.0 - (1.0 - perYear).pow(months / 12.0)
    }
}
