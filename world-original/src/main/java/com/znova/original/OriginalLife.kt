package com.znova.original

import com.znova.engine.life.LifeContentBuilder
import com.znova.engine.life.LifeModule
import com.znova.original.life.BasicsModule
import com.znova.original.life.HousingModule
import com.znova.original.life.WorkModule

object OriginalLife : LifeModule {
    override fun register(builder: LifeContentBuilder) {
        listOf(BasicsModule, HousingModule, WorkModule).forEach(builder::install)
    }
}
