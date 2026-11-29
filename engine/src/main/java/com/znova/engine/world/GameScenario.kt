package com.znova.engine.world

import com.znova.engine.content.ContentBuilder
import com.znova.engine.content.ContentModule
import com.znova.engine.life.LifeConfig
import com.znova.engine.life.LifeContent
import com.znova.engine.life.LifeContentBuilder
import com.znova.engine.life.LifeModule
import com.znova.engine.life.LifeSimEngine

interface GameScenario {
    val id: String
    val displayName: String
    val version: Int
    val schema: WorldSchema
    val config: LifeConfig
    val catalog: List<ContentModule>
    val life: List<LifeModule>

    fun content(): LifeContent {
        val pack = ContentBuilder(id, schema).also { b -> catalog.forEach(b::install) }.build()
        return LifeContentBuilder(pack).also { b -> life.forEach(b::install) }.build()
    }

    fun engine() = LifeSimEngine(content(), config)
}

class ScenarioRegistry(scenarios: List<GameScenario>) {
    private val byId = scenarios.associateBy { it.id }

    init {
        require(byId.size == scenarios.size) { "Duplicate scenario ids" }
    }

    val all: List<GameScenario> get() = byId.values.toList()
    operator fun get(id: String) = byId[id] ?: error("Unknown scenario $id")
}
