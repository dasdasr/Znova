package com.znova.sim.pack.znova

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
import com.znova.sim.core.num
import com.znova.sim.core.ref
import com.znova.sim.core.relationKey
import kotlinx.serialization.Serializable

@Serializable
data class Wallet(val zn: Long)

@Serializable
data class Employment(val title: String, val payPerMonth: Long)

@Serializable
data class Born(val at: Tick)

@Serializable
data class Temper(val honesty: Int)

@Serializable
data class Debt(val zn: Long)

object ZnovaKeys {
    val WALLET = componentKey<Wallet>("znova.wallet")
    val EMPLOYMENT = componentKey<Employment>("znova.employment")
    val BORN = componentKey<Born>("znova.born")
    val TEMPER = componentKey<Temper>("znova.temper")
    val OWES = relationKey<Debt>("znova.owes")
    val OLD_AGE = EndReason("znova.old_age")
}

/** Deliberately tiny: just enough to exercise the core. Real content comes later. */
object ZnovaLife : SimModule {
    override val id = ModuleId("znova.life")

    private const val PAYDAY = "znova.payday"
    private const val YEAR = "znova.year"
    private const val KNOCK = "znova.knock"
    private const val REPAY = "znova.repay"
    private const val GRUDGE = "znova.grudge"
    private const val LEND = "znova.lend"
    private const val REFUSE = "znova.refuse"
    private const val FORGIVE = "znova.forgive"
    private const val PRESS = "znova.press"
    private const val START_AGE_TICKS = 18L * 12

    private val first = listOf("Anton", "Vera", "Mikas", "Halina", "Ilko", "Danuta", "Pavel", "Zofia")
    private val last = listOf("Kovalen", "Dravin", "Orlik", "Vaitkus", "Sobol", "Hrynko")

    override fun register(builder: ModuleBuilder) {
        builder.component(ZnovaKeys.WALLET)
        builder.component(ZnovaKeys.EMPLOYMENT)
        builder.component(ZnovaKeys.BORN)
        builder.component(ZnovaKeys.TEMPER)
        builder.relation(ZnovaKeys.OWES)
        builder.endReason(ZnovaKeys.OLD_AGE)
        builder.job(PAYDAY) { ctx, _ -> payday(ctx) }
        builder.job(YEAR) { ctx, _ -> year(ctx) }
        builder.job(KNOCK) { ctx, _ -> knock(ctx) }
        builder.job(REPAY) { ctx, job -> repay(ctx, job) }
        builder.job(GRUDGE) { ctx, job -> grudge(ctx, job) }
        builder.action(LEND) { ctx, _, option -> lend(ctx, option) }
        builder.action(REFUSE) { ctx, _, option -> ctx.schedule(GRUDGE, 9, option.args.ref("who")) }
        builder.action(FORGIVE) { ctx, _, option -> ctx.unlink(ZnovaKeys.OWES, option.args.ref("who"), me(ctx)) }
        builder.action(PRESS) { ctx, _, option -> press(ctx, option) }
    }

    private fun me(ctx: Ctx) = checkNotNull(ctx.protagonist)

    private fun randomName(rng: Rng) = rng.pick(first) + " " + rng.pick(last)

    fun populate(ctx: Ctx) {
        val rng = ctx.rng("znova.birth")
        val me = ctx.create()
        ctx.set(Core.NAMED, me, Named(randomName(rng)))
        ctx.set(ZnovaKeys.BORN, me, Born(ctx.now - START_AGE_TICKS))
        ctx.set(ZnovaKeys.WALLET, me, Wallet(20))
        ctx.set(ZnovaKeys.EMPLOYMENT, me, Employment("night cleaner", 5))
        ctx.setProtagonist(me)
        ctx.record("znova.born", me, Importance.MAJOR)
        ctx.schedule(PAYDAY, 1)
        ctx.schedule(YEAR, 12)
        ctx.schedule(KNOCK, 6L + rng.nextInt(12))
    }

    private fun payday(ctx: Ctx) {
        val me = me(ctx)
        val job = ctx.get(ZnovaKeys.EMPLOYMENT, me)
        if (job != null) ctx.update(ZnovaKeys.WALLET, me) { it.copy(zn = it.zn + job.payPerMonth) }
        ctx.schedule(PAYDAY, 1)
    }

