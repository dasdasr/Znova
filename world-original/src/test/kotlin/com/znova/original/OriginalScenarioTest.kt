package com.znova.original

import com.znova.engine.meta.LifeSetup
import kotlin.test.Test
import kotlin.test.assertEquals

class OriginalScenarioTest {
    private val engine = OriginalScenario.engine()

    @Test
    fun `validate is empty`() = assertEquals(emptyList(), engine.validate())

    @Test
    fun `start and one tick are deterministic`() {
        val setup = LifeSetup(
            seed = 42,
            scenario = Scn.YOUNG_ADULT
        )

        val a = engine.tick(engine.start(setup)).state
        val b = engine.tick(engine.start(setup)).state

        assertEquals(a, b)
    }
}
