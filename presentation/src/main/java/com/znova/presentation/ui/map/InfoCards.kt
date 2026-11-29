package com.znova.presentation.ui.map

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.znova.engine.content.AxisUi
import com.znova.engine.content.ContentPack
import com.znova.engine.content.FactFormat
import com.znova.engine.content.KindUi
import com.znova.engine.content.PackMapUi
import com.znova.engine.content.PlaceDef
import com.znova.engine.content.Tone
import com.znova.engine.core.PlaceId
import kotlin.math.abs
import kotlin.math.roundToInt

private val LocalMapUi = staticCompositionLocalOf { PackMapUi() }

private val mapUi: PackMapUi
    @Composable get() = LocalMapUi.current

private enum class Tab(val glyph: Glyph) {
    OVERVIEW(Glyph.OVERVIEW),
    CONDITIONS(Glyph.CONDITIONS),
    CHILDREN(Glyph.PLACES),
}

private val PanelShape = DeckleShape()

private data class Dossier(
    val kicker: String,
    val title: String,
    val subtitle: String?,
    val facts: List<Pair<String, String>>,
    val axes: Map<String, Int>,
    val averaged: Boolean,
    val traits: List<String>,
    val localTraits: List<String>,
    val rolledUp: Boolean,
    val children: List<PlaceDef>,
    val childrenTitle: String,
)

@Composable
private fun Tab.title(d: Dossier?): String =
    when (this) {
        Tab.OVERVIEW -> mapUi.text.overview
        Tab.CONDITIONS -> mapUi.text.conditions
        Tab.CHILDREN -> d?.childrenTitle.orEmpty()
    }

