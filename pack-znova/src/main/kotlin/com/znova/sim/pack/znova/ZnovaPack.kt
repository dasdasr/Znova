package com.znova.sim.pack.znova

import com.znova.sim.core.BundleTextCatalog
import com.znova.sim.core.Calendar
import com.znova.sim.core.Ctx
import com.znova.sim.core.Pack
import com.znova.sim.core.SimModule
import com.znova.sim.core.Tick

/** One tick is one month. */
class MonthCalendar(private val startYear: Int) : Calendar {
    private val names = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

    override fun label(tick: Tick): String {
        val year = startYear + Math.floorDiv(tick.raw, 12L)
        return "${names[Math.floorMod(tick.raw, 12L).toInt()]} $year"
    }
}

object ZnovaPack : Pack {
    override val id = "znova.original"
    override val version = 1
    override val modules: List<SimModule> = listOf(ZnovaLife)
    override val calendar = MonthCalendar(1958)
    override val texts = BundleTextCatalog.fromResource("znova/texts_en.properties", ZnovaPack::class.java.classLoader)

    override fun populate(ctx: Ctx) = ZnovaLife.populate(ctx)
}
