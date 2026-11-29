package com.znova.sim.core

import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.assertThrows
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull

class SimCoreTest {
    private val chooser = Chooser { scene, _ ->
        val open = scene.options.indices.filter { scene.options[it].locked == null }
        open[scene.id % open.size]
    }

    private fun finish(sim: Sim) {
        while (true) {
            val scene = sim.advance() ?: return
            sim.choose(chooser.choose(scene, sim.view))
        }
    }

    @Test
    fun sameSeedGivesSameLife() {
        val a = Runner.play(TestPack, 7, chooser).snapshot().toJson()
        val b = Runner.play(TestPack, 7, chooser).snapshot().toJson()
        assertEquals(a, b)
    }

    @Test
    fun saveAndLoadDoNotChangeTheLife() {
        val whole = Runner.play(TestPack, 3, chooser)
        val sim = Sim.start(TestPack, 3)
        repeat(2) {
            val scene = checkNotNull(sim.advance())
            sim.choose(chooser.choose(scene, sim.view))
        }
        val restored = Sim.restore(TestPack, Snapshot.fromJson(sim.snapshot().toJson()))
        finish(restored)
        assertEquals(whole.snapshot().toJson(), restored.snapshot().toJson())
    }

    @Test
    fun seedAndDecisionsReplayTheLife() {
        val whole = Runner.play(TestPack, 5, chooser)
        val replayed = Sim.replay(TestPack, 5, whole.decisions)
        assertEquals(whole.snapshot().toJson(), replayed.snapshot().toJson())
    }

    @Test
    fun lifeEndsWithADeclaredReason() {
        val sim = Runner.play(TestPack, 1, chooser)
        assertEquals(TestKeys.DONE.code, assertNotNull(sim.ending).reason)
    }

    @Test
    fun missingDependencyFailsAtStart() {
        val needy = object : SimModule {
            override val id = ModuleId("needy")
            override val dependsOn = setOf(ModuleId("absent"))

            override fun register(builder: ModuleBuilder) = Unit
        }
        assertThrows(RuntimeException::class.java) { Sim.start(packOf(listOf(needy)) {}, 1) }
    }

    @Test
    fun componentOfAnAbsentModuleCannotBeUsed() {
        val pack = packOf(emptyList()) { ctx -> ctx.set(TestKeys.COUNTER, ctx.create(), Counter(0)) }
        assertThrows(RuntimeException::class.java) { Sim.start(pack, 1) }
    }

    @Test
    fun undeclaredEndReasonIsRejected() {
        val silent = object : SimModule {
            override val id = ModuleId("silent")

            override fun register(builder: ModuleBuilder) = Unit
        }
        val pack = packOf(listOf(silent)) { ctx -> ctx.endLife(TestKeys.DONE, ctx.create()) }
        assertThrows(RuntimeException::class.java) { Sim.start(pack, 1) }
    }

    @Test
    fun coreKnowsNoWorldVocabulary() {
        val banned = listOf(
            "znova", "naruto", "chakra", "ryo", "shinobi",
            "wallet", "money", "month", "year", "health",
            "prison", "police",
        )
        val regex = Regex(
            "\\b(${banned.joinToString("|")})s?\\b",
            RegexOption.IGNORE_CASE,
        )

        File("src/main")
            .walkTopDown()
            .filter { it.extension == "kt" }
            .forEach { file ->
                file.readLines()
                    .filterNot {
                        it.startsWith("package") || it.startsWith("import")
                    }
                    .forEachIndexed { i, line ->
                        assertFalse(
                            regex.containsMatchIn(line),
                            "${file.name}:${i + 1} mentions a world concept: $line",
                        )
                    }
            }
    }

    @Test
    fun gradleBoundariesHold() {
        assertFalse(
            File("build.gradle.kts").readText().contains("project(\":"),
        )

        File("..").listFiles()
            .orEmpty()
            .filter { it.name.startsWith("pack-") }
            .forEach { dir ->
                val text = File(dir, "build.gradle.kts").readText()

                assertFalse(
                    text.contains("project(\":pack-") ||
                        text.contains("project(\":sim-cli"),
                    "${dir.name} depends on another pack or on the cli",
                )
            }
    }
}
