package com.znova.sim.core

fun interface Chooser {
    fun choose(scene: Scene, view: WorldView): Int
}

/** Bots know nothing about any world. They steer only by option tags that packs choose to set. */
object Bots {
    private fun open(scene: Scene): List<Int> = scene.options.indices.filter { scene.options[it].locked == null }

    val first = Chooser { scene, _ -> open(scene).first() }

    fun random(seed: Long): Chooser {
        val rng = Rng.detached(seed, "bot.random")
        return Chooser { scene, _ -> rng.pick(open(scene)) }
    }

    fun preferring(seed: Long, vararg tags: String): Chooser {
        val rng = Rng.detached(seed, "bot.preferring")
        return Chooser { scene, _ ->
            val all = open(scene)
            val liked = all.filter { i -> scene.options[i].tags.any { it in tags } }
            rng.pick(liked.ifEmpty { all })
        }
    }
}

object Runner {
    fun play(pack: Pack, seed: Long, chooser: Chooser, maxScenes: Int = 5_000): Sim {
        val sim = Sim.start(pack, seed)
        var count = 0
        while (true) {
            val scene = sim.advance() ?: return sim
            check(++count <= maxScenes) { "Life exceeded $maxScenes scenes (pack ${pack.id}, seed $seed)" }
            sim.choose(chooser.choose(scene, sim.view))
        }
    }
}
