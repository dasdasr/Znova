package com.znova.sim.pack.naruto

import com.znova.sim.core.BundleTextCatalog
import com.znova.sim.core.Calendar
import com.znova.sim.core.Ctx
import com.znova.sim.core.Pack
import com.znova.sim.core.SimModule
import com.znova.sim.core.Tick

class DayCalendar : Calendar {
    override fun label(tick: Tick): String =
        "Year ${Math.floorDiv(tick.raw, 360L) + 1}, day ${Math.floorMod(tick.raw, 360L) + 1}"
}

object NarutoPack : Pack {
    override val id = "naruto.minimal"
    override val version = 1
    override val modules: List<SimModule> = listOf(NarutoLife)
    override val calendar = DayCalendar()
    override val texts = BundleTextCatalog.fromResource("naruto/texts_en.properties", NarutoPack::class.java.classLoader)

    override fun populate(ctx: Ctx) = NarutoLife.populate(ctx)
}
