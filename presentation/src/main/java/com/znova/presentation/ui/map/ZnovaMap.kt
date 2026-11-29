package com.znova.presentation.ui.map

import android.graphics.Bitmap
import android.graphics.RectF
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import kotlin.collections.iterator
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.random.Random

internal val Ink = Color(0xFF2B2118)
internal val Paper = Color(0xFFF4E9CD)
internal val Red = Color(0xFFB23A30)

/**
 * Width of the left dossier panel.
 * The map camera is centered in the remaining right area.
 */
internal fun sheetWidthDp(totalWidthDp: Float): Float =
    (totalWidthDp * 0.42f).coerceIn(360f, 480f)

private const val LAND_FILL = "land-fill"
private val CITY_LAYERS = arrayOf("cities-capital", "cities-major", "cities-minor")

sealed interface MapSelection {
    data class Country(
        val info: CountryInfo,
    ) : MapSelection

    data class City(
        val info: CityInfo,
    ) : MapSelection
}

// A city selection also highlights its country.
val MapSelection?.countryId: String?
    get() =
        when (this) {
            is MapSelection.Country -> info.id
            is MapSelection.City -> info.countryId
            null -> null
        }

@Stable
class ZnovaMapState {
    internal var map by mutableStateOf<MapLibreMap?>(null)

    var selection by mutableStateOf<MapSelection?>(null)
        private set

    var showAllCities by mutableStateOf(false)

    internal var focusRequest by mutableIntStateOf(0)
        private set

    fun zoomBy(delta: Double) {
        map?.animateCamera(CameraUpdateFactory.zoomBy(delta))
    }

    fun selectCountry(info: CountryInfo) {
        selection = MapSelection.Country(info)
        focusRequest++
    }

    fun selectCity(info: CityInfo) {
        selection = MapSelection.City(info)
        focusRequest++
    }

    fun clearSelection() {
        selection = null
    }
}

