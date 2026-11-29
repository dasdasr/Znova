package com.znova.story_cli

import com.znova.story.Game
import kotlin.random.Random

/** `sim play [seed]` — play by hand. `sim read seed` — read one random life. `sim stats n` — variety report. */
fun main(args: Array<String>) {
    when (args.getOrNull(0) ?: "play") {
        "play" -> play(args.getOrNull(1)?.toLong() ?: System.currentTimeMillis(), true)
        "read" -> play(args.getOrNull(1)?.toLong() ?: 1L, false)
        else -> stats(args.getOrNull(1)?.toInt() ?: 2000)
    }
}

private fun play(seed: Long, manual: Boolean) {
    val g = Game(seed)
    val bot = Random(seed * 31)
    var shown = 0
    fun flush() { while (shown < g.life.log.size) g.life.log[shown++].let { println("${1958 + it.month / 12}  ${it.text}") } }
    while (true) {
        val s = g.next()
        flush()
        if (s == null) { println("\n--- WHO THEY WERE ---"); g.portrait().forEach { println(it) }; break }
        println("\n=== ${s.title}  (age ${g.life.age}, ${g.life.money} Zn, ${g.life.job?.title ?: "no job"})")
        println(s.text)
        s.because.forEach { println("   why: $it") }
        s.options.forEachIndexed { i, o -> println("  [${i + 1}] ${o.label}  — ${o.note}") }
        val i = if (manual) {
            var n: Int?
            do { print("> "); n = (readlnOrNull() ?: return).toIntOrNull() } while (n == null || n - 1 !in s.options.indices)
            n - 1
        } else bot.nextInt(s.options.size).also { println("  -> ${it + 1}") }
        g.choose(i)
        flush()
    }
}

private fun stats(n: Int) {
    val scenes = HashMap<String, Int>()
    val outcomes = HashMap<String, Int>()
    var total = 0
    var repeats = 0
    val opening = HashSet<String>()
    repeat(n) { seed ->
        val g = Game(seed.toLong())
        val bot = Random(seed * 31L)
        val texts = HashSet<String>()
        val first = StringBuilder()
        var count = 0
        val flags = HashSet<String>()
        while (true) {
            val s = g.next() ?: break
            check(s.options.size in 2..5) { "${s.key}: ${s.options.size} options, seed $seed" }
            check(++count < 600) { "endless life, seed $seed" }
            total++
            scenes.merge(s.key.substringBefore(':').let { if (it == "need") s.key else it }, 1, Int::plus)
            if (!texts.add(s.text)) repeats++
            if (count <= 6) first.append(s.key).append('|')
            g.choose(bot.nextInt(s.options.size))
            val l = g.life
            if (l.circle) flags += "joined underground"
            if (l.informer) flags += "informer"
            if (l.foreignContact) flags += "worked for foreign intelligence"
            if (l.prisonUntil > 0) flags += "prison"
            if (l.job?.id == "secretary") flags += "district secretary"
            if (l.job?.id == "chairman") flags += "ruled the region"
            if (l.facts.any { it.text.contains("bombing") }) flags += "bombing"
        }
        val end = g.life.ending ?: error("no ending, seed $seed")
        flags += when { end.startsWith("Shot") -> "executed"; end.startsWith("Killed") -> "political killing"; end.contains("stairwell") -> "killed in revenge"; else -> "natural death" }
        if (flags == setOf("natural death")) flags += "quiet ordinary life"
        flags.forEach { outcomes.merge(it, 1, Int::plus) }
        opening += first.toString()
    }
    println("lives: $n, scenes per life: ${total / n}, exact same scene text twice in a life: ${"%.1f".format(100.0 * repeats / total)}%")
    println("unique first-six-scene sequences: ${opening.size} of $n")
    println("\noutcomes (% of lives, random choices):")
    outcomes.entries.sortedByDescending { it.value }.forEach { println("  %-34s %.1f".format(it.key, 100.0 * it.value / n)) }
    println("\nscene share:")
    scenes.entries.sortedByDescending { it.value }.forEach { println("  %-18s %.1f".format(it.key, 100.0 * it.value / total)) }
}
