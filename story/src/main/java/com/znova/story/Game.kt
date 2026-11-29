package com.znova.story

/**
 * Time runs by itself until something needs you. There is no activity menu and no confirm step:
 * [next] returns a scene, [choose] resolves it at once.
 */
class Game(seed: Long) {
    val life = Life(seed)
    var scene: Scene? = null
        private set
    private val queue = ArrayDeque<() -> Scene?>()
    private val lastSeen = HashMap<String, Int>()
    private val timesSeen = HashMap<String, Int>()
    private var quietUntil = 0
    val needs = Needs(this)
    val turns = Turns(this)
    private val society = Society(this)

    init { Birth.populate(this) }

    fun next(): Scene? {
        scene?.let { return it }
        var guard = 0
        while (life.ending == null && guard++ < 600) {
            while (queue.isNotEmpty()) {
                val s = queue.removeFirst().invoke() ?: continue
                lastSeen[s.key] = life.month
                timesSeen.merge(s.key, 1, Int::plus)
                scene = s
                return s
            }
            passMonth()
        }
        return null
    }

    fun choose(index: Int): String {
        val s = checkNotNull(scene) { "No open scene" }
        require(index in s.options.indices)
        scene = null
        val result = s.options[index].run(this)
        note(result, big = true)
        quietUntil = life.month + 2
        return result
    }

    private fun passMonth() {
        val l = life
        l.month++
        if (l.month % 12 == 0) yearly()
        val job = l.job
        if (l.month >= l.prisonUntil && job != null) {
            l.money = (l.money + job.pay - 5 - l.scarcity / 4).coerceAtMost(250)
            if (l.rng.nextDouble() < 0.05) raise(job.skill, "Work teaches your ${job.skill.name.lowercase()} something.")
        } else if (l.month >= l.prisonUntil) l.money -= 3
        if (l.money < -30) l.strain += 2
        l.strain = (l.strain - 2).coerceIn(0, 100)
        if (l.strain > 75 && l.month % 4 == 0) l.health -= 1
        if (l.month == l.prisonUntil && l.prisonUntil > 0) turns.released()
        if (l.month < l.prisonUntil) { if (l.rng.nextDouble() < 0.06) push { turns.cell() }; return }
        society.tick()
        turns.tick()
        if (queue.isEmpty() && l.month >= quietUntil && l.rng.nextDouble() < 0.09) needs.spawn()?.let { s -> push { s } }
    }

    private fun yearly() {
        val l = life
        l.age++
        val drift = l.rng.nextInt(-1, 2)
        if (drift != 0) {
            val before = l.repression
            l.repression = (l.repression + drift).coerceIn(1, 9)
            // Only a real change of climate is news.
            if (before < 7 && l.repression >= 7) note("The newspapers find new enemies. People talk quieter now.")
            if (before > 3 && l.repression <= 3) note("A thaw. Jokes get longer.")
        }
        l.scarcity = (l.scarcity + l.rng.nextInt(-1, 2)).coerceIn(1, 9)
        if (l.age > 45) l.health -= l.rng.nextInt(0, 3)
        if (l.age > 65) l.health -= l.rng.nextInt(1, 5)
        if (l.health <= 0 || (l.age > 60 && l.rng.nextInt(100) < (l.age - 60))) die("Died at ${l.age}. The heart, the doctor wrote.")
    }

    /** Who this person turned out to be, told only from what they did. */
    fun portrait(): List<String> = buildList {
        val l = life
        add(l.ending ?: "Still alive at ${l.age}.")
        val traits = l.axes.entries.filter { kotlin.math.abs(it.value) >= 4 }.map { if (it.value > 0) it.key.high else it.key.low }
        add(if (traits.isEmpty()) "Nobody could say what kind of person they were." else "Remembered as ${traits.joinToString()}.")
        add("Last position: ${l.job?.title ?: "none"}." + (l.hobby?.let { " Lived for ${it.title}." } ?: ""))
        l.facts.sortedByDescending { it.heat }.take(4).sortedBy { it.month }.forEach { add("${1958 + it.month / 12}: ${it.text}.") }
        val grateful = l.people.filter { it.alive && it.liking >= 7 }.take(3)
        val enemies = l.people.filter { it.alive && it.liking <= -5 }.take(3)
        if (grateful.isNotEmpty()) add("At the funeral: ${grateful.joinToString { it.name }}.")
        if (enemies.isNotEmpty()) add("Did not come, and said why: ${enemies.joinToString { it.name }}.")
        if (l.informer) add("Thirty years later the archive opens. There is a code name.")
    }

    fun push(s: () -> Scene?) { queue.addLast(s) }
    fun ready(key: String, cooldown: Int, max: Int = 99) =
        (timesSeen[key] ?: 0) < max && lastSeen[key]?.let { life.month - it >= cooldown } != false
    fun note(text: String, big: Boolean = false) { if (text.isNotBlank()) life.log.add(Entry(life.month, text, big)) }
    fun die(text: String) { if (life.ending == null) { life.ending = text; note(text, true) } }

    fun shift(axis: Axis, d: Int) {
        val before = life.axes.getValue(axis)
        val after = (before + d).coerceIn(-10, 10)
        life.axes[axis] = after
        if (before < 4 && after >= 4) note("People start to call you ${axis.high}.")
        if (before > -4 && after <= -4) note("People start to call you ${axis.low}.")
    }
    fun trait(axis: Axis) = life.axes.getValue(axis)
    fun skill(s: Skill) = life.skills.getValue(s)
    fun raise(s: Skill, why: String? = null) {
        if (skill(s) < 9) { life.skills[s] = skill(s) + 1; why?.let { note(it) } }
    }

    fun record(text: String, heat: Int, witnesses: List<Person> = emptyList(), cause: Fact? = null): Fact {
        val f = Fact(life.facts.size + 1, life.month, text, heat, cause?.id)
        witnesses.forEach { f.knowers.add(it.id) }
        life.facts.add(f)
        return f
    }
    fun person(id: Int) = life.people.first { it.id == id }
    fun present() = life.people.filter { it.free(life.month) }
    fun anyOf(vararg kinds: Kind) = present().filter { it.kind in kinds }.randomOrNull(life.rng)
    fun meet(kind: Kind, work: String? = null, liking: Int = 0) = Birth.person(this, kind, work, liking)

    /** Chance in percent, with the reasons that built it. */
    fun odds(s: Skill, difficulty: Int, vararg mods: Pair<String, Int>): Pair<Int, String> {
        val used = mods.filter { it.second != 0 }
        val tired = if (life.strain > 60) -15 else 0
        val p = (50 + (skill(s) - difficulty) * 10 + used.sumOf { it.second } + tired).coerceIn(5, 95)
        val parts = listOf("${s.name.lowercase()} ${skill(s)} against $difficulty") +
            used.map { "${it.first} ${if (it.second > 0) "+" else ""}${it.second}" } +
            if (tired != 0) listOf("worn out $tired") else emptyList()
        return p to "$p% · ${parts.joinToString(", ")}"
    }
    fun roll(p: Int) = life.rng.nextInt(100) < p
}