@Composable
fun ZnovaMap(
    data: MapData,
    palette: MapPalette,
    state: ZnovaMapState,
    modifier: Modifier = Modifier,
    paperTexture: ImageBitmap? = null,
) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var mapSize by remember { mutableStateOf(IntSize.Zero) }
    var style by remember { mutableStateOf<Style?>(null) }

    val mapView =
        remember {
            MapLibre.getInstance(context)
            MapView(context, MapLibreMapOptions.createFromAttributes(context).textureMode(true))
        }

    DisposableEffect(lifecycle, mapView) {
        val observer =
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_CREATE -> mapView.onCreate(null)
                    Lifecycle.Event.ON_START -> mapView.onStart()
                    Lifecycle.Event.ON_RESUME -> mapView.onResume()
                    Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                    Lifecycle.Event.ON_STOP -> mapView.onStop()
                    else -> Unit
                }
            }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) mapView.onPause()
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) mapView.onStop()
            mapView.onDestroy()
            state.map = null
        }
    }

    LaunchedEffect(mapView) {
        mapView.getMapAsync { map ->
            state.map = map
            map.uiSettings.apply {
                isRotateGesturesEnabled = false
                isTiltGesturesEnabled = false
                isLogoEnabled = false
                isAttributionEnabled = false
                isCompassEnabled = false
            }
            map.setMaxZoomPreference(10.0)

            map.setStyle(
                Style.Builder().fromUri("asset://packs/original/map/style.json"),
            ) { loaded ->
                loaded.addImage(MapIcons.CAPITAL, MapIcons.capital())
                loaded.addImage(MapIcons.MAJOR, MapIcons.major())
                loaded.addImage(MapIcons.MINOR, MapIcons.minor())
                WaveIcons.install(loaded, context)
                loaded.applyData(data)
                map.setLatLngBoundsForCameraTarget(data.worldBox.toLatLngBounds())
                style = loaded
            }

            map.addOnMapClickListener { latLng ->
                val p = map.projection.toScreenLocation(latLng)
                val r = 22f * density
                val city =
                    map
                        .queryRenderedFeatures(RectF(p.x - r, p.y - r, p.x + r, p.y + r), *CITY_LAYERS)
                        .firstOrNull()
                        ?.getStringProperty("city_id")
                        ?.let { data.citiesById[it] }
                if (city != null) {
                    state.selectCity(city)
                } else {
                    val country = data.countryAt(latLng.longitude, latLng.latitude)
                    if (country != null) state.selectCountry(country) else state.clearSelection()
                }
                true
            }
        }
    }

    LaunchedEffect(style, mapSize) {
        val map = state.map ?: return@LaunchedEffect
        if (style == null || mapSize == IntSize.Zero) return@LaunchedEffect
        val minZoom = coverZoom(data.worldBox, mapSize, density)
        map.setMinZoomPreference(minZoom)
        map.moveCamera(CameraUpdateFactory.newLatLngZoom(data.worldBox.center, minZoom))
    }

    LaunchedEffect(style) {
        val s = style ?: return@LaunchedEffect

        launch {
            snapshotFlow { state.selection.countryId }
                .distinctUntilChanged()
                .collect { id -> s.applyCountryHighlight(data, palette, id) }
        }
        launch {
            snapshotFlow { (state.selection as? MapSelection.City)?.info?.id }
                .distinctUntilChanged()
                .collect { id ->
                    s.setFilter(
                        "city-selected",
                        Expression.eq(Expression.get("city_id"), Expression.literal(id ?: "")),
                    )
                }
        }
        launch {
            snapshotFlow { state.selection.countryId to state.showAllCities }
                .distinctUntilChanged()
                .collect { (id, all) -> s.applyCityScope(id, all) }
        }
    }

    LaunchedEffect(Unit) {
        snapshotFlow { state.focusRequest }.drop(1).collect {
            val map = state.map ?: return@collect
            if (mapSize == IntSize.Zero) return@collect

            withFrameNanos { }

            map.setLatLngBoundsForCameraTarget(null)

            val insetPx =
                (sheetWidthDp(mapSize.width / density) * density).roundToInt()

            when (val sel = state.selection) {
                is MapSelection.Country ->
                    fitCountry(map, sel.info, insetPx, mapSize, density)

                is MapSelection.City ->
                    flyToCity(map, sel.info, insetPx)

                null -> Unit
            }
        }
    }

    LaunchedEffect(style) {
        if (style == null) return@LaunchedEffect
        snapshotFlow { state.selection == null }
            .distinctUntilChanged()
            .drop(1)
            .collect { closed ->
                val map = state.map ?: return@collect
                if (closed) {
                    map.animateCamera(
                        CameraUpdateFactory.newCameraPosition(
                            CameraPosition.Builder(map.cameraPosition)
                                .padding(0.0, 0.0, 0.0, 0.0)
                                .build(),
                        ),
                        300,
                        object : MapLibreMap.CancelableCallback {
                            override fun onFinish() {
                                map.setLatLngBoundsForCameraTarget(data.worldBox.toLatLngBounds())
                            }
                            override fun onCancel() {}
                        },
                    )
                }
            }
    }
    val texture = paperTexture ?: remember { noiseBitmap().asImageBitmap() }
    val textureBrush =
        remember(texture) {
            ShaderBrush(
                ImageShader(
                    texture,
                    TileMode.Repeated,
                    TileMode.Repeated,
                ),
            )
        }

    Box(
        modifier
            .background(Paper)
            .onSizeChanged { mapSize = it },
    ) {
        AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())
        Box(
            Modifier
                .fillMaxSize()
                .drawBehind {
                    drawRect(
                        brush = textureBrush,
                        alpha = 0.6f,
                    )
                },
        )
    }
}

private fun coverZoom(
    box: GeoBox,
    size: IntSize,
    density: Float,
): Double {
    val w = (box.east - box.west) / 360.0 * 512.0
    val h = (mercatorY(box.south) - mercatorY(box.north)) * 512.0
    return maxOf(log2(size.width / density / w), log2(size.height / density / h))
}

private fun fitCountry(
    map: MapLibreMap,
    country: CountryInfo,
    insetPx: Int,
    size: IntSize,
    density: Float,
) {
    val wDp = size.width / density
    val hDp = size.height / density
    val insetDp = insetPx / density
    val pad = 28.0
    val b = country.box

    val bw = (b.east - b.west) / 360.0 * 512.0
    val bh = (mercatorY(b.south) - mercatorY(b.north)) * 512.0
    val zoom = minOf(
        log2((wDp - insetDp - 2 * pad) / bw),
        log2((hDp - 2 * pad) / bh),
    ).coerceIn(map.minZoomLevel, 9.0)

    val target = LatLng(
        latitudeOf((mercatorY(b.north) + mercatorY(b.south)) / 2),
        (b.east + b.west) / 2,
    )

    map.animateCamera(
        CameraUpdateFactory.newCameraPosition(
            CameraPosition.Builder()
                .target(target)
                .zoom(zoom)
                .padding(insetPx.toDouble(), 0.0, 0.0, 0.0)
                .build(),
        ),
        700,
    )
}

private fun flyToCity(map: MapLibreMap, city: CityInfo, insetPx: Int) {
    val zoom = maxOf(map.cameraPosition.zoom, 6.5)
    map.animateCamera(
        CameraUpdateFactory.newCameraPosition(
            CameraPosition.Builder()
                .target(city.position)
                .zoom(zoom)
                .padding(insetPx.toDouble(), 0.0, 0.0, 0.0)
                .build(),
        ),
        400,
    )
}

