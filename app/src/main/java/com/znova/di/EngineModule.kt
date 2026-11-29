package com.znova.di

import com.znova.engine.life.LifeSimEngine
import com.znova.engine.world.ScenarioRegistry
import com.znova.original.OriginalScenario
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object EngineModule {
    @Provides
    @Singleton
    fun provideScenarioRegistry(): ScenarioRegistry = ScenarioRegistry(listOf(OriginalScenario))

    @Provides
    @Singleton
    fun provideEngine(registry: ScenarioRegistry): LifeSimEngine = registry[OriginalScenario.id].engine()
}
