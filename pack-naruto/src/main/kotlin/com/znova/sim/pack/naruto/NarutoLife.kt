package com.znova.sim.pack.naruto

import com.znova.sim.core.Core
import com.znova.sim.core.Ctx
import com.znova.sim.core.EndReason
import com.znova.sim.core.Importance
import com.znova.sim.core.Job
import com.znova.sim.core.ModuleBuilder
import com.znova.sim.core.ModuleId
import com.znova.sim.core.Named
import com.znova.sim.core.Odds
import com.znova.sim.core.OddsPart
import com.znova.sim.core.Option
import com.znova.sim.core.Rng
import com.znova.sim.core.SimModule
import com.znova.sim.core.Text
import com.znova.sim.core.Tick
import com.znova.sim.core.args
import com.znova.sim.core.componentKey
import com.znova.sim.core.ref
import com.znova.sim.core.relationKey
import kotlinx.serialization.Serializable

@Serializable
data class Ryo(val amount: Long)

@Serializable
data class Trade(val title: String, val wagePer30Days: Long)

@Serializable
data class Born(val at: Tick)

@Serializable
enum class Nature { FIRE, WATER, EARTH, WIND, LIGHTNING }

@Serializable
data class ChakraPool(val capacity: Int, val nature: Nature, val clan: Boolean)

@Serializable
data class Training(val level: Int)

@Serializable
data class Deceased(val at: Tick)

@Serializable
data class Bond(val since: Tick)

object NarutoKeys {
    val RYO = componentKey<Ryo>("naruto.ryo")
    val TRADE = componentKey<Trade>("naruto.trade")
    val BORN = componentKey<Born>("naruto.born")
    val CHAKRA = componentKey<ChakraPool>("naruto.chakra")
    val TRAINING = componentKey<Training>("naruto.training")
    val DECEASED = componentKey<Deceased>("naruto.deceased")
    val MENTOR = relationKey<Bond>("naruto.mentor")
    val OLD_AGE = EndReason("naruto.old_age")
    val KILLED = EndReason("naruto.killed_in_action")
}

/** Deliberately tiny: chakra is this pack's own mechanic; the core never hears about it. */
object NarutoLife : SimModule {
    override val id = ModuleId("naruto.life")

    private const val WAGES = "naruto.wages"
    private const val YEAR = "naruto.year"
    private const val VISIT = "naruto.visit"
    private const val LESSON = "naruto.lesson"
    private const val FATE = "naruto.fate"
    private const val BOARD = "naruto.board"
    private const val ACCEPT = "naruto.accept_teacher"
    private const val DECLINE = "naruto.decline_teacher"
    private const val GO = "naruto.go_mission"
    private const val SKIP = "naruto.skip_mission"
    private const val DAYS_PER_YEAR = 360L
    private const val MIN_CAPACITY = 12
    private const val MAX_LEVEL = 5

    private val names = listOf("Kaito", "Hana", "Ren", "Mio", "Daichi", "Sora", "Akane", "Tetsu")

    override fun register(builder: ModuleBuilder) {
        builder.component(NarutoKeys.RYO)
        builder.component(NarutoKeys.TRADE)
        builder.component(NarutoKeys.BORN)
        builder.component(NarutoKeys.CHAKRA)
        builder.component(NarutoKeys.TRAINING)
        builder.component(NarutoKeys.DECEASED)
        builder.relation(NarutoKeys.MENTOR)
        builder.endReason(NarutoKeys.OLD_AGE)
        builder.endReason(NarutoKeys.KILLED)
        builder.job(WAGES) { ctx, _ -> wages(ctx) }
        builder.job(YEAR) { ctx, _ -> year(ctx) }
        builder.job(VISIT) { ctx, _ -> visit(ctx) }
        builder.job(LESSON) { ctx, _ -> lesson(ctx) }
        builder.job(FATE) { ctx, job -> fate(ctx, job) }
        builder.job(BOARD) { ctx, _ -> board(ctx) }
        builder.action(ACCEPT) { ctx, _, option -> accept(ctx, option) }
        builder.action(DECLINE) { _, _, _ -> }
        builder.action(GO) { ctx, _, option -> go(ctx, option) }
        builder.action(SKIP) { _, _, _ -> }
    }

    private fun me(ctx: Ctx) = checkNotNull(ctx.protagonist)

    private fun randomName(rng: Rng) = rng.pick(names)

    fun populate(ctx: Ctx) {
        val rng = ctx.rng("naruto.birth")
        val me = ctx.create()
        val clan = rng.chance(0.25)
        ctx.set(Core.NAMED, me, Named(randomName(rng)))
        ctx.set(NarutoKeys.BORN, me, Born(ctx.now - 12 * DAYS_PER_YEAR))
        ctx.set(NarutoKeys.RYO, me, Ryo(0))
        ctx.set(NarutoKeys.TRADE, me, Trade("cook's apprentice", 90))
        val capacity = if (clan) 30 + rng.nextInt(20) else 5 + rng.nextInt(15)
        ctx.set(NarutoKeys.CHAKRA, me, ChakraPool(capacity, Nature.entries[rng.nextInt(Nature.entries.size)], clan))
        ctx.setProtagonist(me)
        ctx.record("naruto.born", me, Importance.MAJOR)
        ctx.schedule(WAGES, 30)
        ctx.schedule(YEAR, DAYS_PER_YEAR)
        ctx.schedule(VISIT, 120L + rng.nextInt(240))
    }

