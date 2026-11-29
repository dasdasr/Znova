package com.znova.sim.core

import kotlinx.serialization.Serializable

@Serializable
data class Counter(val n: Int)

object TestKeys {
    val COUNTER = componentKey<Counter>("test.counter")
    val DONE = EndReason("test.done")
}

object TestModule : SimModule {
    override val id = ModuleId("test.module")

    override fun register(builder: ModuleBuilder) {
        builder.component(TestKeys.COUNTER)
        builder.endReason(TestKeys.DONE)
        builder.job("test.step") { ctx, _ -> step(ctx) }
        builder.action("test.up") { ctx, _, _ -> bump(ctx, 1) }
        builder.action("test.maybe") { ctx, _, _ -> bump(ctx, if (ctx.rng("test.act").chance(0.5)) 1 else 0) }
    }

    private fun bump(ctx: Ctx, by: Int) {
        val me = checkNotNull(ctx.protagonist)
        ctx.update(TestKeys.COUNTER, me) { it.copy(n = it.n + by) }
    }

    private fun step(ctx: Ctx) {
        val me = checkNotNull(ctx.protagonist)
        if (ctx.getValue(TestKeys.COUNTER, me).n >= 5) {
            ctx.endLife(TestKeys.DONE, me)
            return
        }
        val odds = Odds.of(OddsPart(Text("base"), 50))
        ctx.offer(
            "test.scene",
            me,
            Text("scene"),
            emptyList(),
            listOf(Option("test.up", Text("up"), odds = odds), Option("test.maybe", Text("maybe"))),
        )
        ctx.schedule("test.step", 1L + ctx.rng("test.gap").nextInt(3))
    }
}

fun packOf(modules: List<SimModule>, populate: (Ctx) -> Unit): Pack =
    object : Pack {
        override val id = "test.pack"
        override val version = 1
        override val modules = modules
        override val calendar = object : Calendar {
            override fun label(tick: Tick) = "t${tick.raw}"
        }
        override val texts = BundleTextCatalog(emptyMap())

        override fun populate(ctx: Ctx) = populate(ctx)
    }

val TestPack: Pack = packOf(listOf(TestModule)) { ctx ->
    val me = ctx.create()
    ctx.set(Core.NAMED, me, Named("T"))
    ctx.set(TestKeys.COUNTER, me, Counter(0))
    ctx.setProtagonist(me)
    ctx.schedule("test.step", 1)
}