@Composable
internal fun InfoSheet(
    placeId: PlaceId,
    content: ContentPack,
    packTheme: PackTheme,
    packMapUi: PackMapUi,
    tint: Color,
    onPickPlace: (PlaceId) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val place = content.places[placeId]
    val dossier = remember(placeId, content, packMapUi) {
        place?.let { buildDossier(it, content, packMapUi) }
    }
    var tab by remember(placeId) { mutableStateOf(Tab.OVERVIEW) }
    val tabs = remember(dossier) {
        Tab.entries.filter { it != Tab.CHILDREN || dossier?.children?.isNotEmpty() == true }
    }

    CompositionLocalProvider(
        LocalTheme provides packTheme,
        LocalMapUi provides packMapUi,
        LocalTint provides tint,
    ) {
        Row(
            modifier
                .solidShadow(Color.Black.copy(alpha = 0.45f), 8.dp, PanelShape)
                .clip(PanelShape)
                .background(packTheme.paper)
                .paperGrain()
                .border(3.dp, packTheme.ink, PanelShape)
                .pointerInput(Unit) { detectTapGestures { } },
        ) {
            Spine(
                tabs = tabs,
                titles = tabs.map { it.title(dossier) },
                selected = tab,
                onSelect = { tab = it },
                onClose = onClose,
            )
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                if (dossier == null) {
                    Label(
                        "${packMapUi.text.notFound}: ${placeId.id}",
                        packTheme.bad,
                        Modifier.padding(16.dp),
                    )
                } else {
                    Header(dossier, tab.title(dossier))
                    key(placeId, tab) {
                        Column(
                            Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(start = 16.dp, end = 20.dp, top = 10.dp, bottom = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            when (tab) {
                                Tab.OVERVIEW -> Overview(dossier)
                                Tab.CONDITIONS -> Conditions(dossier)
                                Tab.CHILDREN -> dossier.children.forEach { c ->
                                    PlaceRow(c) { onPickPlace(c.id) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}


@Composable
private fun Spine(
    tabs: List<Tab>,
    titles: List<String>,
    selected: Tab,
    onSelect: (Tab) -> Unit,
    onClose: () -> Unit,
) {
    val ink = theme.ink
    Column(
        Modifier
            .width(68.dp)
            .fillMaxHeight()
            .background(tint)
            .halftone(Color.Black.copy(alpha = 0.16f))
            .drawBehind {
                val w = 3.dp.toPx()
                drawRect(ink, Offset(size.width - w, 0f), Size(w, size.height))
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(10.dp))
        Box(
            Modifier
                .size(48.dp)
                .solidShadow(Color.Black.copy(alpha = 0.35f), 3.dp, CutShape)
                .background(ink, CutShape)
                .clip(CutShape)
                .clickable(onClick = onClose)
                .semantics { contentDescription = "Back" },
            contentAlignment = Alignment.Center,
        ) {
            GlyphIcon(Glyph.BACK, theme.paper, Modifier.size(24.dp))
        }
        Spacer(Modifier.height(12.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(3.dp)
                .background(ink)
        )

        tabs.forEachIndexed { i, t ->
            val active = t == selected
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(60.dp)
                    .background(if (active) theme.paper else Color.Black.copy(alpha = 0.22f))
                    .drawBehind {
                        val h = 3.dp.toPx()
                        drawRect(ink, Offset(0f, size.height - h), Size(size.width, h))
                    }
                    .selectable(selected = active, role = Role.Tab) { onSelect(t) }
                    .semantics { contentDescription = titles[i] },
                contentAlignment = Alignment.Center,
            ) {
                GlyphIcon(
                    t.glyph,
                    if (active) ink else Color.White.copy(alpha = 0.92f),
                    Modifier.size(28.dp),
                )
                if (active) {
                    Box(
                        Modifier
                            .align(Alignment.CenterStart)
                            .width(5.dp)
                            .fillMaxHeight(0.5f)
                            .background(tint),
                    )
                }
            }
        }
    }
}


@Composable
private fun Header(d: Dossier, tabTitle: String) {
    val skin = theme
    Column(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 20.dp, top = 12.dp, bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Label(
                d.kicker,
                tint.readable(skin.ink),
                Modifier
                    .background(tint, TagShape)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                size = 10.sp,
            )
            d.subtitle?.let {
                Body(
                    it,
                    skin.muted,
                    Modifier.weight(1f),
                    size = 13.sp,
                    italic = true,
                )
            } ?: Spacer(Modifier.weight(1f))
            Label(tabTitle, skin.muted, size = 10.sp)
        }
        Box(
            Modifier
                .fillMaxWidth()
                .rotate(-1f)
                .solidShadow(tint, 4.dp, CutShape)
                .background(skin.ink, CutShape)
                .padding(horizontal = 14.dp, vertical = 6.dp),
        ) {
            Text(
                d.title,
                color = skin.paper,
                fontFamily = skin.titleFont,
                fontWeight = FontWeight.Black,
                fontSize = 30.sp,
                lineHeight = 34.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(shadow = Shadow(tint, Offset(3f, 3f), 0f)),
            )
        }
    }
}


@Composable
private fun Overview(d: Dossier) {
    val skin = theme
    val ui = mapUi
    val text = ui.text
    val ranked = d.axes.entries.filter { it.value != 0 }
    val best = ranked.filter { it.value > 0 }.maxByOrNull { it.value }
    val worst = ranked.filter { it.value < 0 }.minByOrNull { it.value }

    if (best != null || worst != null) {
        Row(
            Modifier.height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            best?.let {
                VerdictCard(
                    text.best, axisUi(it.key, ui).good, skin.good, "+${it.value}",
                    Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
            }
            worst?.let {
                VerdictCard(
                    text.worst, axisUi(it.key, ui).bad, skin.bad, "${it.value}",
                    Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
            }
        }
    }

    if (d.traits.isNotEmpty()) {
        Section(if (d.rolledUp) text.commonTraits else text.traits) { Chips(d.traits) }
    }

    if (d.localTraits.isNotEmpty()) {
        var expanded by remember { mutableStateOf(false) }
        Column {
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
                    .clickable { expanded = !expanded },
                contentAlignment = Alignment.CenterStart,
            ) {
                Label(
                    "${if (expanded) "−" else "+"} ${text.localTraits} (${d.localTraits.size})",
                    skin.accent,
                )
            }
            if (expanded) Chips(d.localTraits)
        }
    }

    if (d.facts.isNotEmpty()) {
        Section(text.facts) {
            DossierCard {
                d.facts.forEachIndexed { i, (name, value) ->
                    if (i > 0) DashedLine(Modifier.fillMaxWidth())
                    Row(Modifier.padding(vertical = 7.dp)) {
                        Label(name, skin.muted, Modifier.width(100.dp), size = 11.sp)
                        Body(value, skin.ink, Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun Conditions(d: Dossier) {
    val skin = theme
    val ui = mapUi
    val text = ui.text
    if (d.averaged) Body(text.averageNote, skin.muted, italic = true, size = 13.sp)

    val sorted = d.axes.entries.sortedByDescending { it.value }
    val positive = sorted.filter { it.value > 0 }
    val negative = sorted.filter { it.value < 0 }.reversed()
    val neutral = sorted.filter { it.value == 0 }

    listOf(text.positive to positive, text.negative to negative)
        .filter { it.second.isNotEmpty() }
        .forEach { (title, items) ->
            Section(title) {
                DossierCard {
                    items.forEachIndexed { i, e ->
                        if (i > 0) DashedLine(Modifier.fillMaxWidth())
                        AxisRow(e.key, e.value)
                    }
                }
            }
        }

    if (neutral.isNotEmpty()) {
        Section(text.neutral) {
            Body(neutral.joinToString(" · ") { axisUi(it.key, ui).label }, skin.muted, size = 14.sp)
        }
    }
    if (sorted.isEmpty()) Body(text.empty, skin.muted)
}

@Composable
private fun AxisRow(key: String, value: Int) {
    val skin = theme
    val info = axisUi(key, mapUi)
    val max = mapUi.axisMax
    val color = if (value > 0) skin.good else skin.bad

    Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ScoreBadge(value, color)
            Label(info.label, skin.ink, Modifier.weight(1f), size = 12.sp)
            SegmentBar(
                value, max, color,
                Modifier
                    .width(110.dp)
                    .height(14.dp)
                    .semantics { contentDescription = "$value of $max" },
            )
        }
        Body(if (value > 0) info.good else info.bad, skin.muted, size = 14.sp)
    }
}

@Composable
private fun VerdictRow(
    title: String,
    text: String,
    color: Color,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(color, CutShape)
            .border(2.dp, theme.ink, CutShape)
            .hatch(Color.Black.copy(alpha = 0.10f), 12.dp, 2.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Label(
            title,
            Color.White.copy(alpha = 0.85f),
            size = 11.sp,
        )

        Text(
            text,
            color = Color.White,
            fontFamily = theme.titleFont,
            fontWeight = FontWeight.Bold,
            fontSize = 19.sp,
            lineHeight = 22.sp,
        )
    }
}


private fun buildDossier(
    place: PlaceDef,
    content: ContentPack,
    ui: PackMapUi,
): Dossier {
    val kind = kindUi(place, ui)
    val children =
        content.places.values
            .filter { it.parent == place.id }
            .sortedWith(compareBy<PlaceDef> { typeRank(it, ui) }.thenBy { it.name })

    val rolledUp = kind.tagsFromChildren && children.isNotEmpty()
    var traits = (place.tags - ui.hiddenTags).sorted()
    var localTraits = emptyList<String>()

    if (rolledUp) {
        val counts = children.flatMap { it.tags - ui.hiddenTags }.groupingBy { it }.eachCount()
        traits =
            counts
                .filter { (_, n) -> children.size == 1 || (n >= 2 && n * 2 >= children.size) }
                .entries
                .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
                .take(6)
                .map { it.key }
        localTraits = (counts.keys - traits.toSet()).sorted()
    }

    val averaged = place.axes.isEmpty() && children.any { it.axes.isNotEmpty() }
    val axes =
        if (!averaged) {
            place.axes
        } else {
            children.flatMap { it.axes.keys }.distinct().associateWith { axis ->
                children.mapNotNull { it.axes[axis] }.average().roundToInt()
            }
        }

    val facts =
        kind.facts.mapNotNull { fact ->
            val raw = place.props[fact.prop]?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val value =
                when (fact.format) {
                    FactFormat.TEXT -> raw
                    FactFormat.HUMANIZE -> humanize(raw)
                    FactFormat.AFTER_COLON -> raw.substringAfter(": ")
                    FactFormat.PLACE_REF -> content.places[PlaceId(fact.refPrefix + raw)]?.name
                }
            value?.let { fact.label to it }
        }

    return Dossier(
        kicker = typeLabel(place, ui),
        title = place.name,
        subtitle =
            kind.subtitleProp?.let { place.props[it] }
                ?: place.parent?.let { content.places[it]?.name },
        facts = facts,
        axes = axes,
        averaged = averaged,
        traits = traits,
        localTraits = localTraits,
        rolledUp = rolledUp,
        children = children,
        childrenTitle = kind.childrenTitle,
    )
}

private fun kindUi(
    place: PlaceDef,
    ui: PackMapUi,
) = ui.kinds[place.kind] ?: KindUi(label = humanize(place.kind))

private fun typeRank(
    place: PlaceDef,
    ui: PackMapUi,
): Int {
    val kind = kindUi(place, ui)
    val type = kind.typeProp?.let { place.props[it] }
    val rank = kind.types.keys.indexOf(type)
    return if (rank < 0) kind.types.size else rank
}

private fun typeLabel(
    place: PlaceDef,
    ui: PackMapUi,
): String {
    val kind = kindUi(place, ui)
    return kind.typeProp?.let { place.props[it] }?.let { kind.types[it] } ?: kind.label
}

private fun axisUi(
    key: String,
    ui: PackMapUi,
) = ui.axes[key] ?: AxisUi(humanize(key), "Poor ${key.replace('_', ' ')}", "Strong ${key.replace('_', ' ')}")

private fun tagLabel(
    tag: String,
    ui: PackMapUi,
) = ui.tags[tag]?.label ?: humanize(tag)

private fun humanize(value: String) = value.replace('_', ' ').replaceFirstChar { it.uppercase() }

@Composable
private fun PlaceRow(
    place: PlaceDef,
    onClick: () -> Unit,
) {
    val skin = theme
    val ui = mapUi
    val strongest =
        place.axes.entries
            .filter { it.value != 0 }
            .maxByOrNull { abs(it.value) }

    DossierCard(Modifier.clickable(onClick = onClick)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Label(typeLabel(place, ui), skin.accent)
                Text(
                    place.name,
                    color = skin.ink,
                    fontFamily = skin.titleFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 22.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                strongest?.let {
                    val info = axisUi(it.key, ui)
                    Body(
                        if (it.value > 0) info.good else info.bad,
                        if (it.value > 0) skin.good else skin.bad,
                        size = 13.sp,
                    )
                }
            }
            Text("→", color = skin.ink, fontSize = 26.sp)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Chips(tags: List<String>) {
    val ui = mapUi
    val skin = theme
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        tags.forEach { tag ->
            val color =
                when (ui.tags[tag]?.tone) {
                    Tone.GOOD -> skin.good
                    Tone.BAD -> skin.bad
                    else -> skin.ink
                }
            DossierChip(tagLabel(tag, ui), color)
        }
    }
}