    private fun year(ctx: Ctx) {
        val me = me(ctx)
        val age = (ctx.now - ctx.getValue(ZnovaKeys.BORN, me).at) / 12
        if (age > 60 && ctx.rng("znova.mortality").nextInt(100) < age - 60) {
            ctx.endLife(ZnovaKeys.OLD_AGE, me)
            return
        }
        ctx.schedule(YEAR, 12)
    }

    private fun knock(ctx: Ctx) {
        val me = me(ctx)
        val rng = ctx.rng("znova.knock")
        val neighbour = ctx.create()
        ctx.set(Core.NAMED, neighbour, Named(randomName(rng)))
        ctx.set(ZnovaKeys.TEMPER, neighbour, Temper(rng.nextInt(10)))
        val zn = 8L + 4L * rng.nextInt(5)
        val asked = ctx.record("znova.asks_loan", neighbour, Importance.MINOR, args("zn" to zn))
        val poor = ctx.getValue(ZnovaKeys.WALLET, me).zn < zn
        ctx.offer(
            kind = "znova.loan",
            subject = neighbour,
            text = Text("scene.loan", args("who" to neighbour, "zn" to zn)),
            because = listOf(asked),
            options = listOf(
                Option(
                    LEND,
                    Text("opt.lend", args("zn" to zn)),
                    args("who" to neighbour, "zn" to zn),
                    locked = if (poor) Text("lock.poor", args("zn" to zn)) else null,
                    tags = setOf("kind", "risky"),
                ),
                Option(REFUSE, Text("opt.refuse"), args("who" to neighbour), tags = setOf("safe")),
            ),
        )
        ctx.schedule(KNOCK, 18L + rng.nextInt(24))
    }

    private fun lend(ctx: Ctx, option: Option) {
        val me = me(ctx)
        val who = option.args.ref("who")
        val zn = option.args.num("zn")
        ctx.update(ZnovaKeys.WALLET, me) { it.copy(zn = it.zn - zn) }
        ctx.link(ZnovaKeys.OWES, who, me, Debt(zn))
        ctx.schedule(REPAY, 6L + ctx.rng("znova.repay_delay").nextInt(13), who)
    }

    private fun grudge(ctx: Ctx, job: Job) {
        ctx.record("znova.snubbed", job.subject, Importance.NOTABLE)
    }

    private fun repay(ctx: Ctx, job: Job) {
        val me = me(ctx)
        val who = job.subject ?: return
        val debt = ctx.relation(ZnovaKeys.OWES, who, me) ?: return
        val honesty = ctx.getValue(ZnovaKeys.TEMPER, who).honesty
        val paying = Odds.of(OddsPart(Text("odds.base"), 25), OddsPart(Text("odds.honest"), honesty * 7))
        if (ctx.roll("znova.repay", paying)) {
            ctx.update(ZnovaKeys.WALLET, me) { it.copy(zn = it.zn + debt.zn) }
            ctx.unlink(ZnovaKeys.OWES, who, me)
            ctx.record("znova.repaid", who, Importance.NOTABLE, args("zn" to debt.zn))
            return
        }
        val missed = ctx.record("znova.defaulted", who, Importance.NOTABLE, args("zn" to debt.zn))
        val pressing = Odds.of(
            OddsPart(Text("odds.base"), 35),
            OddsPart(Text("odds.right"), 10),
            OddsPart(Text("odds.honest_neighbour"), honesty * 3),
        )
        val shared = args("who" to who, "zn" to debt.zn)
        ctx.offer(
            kind = "znova.default",
            subject = who,
            text = Text("scene.default", shared),
            because = listOf(missed),
            options = listOf(
                Option(FORGIVE, Text("opt.forgive"), shared, tags = setOf("kind", "safe")),
                Option(PRESS, Text("opt.press"), shared, odds = pressing, tags = setOf("risky", "greedy")),
            ),
        )
    }

    private fun press(ctx: Ctx, option: Option) {
        val me = me(ctx)
        val who = option.args.ref("who")
        val zn = option.args.num("zn")
        val won = ctx.roll("znova.press", checkNotNull(option.odds))
        ctx.unlink(ZnovaKeys.OWES, who, me)
        if (won) {
            ctx.update(ZnovaKeys.WALLET, me) { it.copy(zn = it.zn + zn) }
            ctx.record("znova.recovered", who, Importance.NOTABLE, args("zn" to zn))
        } else {
            ctx.record("znova.press_failed", who, Importance.NOTABLE)
        }
    }
}
