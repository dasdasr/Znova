package com.znova.sim.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Data attached to journal entries, jobs, options and texts. Plain values only. */
@Serializable
sealed interface Arg {
    @Serializable
    @SerialName("n")
    data class Num(val value: Long) : Arg

    @Serializable
    @SerialName("e")
    data class Ref(val id: EntityId) : Arg

    @Serializable
    @SerialName("s")
    data class Str(val value: String) : Arg
}

/** Builds arguments. Accepts Long, Int, EntityId, String; anything else fails loudly. */
fun args(vararg pairs: Pair<String, Any>): Map<String, Arg> =
    pairs.associate { (key, value) ->
        key to when (value) {
            is Arg -> value
            is Long -> Arg.Num(value)
            is Int -> Arg.Num(value.toLong())
            is EntityId -> Arg.Ref(value)
            is String -> Arg.Str(value)
            else -> error("Unsupported argument type ${value::class.simpleName} for '$key'")
        }
    }

fun Map<String, Arg>.num(key: String): Long =
    (this[key] as? Arg.Num)?.value ?: error("Missing number argument '$key'")

fun Map<String, Arg>.ref(key: String): EntityId =
    (this[key] as? Arg.Ref)?.id ?: error("Missing entity argument '$key'")

fun Map<String, Arg>.str(key: String): String =
    (this[key] as? Arg.Str)?.value ?: error("Missing string argument '$key'")

/** A text is a key plus arguments. The pack's catalog turns it into words. */
@Serializable
data class Text(val key: String, val args: Map<String, Arg> = emptyMap())

@Serializable
data class OddsPart(val label: Text, val delta: Int)

/** A chance with the reasons that built it. The roll uses exactly [percent]. */
@Serializable
data class Odds(val percent: Int, val parts: List<OddsPart>) {
    companion object {
        const val MIN = 5
        const val MAX = 95

        fun of(base: OddsPart, vararg parts: OddsPart): Odds {
            val used = listOf(base) + parts.filter { it.delta != 0 }
            return Odds(used.sumOf { it.delta }.coerceIn(MIN, MAX), used)
        }
    }
}
