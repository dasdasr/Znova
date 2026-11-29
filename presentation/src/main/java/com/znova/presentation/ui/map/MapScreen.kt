package com.znova.presentation.ui.map

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.znova.engine.content.ContentPack
import com.znova.engine.core.PlaceId
import com.znova.original.OriginalScenario
import com.znova.presentation.ui.map.OriginalPresentation.mapUi
import com.znova.presentation.ui.map.OriginalPresentation.theme

@Composable
fun MapScreen(
    modifier: Modifier = Modifier,
    onBack: () -> Unit,
) {
    val context = LocalContext.current.applicationContext

    val packId = OriginalScenario.id
    val presentation = packPresentations[packId]
    val mapAssets = presentation?.map

    val contentPack = remember {
        OriginalScenario.content().pack
    }

    var data by remember {
        mutableStateOf<MapData?>(null)
    }

    var error by remember {
        mutableStateOf<String?>(null)
    }

    LaunchedEffect(context, packId, mapAssets) {
        if (mapAssets == null) {
            error = "Map presentation not found for pack: $packId"
            return@LaunchedEffect
        }

        runCatching {
            MapDataLoader.load(context, mapAssets)
        }.onSuccess {
            data = it
        }.onFailure {
            error = it.stackTraceToString()
        }
    }

    val loadedData = data

    Box(modifier.fillMaxSize()) {
        when {
            loadedData != null && mapAssets != null ->
                MapContent(
                    data = loadedData,
                    content = contentPack,
                    mapAssets = mapAssets,
                    onBack = onBack,
                )

            error != null ->
                Text(error.orEmpty())

            else ->
                CircularProgressIndicator(
                    Modifier.align(Alignment.Center)
                )
        }
    }
}

@Composable
private fun MapContent(
    data: MapData,
    content: ContentPack,
    mapAssets: MapAssets,
    onBack: () -> Unit,
) {
    val state = remember { ZnovaMapState() }
    val selection = state.selection

    val holder = remember { object { var last: MapSelection? = null } }
    if (selection != null) holder.last = selection
    val shown = holder.last

    BackHandler(enabled = selection != null) { state.clearSelection() }

    BoxWithConstraints(Modifier.fillMaxSize().border(2.dp, Ink)) {
        val panelWidth = sheetWidthDp(maxWidth.value).dp

        ZnovaMap(
            data = data,
            palette = mapAssets.palette,
            state = state,
            modifier = Modifier.fillMaxSize(),
        )

        Column(
            Modifier.align(Alignment.TopStart).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            StampButton("<", onBack)
            StampButton("+", { state.zoomBy(1.0) })
            StampButton("-", { state.zoomBy(-1.0) })
        }

        StampButton(
            "CITIES",
            { state.showAllCities = !state.showAllCities },
            active = state.showAllCities,
            modifier = Modifier.align(Alignment.TopEnd).padding(12.dp),
        )

        AnimatedVisibility(
            visible = selection != null,
            modifier = Modifier.align(Alignment.CenterStart),
            enter = slideInHorizontally { -it },
            exit = slideOutHorizontally { -it },
        ) {
            shown?.let { selected ->
                InfoSheet(
                    placeId = when (selected) {
                        is MapSelection.Country -> PlaceId("country:${selected.info.id}")
                        is MapSelection.City -> PlaceId("city:${selected.info.id}")
                    },
                    content = content,
                    packTheme = theme,
                    packMapUi = mapUi,
                    tint = Color(mapAssets.palette.color(selected.countryId)),
                    onPickPlace = { id ->
                        data.citiesById[id.id.removePrefix("city:")]?.let(state::selectCity)
                    },
                    onClose = state::clearSelection,
                    modifier = Modifier.width(panelWidth).fillMaxHeight(),
                )
            }
        }
    }
}

private val KeyShape = CutCornerShape(topEnd = 10.dp, bottomStart = 10.dp)

@Composable
internal fun StampButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
) {
    Box(
        modifier
            .defaultMinSize(minWidth = 52.dp, minHeight = 52.dp)
            .solidShadow(Ink, 4.dp, KeyShape)
            .clip(KeyShape)
            .background(if (active) Ink else Paper)
            .border(3.dp, Ink, KeyShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (active) Paper else Ink,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp,
        )
    }
}
