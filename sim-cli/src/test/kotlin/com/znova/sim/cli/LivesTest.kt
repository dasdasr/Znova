package com.znova.sim.cli

import com.znova.sim.core.Bots
import com.znova.sim.core.Runner
import com.znova.sim.core.Pack
import com.znova.sim.pack.naruto.NarutoPack
import com.znova.sim.pack.znova.ZnovaPack
import kotlin.test.DefaultAsserter.assertNotNull
import kotlin.test.Test

class LivesTest {
    @Test
    fun hundredsOfLivesFinishInBothWorlds() {
        for (pack in listOf<Pack>(ZnovaPack, NarutoPack)) {
            for (seed in 1L..300L) {
                val sim = Runner.play(pack, seed, Bots.random(seed))
                assertNotNull("${pack.id} seed $seed", sim.ending)
            }
        }
    }
}
