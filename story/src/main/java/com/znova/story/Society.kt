package com.znova.story

/** Nobody waits for the player. People talk, report, forget, fall and rise using what they know. */
internal class Society(private val g: Game) {
    fun tick() {
        val l = g.life
        for (f in l.facts.filter { !it.filed && !it.spent && it.heat > 0 }) {
            val knower = f.knowers.map { g.person(it) }.filter { it.free(l.month) }.randomOrNull(l.rng) ?: continue
            val r = l.rng.nextDouble()
            when {
                knower.kind == Kind.OFFICER || (r < 0.012 && knower.liking < 0 && knower.loyalty >= 5) -> {
                    f.filed = true
                    if (knower.liking >= 0 || g.life.rng.nextDouble() < 0.3) g.note("You notice the same grey coat at two different tram stops.")
                }
                r < 0.004 * l.repression && knower.courage <= 2 -> f.filed = true
                r in 0.10..0.13 -> g.present().filter { it.id !in f.knowers }.randomOrNull(l.rng)?.let { f.knowers.add(it.id) }
                r in 0.20..0.212 && knower.greed >= 7 && knower.liking < 3 && g.ready("blackmail", 30) -> g.push { g.turns.blackmail(knower, f) }
            }
            // Old small things go cold.
            if (l.month - f.month > 60 && f.heat < 4) f.spent = true
        }
        if (l.rng.nextDouble() < 0.03) neighbourhoodEvent()
    }

    private fun neighbourhoodEvent() {
        val l = g.life
        val p = g.present().randomOrNull(l.rng) ?: return
        when (l.rng.nextInt(5)) {
            0 -> if (p.loyalty >= 6 && p.kind == Kind.FRIEND) {
                p.kind = Kind.OFFICER; p.work = "Service lieutenant, newly appointed"
                g.note("${p.name}, your old friend, now wears the Service uniform. They know what they know.", true)
            }
            1 -> if (p.courage >= 7 && p.loyalty <= 3 && p.kind != Kind.KIN) {
                p.kind = Kind.DISSIDENT; p.work = "dismissed for 'views'"
                g.note("${p.name} is dismissed for saying the wrong thing at a meeting.")
            }
            2 -> if (l.repression >= 6 && p.loyalty <= 4) {
                p.jailedUntil = l.month + 12 + l.rng.nextInt(36)
                g.note("They came for ${p.name} at five in the morning.", true)
            }
            3 -> if (p.loyalty >= 5 && p.kind == Kind.NEIGHBOUR) {
                p.kind = Kind.OFFICIAL; p.work = "housing committee chair"
                g.note("${p.name} from your building now chairs the housing committee.")
            }
            else -> if (p.kind == Kind.KIN && l.age > 40 && l.rng.nextDouble() < 0.4) {
                p.alive = false; l.strain += 25
                g.note("${p.name} dies. You find your childhood drawings in their coat drawer.", true)
            }
        }
    }
}
