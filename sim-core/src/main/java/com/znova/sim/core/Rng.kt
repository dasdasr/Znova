package com.znova.sim.core

internal object Hashing {
    private val fnvBasis = 0xcbf29ce484222325uL.toLong()
    private const val FNV_PRIME = 0x100000001b3L
    private val m1 = 0xbf58476d1ce4e5b9uL.toLong()
    private val m2 = 0x94d049bb133111ebuL.toLong()

    fun fnv(text: String): Long {
        var h = fnvBasis
        for (b in text.toByteArray(Charsets.UTF_8)) h = (h xor (b.toLong() and 0xff)) * FNV_PRIME
        return h
    }

    fun mix(value: Long): Long {
        var z = value
        z = (z xor (z ushr 30)) * m1
        z = (z xor (z ushr 27)) * m2
        return z xor (z ushr 31)
    }
}

/**
 * A named random stream. The result is a pure function of (seed, stream, draw number);
 * draw counters live in the world state, so a saved life continues the same sequence.
 */
class Rng internal constructor(
    private val seed: Long,
    private val stream: String,
    private val draws: MutableMap<String, Long>,
) {
    private val streamHash = Hashing.fnv(stream)

    fun nextLong(): Long {
        val n = (draws[stream] ?: 0L) + 1
        draws[stream] = n
        return Hashing.mix(Hashing.mix(seed) xor (streamHash + n * GOLDEN))
    }

    fun nextInt(bound: Int): Int {
        require(bound > 0) { "Bound must be positive" }
        return ((nextLong() ushr 1) % bound).toInt()
    }

    fun nextInt(from: Int, until: Int): Int = from + nextInt(until - from)

    fun nextDouble(): Double = (nextLong() ushr 11) * (1.0 / (1L shl 53))

    fun chance(probability: Double): Boolean = nextDouble() < probability

    fun <T> pick(items: List<T>): T = items[nextInt(items.size)]

    companion object {
        private val GOLDEN = 0x9e3779b97f4a7c15uL.toLong()

        /** A stream outside any life state: for bots, tools, and materializing things from a key. */
        fun detached(seed: Long, key: String): Rng = Rng(seed, key, HashMap())
    }
}