private fun mercatorY(lat: Double): Double {
    val s = sin(Math.toRadians(lat.coerceIn(-85.0, 85.0)))
    return 0.5 - ln((1 + s) / (1 - s)) / (4 * PI)
}

private fun latitudeOf(y: Double): Double = Math.toDegrees(atan(sinh(PI - 2 * PI * y)))

private fun Style.setJson(
    sourceId: String,
    json: String,
) {
    getSourceAs<GeoJsonSource>(sourceId)?.setGeoJson(json)
}

private fun countryLabelsJson(countries: Collection<CountryInfo>): String {
    val features = JSONArray()

    for (c in countries) {
        features.put(
            JSONObject()
                .put("type", "Feature")
                .put(
                    "properties",
                    JSONObject()
                        .put("country_id", c.id)
                        .put("name", c.name.uppercase()),
                ).put(
                    "geometry",
                    JSONObject()
                        .put("type", "Point")
                        .put(
                            "coordinates",
                            JSONArray()
                                .put(c.box.center.longitude)
                                .put(c.box.center.latitude),
                        ),
                ),
        )
    }

    return JSONObject()
        .put("type", "FeatureCollection")
        .put("features", features)
        .toString()
}

private fun Style.applyData(d: MapData) {
    setJson("land", d.landJson)
    setJson("seas", d.seasJson)
    setJson("lakes", d.lakesJson)
    setJson("rivers", d.riversJson)
    setJson("cities", d.citiesJson)
    setJson("waves_far", d.wavesFarJson)
    setJson("waves_near", d.wavesNearJson)

    setJson("graticule15", graticuleJson(15))
    setJson("graticule5", graticuleJson(5))

    setJson(
        "borders",
        d.bordersJson ?: """{"type":"FeatureCollection","features":[]}""",
    )

    setJson(
        "country-labels",
        countryLabelsJson(d.countries.values),
    )

    getLayer("borders-fallback")?.setProperties(
        PropertyFactory.visibility(
            if (d.bordersJson == null) Property.VISIBLE else Property.NONE,
        ),
    )
}

private const val EMPTY_FC = """{"type":"FeatureCollection","features":[]}"""

private val CITY_TYPE_FILTERS: Map<String, Expression> = mapOf(
    "cities-capital" to Expression.eq(Expression.get("type"), Expression.literal("capital")),
    "cities-major" to Expression.eq(Expression.get("type"), Expression.literal("major_city")),
    "cities-minor" to Expression.all(
        Expression.neq(Expression.get("type"), Expression.literal("capital")),
        Expression.neq(Expression.get("type"), Expression.literal("major_city")),
    ),
)

private fun Style.applyCityScope(countryId: String?, showAll: Boolean) {
    val scope: Expression = when {
        showAll -> Expression.literal(true)
        countryId != null -> Expression.eq(Expression.get("country_id"), Expression.literal(countryId))
        else -> Expression.literal(false)
    }
    for ((layerId, typeFilter) in CITY_TYPE_FILTERS) setFilter(layerId, Expression.all(typeFilter, scope))
}

private fun Style.applyCountryHighlight(data: MapData, palette: MapPalette, countryId: String?) {
    setJson("selected", countryId?.let { data.countryFeatureJson[it] } ?: EMPTY_FC)
    val color = palette.color(countryId).toInt()
    getLayer("sel-fill")?.setProperties(
        PropertyFactory.fillColor(color),
        PropertyFactory.fillOpacity(0.2f),
    )
    getLayer("sel-line")?.setProperties(PropertyFactory.lineColor(color))
}

private fun Style.setFilter(
    layerId: String,
    filter: Expression,
) {
    when (val layer = getLayer(layerId)) {
        is FillLayer -> layer.setFilter(filter)
        is LineLayer -> layer.setFilter(filter)
        is CircleLayer -> layer.setFilter(filter)
        is SymbolLayer -> layer.setFilter(filter)
        else -> Unit
    }
}

private fun graticuleJson(step: Int): String {
    val sb = StringBuilder("""{"type":"FeatureCollection","features":[""")
    var first = true

    fun line(coords: String) {
        if (!first) sb.append(',')
        first = false
        sb.append("""{"type":"Feature","properties":{},"geometry":{"type":"LineString","coordinates":$coords}}""")
    }
    for (lon in -180..180 step step) line("[[$lon,-80],[$lon,80]]")
    for (lat in -75..75 step step) line("[[-180,$lat],[180,$lat]]")
    return sb.append("]}").toString()
}

/** Generates a repeating paper texture */
private fun noiseBitmap(size: Int = 256): Bitmap {
    val rnd = Random(7)
    val px = IntArray(size * size) { android.graphics.Color.argb(rnd.nextInt(0, 16), 43, 33, 24) }
    return Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888)
}