    private fun wages(ctx: Ctx) {
        val me = me(ctx)
        val trade = ctx.get(NarutoKeys.TRADE, me)
        if (trade != null) ctx.update(NarutoKeys.RYO, me) { it.copy(amount = it.amount + trade.wagePer30Days) }
        ctx.schedule(WAGES, 30)
    }

    private fun year(ctx: Ctx) {
        val me = me(ctx)
        val age = (ctx.now - ctx.getValue(NarutoKeys.BORN, me).at) / DAYS_PER_YEAR
        if (age > 55 && ctx.rng("naruto.mortality").nextInt(100) < (age - 55) * 2) {
            ctx.endLife(NarutoKeys.OLD_AGE, me)
            return
        }
        ctx.schedule(YEAR, DAYS_PER_YEAR)
    }

    private fun visit(ctx: Ctx) {
        val me = me(ctx)
        if (ctx.get(NarutoKeys.TRAINING, me) != null) return
        val rng = ctx.rng("naruto.visit")
        val teacher = ctx.create()
        ctx.set(Core.NAMED, teacher, Named(randomName(rng)))
        ctx.set(NarutoKeys.TRADE, teacher, Trade("shinobi", 0))
        val noticed = ctx.record("naruto.noticed", teacher, Importance.MINOR)
        val lacking = ctx.getValue(NarutoKeys.CHAKRA, me).capacity < MIN_CAPACITY
        ctx.offer(
            kind = "naruto.teacher",
            subject = teacher,
            text = Text("scene.teacher", args("who" to teacher)),
            because = listOf(noticed),
            options = listOf(
                Option(
                    ACCEPT,
                    Text("opt.accept"),
                    args("who" to teacher),
                    locked = if (lacking) Text("lock.no_chakra") else null,
                    tags = setOf("ambitious"),
                ),
                Option(DECLINE, Text("opt.decline"), args("who" to teacher), tags = setOf("safe")),
            ),
        )
        ctx.schedule(VISIT, 240L + rng.nextInt(240))
    }

    private fun accept(ctx: Ctx, option: Option) {
        val me = me(ctx)
        val teacher = option.args.ref("who")
        ctx.set(NarutoKeys.TRAINING, me, Training(1))
        ctx.link(NarutoKeys.MENTOR, teacher, me, Bond(ctx.now))
        ctx.schedule(LESSON, 90)
        ctx.schedule(FATE, 200L + ctx.rng("naruto.fate").nextInt(400), teacher)
        ctx.schedule(BOARD, 120)
    }

    private fun lesson(ctx: Ctx) {
        val me = me(ctx)
        val living = ctx.incoming(NarutoKeys.MENTOR, me).filter { ctx.get(NarutoKeys.DECEASED, it.first) == null }
        if (living.isEmpty()) return
        ctx.update(NarutoKeys.TRAINING, me) { it.copy(level = minOf(it.level + 1, MAX_LEVEL)) }
        ctx.schedule(LESSON, 90)
    }

    private fun fate(ctx: Ctx, job: Job) {
        val teacher = job.subject ?: return
        ctx.set(NarutoKeys.DECEASED, teacher, Deceased(ctx.now))
        ctx.unlink(NarutoKeys.MENTOR, teacher, me(ctx))
        ctx.record("naruto.mentor_lost", teacher, Importance.MAJOR)
    }

    private fun board(ctx: Ctx) {
        val me = me(ctx)
        val level = ctx.get(NarutoKeys.TRAINING, me)?.level ?: return
        val mentored = ctx.incoming(NarutoKeys.MENTOR, me).isNotEmpty()
        val odds = Odds.of(
            OddsPart(Text("odds.base"), 35),
            OddsPart(Text("odds.training"), level * 8),
            OddsPart(Text("odds.mentor"), if (mentored) 10 else 0),
        )
        val posted = ctx.record("naruto.mission_posted", me, Importance.MINOR)
        ctx.offer(
            kind = "naruto.mission",
            subject = me,
            text = Text("scene.mission"),
            because = listOf(posted),
            options = listOf(
                Option(GO, Text("opt.go"), odds = odds, tags = setOf("risky", "greedy")),
                Option(SKIP, Text("opt.skip"), tags = setOf("safe")),
            ),
        )
        ctx.schedule(BOARD, 150L + ctx.rng("naruto.board").nextInt(150))
    }

    private fun go(ctx: Ctx, option: Option) {
        val me = me(ctx)
        when {
            ctx.roll("naruto.mission", checkNotNull(option.odds)) -> {
                ctx.update(NarutoKeys.RYO, me) { it.copy(amount = it.amount + 150) }
                ctx.record("naruto.mission_done", me, Importance.NOTABLE)
            }
            ctx.rng("naruto.casualty").chance(0.4) -> ctx.endLife(NarutoKeys.KILLED, me)
            else -> {
                ctx.update(NarutoKeys.RYO, me) { it.copy(amount = maxOf(0L, it.amount - 30)) }
                ctx.record("naruto.mission_failed", me, Importance.NOTABLE)
            }
        }
    }
}
