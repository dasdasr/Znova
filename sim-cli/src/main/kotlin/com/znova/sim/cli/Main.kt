package com.znova.sim.cli

import com.znova.sim.core.Bots
import com.znova.sim.core.Chooser
import com.znova.sim.core.EntityId
import com.znova.sim.core.Importance
import com.znova.sim.core.Odds
import com.znova.sim.core.Pack
import com.znova.sim.core.Scene
import com.znova.sim.core.Sim
import com.znova.sim.core.Snapshot
import com.znova.sim.core.Text
import com.znova.sim.core.chain
import com.znova.sim.pack.naruto.NarutoPack
import com.znova.sim.pack.znova.ZnovaPack
import java.io.File
import java.util.TreeMap

private val packs: Map<String, Pack> = mapOf("znova" to ZnovaPack, "naruto" to NarutoPack)

private const val USAGE = """
sim play <pack> [seed]            play by hand ('s' saves to save.json, 'q' quits)
sim load <pack> <file>            continue a saved life by hand
sim read <pack> [seed] [bot]      watch one life played by a bot, with causes
sim stats <pack> [lives] [bot]    run many lives and report
packs: znova, naruto. bots: random (default), first, or any option tag (risky, kind, safe, greedy, ambitious)
"""

fun main(args: Array<String>) {
    val command = args.getOrNull(0)
    val pack = packs[args.getOrNull(1)]
    if (command == null || pack == null) {
        println(USAGE)
        return
    }
    when (command) {
        "play" -> {
            val seed = args.getOrNull(2)?.toLongOrNull() ?: System.currentTimeMillis()
            loop(Sim.start(pack, seed), manual = true, chooser = null)
        }
        "load" -> {
            val file = args.getOrNull(2) ?: return println(USAGE)
            loop(Sim.restore(pack, Snapshot.fromJson(File(file).readText())), manual = true, chooser = null)
        }
        "read" -> {
            val seed = args.getOrNull(2)?.toLongOrNull() ?: 1L
            loop(Sim.start(pack, seed), manual = false, chooser = botFor(args.getOrNull(3), seed))
        }
        "stats" -> stats(pack, args.getOrNull(2)?.toIntOrNull() ?: 1000, args.getOrNull(3))
        else -> println(USAGE)
    }
}

private fun botFor(name: String?, seed: Long): Chooser =
    when (name) {
        null, "random" -> Bots.random(seed)
        "first" -> Bots.first
        else -> Bots.preferring(seed, name)
    }

private class Printer(private val pack: Pack, private val sim: Sim) {
    private var shown = 0

    fun text(t: Text): String = pack.texts.render(t, sim.view)

    fun journal() {
        val entries = sim.view.journal
        while (shown < entries.size) {
            val e = entries[shown++]
            if (e.importance >= Importance.NOTABLE) {
                println("  ${pack.calendar.label(e.tick)}  ${pack.texts.entry(e, sim.view)}")
            }
        }
    }

    private fun odds(o: Odds): String =
        " ${o.percent}% = " + o.parts.joinToString(", ") { "${text(it.label)} ${if (it.delta >= 0) "+" else ""}${it.delta}" }

    fun scene(s: Scene) {
        println("\n${pack.calendar.label(sim.view.now)}  ${text(s.text)}")
        s.because.forEach { id ->
            println("   why: " + sim.view.chain(id, 4).joinToString(" <- ") { pack.texts.entry(it, sim.view) })
        }
        s.options.forEachIndexed { i, o ->
            val lock = o.locked
            println(
                if (lock != null) {
                    "  [x] ${text(o.label)}  (locked: ${text(lock)})"
                } else {
                    "  [${i + 1}] ${text(o.label)}${o.odds?.let { odds(it) } ?: ""}"
                },
            )
        }
    }

    fun ending() {
        val end = sim.ending ?: return
        println("\n--- ${pack.calendar.label(end.tick)}: ${pack.texts.entry(sim.view.entry(end.entry), sim.view)}")
    }
}

private fun ask(scene: Scene, sim: Sim): Int? {
    while (true) {
        print("> ")
        val line = readlnOrNull()?.trim() ?: return null
        if (line == "q") return null
        if (line == "s") {
            File("save.json").writeText(sim.snapshot().toJson())
            println("saved to save.json")
            continue
        }
        val n = line.toIntOrNull()?.minus(1)
        if (n != null && n in scene.options.indices && scene.options[n].locked == null) return n
        println("choose an open option, s to save, q to quit")
    }
}

private fun loop(sim: Sim, manual: Boolean, chooser: Chooser?) {
    val printer = Printer(sim.pack, sim)
    printer.journal()
    while (true) {
        val scene = sim.advance()
        printer.journal()
        if (scene == null) {
            printer.ending()
            return
        }
        printer.scene(scene)
        val pick = if (manual) {
            ask(scene, sim) ?: return
        } else {
            checkNotNull(chooser).choose(scene, sim.view).also { println("  -> ${it + 1}") }
        }
        sim.choose(pick)
    }
}

private fun stats(pack: Pack, lives: Int, botName: String?) {
    val endings = TreeMap<String, Int>()
    val kinds = TreeMap<String, Int>()
    var scenes = 0L
    var sameSituation = 0L
    var failures = 0
    for (seed in 1..lives) {
        try {
            val sim = Sim.start(pack, seed.toLong())
            val bot = botFor(botName, seed.toLong())
            val seen = HashSet<Pair<String, EntityId?>>()
            var count = 0
            while (true) {
                val scene = sim.advance() ?: break
                check(++count <= 5_000) { "more than 5000 scenes in one life" }
                scenes++
                kinds.merge(scene.kind, 1, Int::plus)
                if (!seen.add(scene.kind to scene.subject)) sameSituation++
                sim.choose(bot.choose(scene, sim.view))
            }
            endings.merge(checkNotNull(sim.ending) { "no ending" }.reason, 1, Int::plus)
        } catch (e: Exception) {
            failures++
            if (failures <= 3) println("seed $seed failed: ${e.message}")
        }
    }
    val finished = lives - failures
    println("pack ${pack.id}: $lives lives, $failures failed, ${if (finished > 0) scenes / finished else 0} scenes per life")
    println("same situation with the same person twice: ${"%.1f".format(100.0 * sameSituation / maxOf(scenes, 1))}% of scenes")
    println("\nendings (at death, explicit reasons):")
    endings.forEach { (reason, n) -> println("  %-28s %.1f%%".format(reason, 100.0 * n / maxOf(finished, 1))) }
    println("\nscene share:")
    kinds.entries.sortedByDescending { it.value }.forEach { println("  %-24s %.1f%%".format(it.key, 100.0 * it.value / maxOf(scenes, 1))) }
}
