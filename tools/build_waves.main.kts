
@file:DependsOn("org.json:json:20240303")

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Random

require(args.size == 2) {
    "Usage: build_waves.main.kts <qgis dir> <assets map dir>"
}

val src = File(args[0])
val dst = File(args[1]).also { it.mkdirs() }

data class Tier(
    val file: String,
    val step: Double,
)

val tiers = listOf(
    Tier("waves_far", 2.0),
    Tier("waves_near", 0.55),
)

val coastMarginFactor = 0.4
val variants = 3
val sizes = arrayOf("0.85", "1.0", "1.1", "1.2")
val seed = 42L

fun load(name: String): List<JSONObject> {
    val file = listOf(
        File(src, "$name.geojson"),
        File(dst, "$name.geojson"),
    ).firstOrNull { it.exists() }

    if (file == null) {
        println("WARN: $name.geojson not found, skipping")
        return emptyList()
    }

    val features = JSONObject(file.readText()).getJSONArray("features")
    return List(features.length()) { features.getJSONObject(it) }
}

data class Poly(
    val rings: List<DoubleArray>,
    val minX: Double,
    val minY: Double,
    val maxX: Double,
    val maxY: Double,
)

fun ringOf(ring: JSONArray): DoubleArray {
    val coordinates = DoubleArray(ring.length() * 2)

    for (i in 0 until ring.length()) {
        val point = ring.getJSONArray(i)
        coordinates[2 * i] = point.getDouble(0)
        coordinates[2 * i + 1] = point.getDouble(1)
    }

    return coordinates
}

fun polysOf(features: List<JSONObject>): List<Poly> {
    val result = ArrayList<Poly>()

    fun add(rings: JSONArray) {
        if (rings.length() == 0) return

        val parsedRings = List(rings.length()) {
            ringOf(rings.getJSONArray(it))
        }

        val outer = parsedRings[0]
        if (outer.size < 6) return

        var minX = Double.MAX_VALUE
        var minY = Double.MAX_VALUE
        var maxX = -Double.MAX_VALUE
        var maxY = -Double.MAX_VALUE

        var i = 0
        while (i < outer.size) {
            minX = minOf(minX, outer[i])
            maxX = maxOf(maxX, outer[i])
            minY = minOf(minY, outer[i + 1])
            maxY = maxOf(maxY, outer[i + 1])
            i += 2
        }

        result += Poly(
            rings = parsedRings,
            minX = minX,
            minY = minY,
            maxX = maxX,
            maxY = maxY,
        )
    }

    for (feature in features) {
        val geometry = feature.optJSONObject("geometry") ?: continue
        val coordinates = geometry.optJSONArray("coordinates") ?: continue

        when (geometry.optString("type")) {
            "Polygon" -> add(coordinates)
            "MultiPolygon" -> {
                for (i in 0 until coordinates.length()) {
                    add(coordinates.getJSONArray(i))
                }
            }
        }
    }

    return result
}

fun inRing(ring: DoubleArray, x: Double, y: Double): Boolean {
    var inside = false
    var j = ring.size - 2
    var i = 0

    while (i < ring.size) {
        val xi = ring[i]
        val yi = ring[i + 1]
        val xj = ring[j]
        val yj = ring[j + 1]

        if ((yi > y) != (yj > y) &&
            x < (xj - xi) * (y - yi) / (yj - yi) + xi
        ) {
            inside = !inside
        }

        j = i
        i += 2
    }

    return inside
}

class Index(private val polys: List<Poly>) {
    private val width = 180
    private val height = 90
    private val cells: Array<IntArray>

    private fun cx(x: Double) =
        ((x + 180) / 2).toInt().coerceIn(0, width - 1)

    private fun cy(y: Double) =
        ((y + 90) / 2).toInt().coerceIn(0, height - 1)

    init {
        val temp = Array(width * height) { ArrayList<Int>() }

        polys.forEachIndexed { index, poly ->
            for (y in cy(poly.minY)..cy(poly.maxY)) {
                for (x in cx(poly.minX)..cx(poly.maxX)) {
                    temp[y * width + x].add(index)
                }
            }
        }

        cells = Array(width * height) {
            temp[it].toIntArray()
        }
    }

    fun contains(x: Double, y: Double): Boolean {
        for (i in cells[cy(y) * width + cx(x)]) {
            val poly = polys[i]

            if (
                x < poly.minX ||
                x > poly.maxX ||
                y < poly.minY ||
                y > poly.maxY
            ) {
                continue
            }

            if (!inRing(poly.rings[0], x, y)) continue

            var insideHole = false

            for (k in 1 until poly.rings.size) {
                if (inRing(poly.rings[k], x, y)) {
                    insideHole = true
                    break
                }
            }

            if (!insideHole) return true
        }

        return false
    }
}

val landPolys = polysOf(
    load("countries") + load("minor_territories"),
)

require(landPolys.isNotEmpty()) {
    "countries.geojson is empty or missing"
}

val land = Index(landPolys)
val lakes = Index(polysOf(load("lakes")))

val west = landPolys.minOf { it.minX }
val east = landPolys.maxOf { it.maxX }
val south = maxOf(landPolys.minOf { it.minY }, -85.0)
val north = minOf(landPolys.maxOf { it.maxY }, 85.0)

println("Bounds: lng $west..$east, lat $south..$north")

fun isWater(x: Double, y: Double, margin: Double): Boolean =
    !land.contains(x, y) &&
        !lakes.contains(x, y) &&
        !land.contains(x + margin, y) &&
        !land.contains(x - margin, y) &&
        !land.contains(x, y + margin) &&
        !land.contains(x, y - margin)

fun round3(value: Double): Double =
    Math.round(value * 1000) / 1000.0

tiers.forEachIndexed { tierIndex, tier ->
    val random = Random(seed + tierIndex)
    val margin = tier.step * coastMarginFactor
    val output = StringBuilder(1 shl 20)
        .append("""{"type":"FeatureCollection","features":[""")

    var count = 0
    var lat = south

    while (lat <= north) {
        var lng = west

        while (lng <= east) {
            val x = lng + (random.nextDouble() - 0.5) * tier.step * 0.9
            val y = lat + (random.nextDouble() - 0.5) * tier.step * 0.9
            val variant = random.nextInt(variants)
            val size = sizes[random.nextInt(sizes.size)]

            if (isWater(x, y, margin)) {
                if (count++ > 0) output.append(',')

                output.append("""{"type":"Feature","properties":{"v":""")
                    .append(variant)
                    .append(""","s":""")
                    .append(size)
                    .append("""},"geometry":{"type":"Point","coordinates":[""")
                    .append(round3(x))
                    .append(',')
                    .append(round3(y))
                    .append("]}}")
            }

            lng += tier.step
        }

        lat += tier.step
    }

    val file = File(dst, "${tier.file}.geojson")
    file.writeText(output.append("]}").toString())

    println(
        "${tier.file}: step=${tier.step}, points=$count, " +
            "${file.length() / 1024} KB",
    )
}

println("Done")
