package com.znova.presentation.ui.map

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.random.Random

internal val LocalTheme = staticCompositionLocalOf { PackTheme() }

internal val theme: PackTheme
    @Composable get() = LocalTheme.current

internal val LocalTint = staticCompositionLocalOf { Color(0xFFB23A30) }

internal val tint: Color
    @Composable get() = LocalTint.current

internal fun Color.readable(dark: Color): Color = if (luminance() > 0.5f) dark else Color.White

internal val CutShape = CutCornerShape(topEnd = 14.dp, bottomStart = 14.dp)
internal val TagShape = CutCornerShape(topStart = 8.dp, bottomEnd = 8.dp)

internal class ParallelogramShape(private val skew: Dp = 10.dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val s = with(density) { skew.toPx() }
        val p = Path().apply {
            moveTo(s, 0f)
            lineTo(size.width, 0f)
            lineTo(size.width - s, size.height)
            lineTo(0f, size.height)
            close()
        }
        return Outline.Generic(p)
    }
}

internal val SkewShape = ParallelogramShape()

internal class DeckleShape(
    private val seed: Int = 11,
    private val tooth: Dp = 5.dp,
    private val step: Dp = 16.dp,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val t = with(density) { tooth.toPx() }
        val st = with(density) { step.toPx() }
        val rnd = Random(seed)
        val n = (size.height / st).toInt().coerceAtLeast(1)
        val p = Path().apply {
            moveTo(0f, 0f)
            lineTo(size.width - t, 0f)
            for (i in 1 until n) lineTo(size.width - t * rnd.nextFloat(), size.height * i / n)
            lineTo(size.width - t, size.height)
            lineTo(0f, size.height)
            close()
        }
        return Outline.Generic(p)
    }
}

internal fun Modifier.solidShadow(
    color: Color,
    offset: Dp = 4.dp,
    shape: Shape = RectangleShape,
): Modifier =
    drawBehind {
        val o = offset.toPx()
        val outline = shape.createOutline(size, layoutDirection, this)
        translate(o, o) { drawOutline(outline, color) }
    }

internal fun Modifier.hardShadow(color: Color, offset: Dp = 3.dp): Modifier = solidShadow(color, offset)

internal fun Modifier.hatch(color: Color, step: Dp = 14.dp, width: Dp = 2.dp): Modifier =
    drawWithCache {
        val st = step.toPx()
        val w = width.toPx()
        onDrawBehind {
            clipRect {
                var x = -size.height
                while (x < size.width) {
                    drawLine(color, Offset(x, size.height), Offset(x + size.height, 0f), w)
                    x += st
                }
            }
        }
    }

internal fun Modifier.halftone(
    color: Color,
    step: Dp = 10.dp,
    maxRadius: Dp = 2.6.dp,
): Modifier =
    drawWithCache {
        val st = step.toPx()
        val mr = maxRadius.toPx()
        onDrawBehind {
            var row = 0
            var y = st / 2
            while (y < size.height) {
                val r = mr * (1f - y / size.height)
                if (r > 0.4f) {
                    var x = if (row % 2 == 0) st / 2 else st
                    while (x < size.width) {
                        drawCircle(color, r, Offset(x, y))
                        x += st
                    }
                }
                y += st * 0.87f
                row++
            }
        }
    }

private val grainBitmap: ImageBitmap by lazy {
    val n = 128
    val rnd = Random(7)
    val px = IntArray(n * n) {
        val a = if (rnd.nextInt(220) == 0) rnd.nextInt(40, 80) else rnd.nextInt(0, 22)
        android.graphics.Color.argb(a, 43, 33, 24)
    }
    Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888).asImageBitmap()
}

internal fun Modifier.paperGrain(alpha: Float = 0.8f): Modifier =
    drawWithCache {
        val brush = ShaderBrush(ImageShader(grainBitmap, TileMode.Repeated, TileMode.Repeated))
        onDrawBehind { drawRect(brush, alpha = alpha) }
    }

internal enum class Glyph { OVERVIEW, CONDITIONS, PLACES, BACK }

@Composable
internal fun GlyphIcon(glyph: Glyph, color: Color, modifier: Modifier = Modifier.size(26.dp)) {
    Canvas(modifier) {
        val s = size.minDimension
        val stroke = Stroke(width = s * 0.11f, cap = StrokeCap.Square, join = StrokeJoin.Miter)
        when (glyph) {
            Glyph.OVERVIEW -> {
                val p = Path().apply {
                    moveTo(s / 2, s * 0.06f)
                    lineTo(s * 0.94f, s / 2)
                    lineTo(s / 2, s * 0.94f)
                    lineTo(s * 0.06f, s / 2)
                    close()
                }
                drawPath(p, color, style = stroke)
                drawCircle(color, s * 0.13f, Offset(s / 2, s / 2))
            }

            Glyph.CONDITIONS -> {
                val w = s * 0.22f
                val hs = floatArrayOf(0.45f, 0.95f, 0.7f)
                hs.forEachIndexed { i, h ->
                    drawRect(color, Offset(s * 0.06f + i * (w + s * 0.1f), s * (1f - h)), Size(w, s * h))
                }
            }

            Glyph.PLACES -> {
                drawLine(color, Offset(s * 0.22f, s * 0.05f), Offset(s * 0.22f, s * 0.95f), s * 0.11f)
                val flag = Path().apply {
                    moveTo(s * 0.22f, s * 0.12f)
                    lineTo(s * 0.92f, s * 0.34f)
                    lineTo(s * 0.22f, s * 0.58f)
                    close()
                }
                drawPath(flag, color)
            }

            Glyph.BACK -> {
                val p = Path().apply {
                    moveTo(s * 0.68f, s * 0.12f)
                    lineTo(s * 0.26f, s * 0.5f)
                    lineTo(s * 0.68f, s * 0.88f)
                }
                drawPath(p, color, style = stroke)
            }
        }
    }
}

@Composable
internal fun Label(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    size: TextUnit = 12.sp,
) {
    Text(
        text.uppercase(),
        modifier = modifier,
        color = color,
        fontFamily = theme.labelFont,
        fontWeight = FontWeight.Bold,
        fontSize = size,
        letterSpacing = 1.4.sp,
    )
}

@Composable
internal fun Body(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    size: TextUnit = 15.sp,
    italic: Boolean = false,
) {
    Text(
        text,
        modifier = modifier,
        color = color,
        fontFamily = theme.bodyFont,
        fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
        fontSize = size,
        lineHeight = size * 1.3f,
    )
}

@Composable
internal fun DashedLine(modifier: Modifier = Modifier) {
    val color = theme.ink.copy(alpha = 0.35f)
    Box(
        modifier
            .height(1.dp)
            .drawBehind {
                drawLine(
                    color, Offset(0f, 0f), Offset(size.width, 0f),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)),
                )
            },
    )
}

@Composable
internal fun TickRule(modifier: Modifier = Modifier) {
    val c = theme.ink.copy(alpha = 0.55f)
    Box(
        modifier
            .height(9.dp)
            .drawWithCache {
                val step = 5.dp.toPx()
                val w = 1.dp.toPx()
                onDrawBehind {
                    var x = 0f
                    var i = 0
                    while (x <= size.width) {
                        val h = if (i % 5 == 0) size.height else size.height * 0.45f
                        drawLine(c, Offset(x, size.height), Offset(x, size.height - h), w)
                        x += step
                        i++
                    }
                }
            },
    )
}

@Composable
internal fun DossierDivider() {
    DashedLine(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
    )
}

@Composable
internal fun DossierCard(
    modifier: Modifier = Modifier,
    body: @Composable ColumnScope.() -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .solidShadow(theme.ink, 4.dp)
            .background(theme.card)
            .paperGrain(0.5f)
            .border(2.dp, theme.ink)
            .then(modifier)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        content = body,
    )
}

@Composable
internal fun Section(title: String, body: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                Modifier
                    .size(10.dp)
                    .rotate(45f)
                    .background(tint)
                    .border(1.5.dp, theme.ink)
            )
            Label(title, theme.ink, size = 13.sp)
            TickRule(Modifier.weight(1f))
        }
        body()
    }
}

@Composable
internal fun VerdictCard(
    title: String,
    text: String,
    color: Color,
    badge: String?,
    modifier: Modifier = Modifier,
) {
    val onColor = color.readable(theme.ink)
    Column(
        modifier
            .solidShadow(theme.ink, 4.dp)
            .background(theme.card)
            .paperGrain(0.5f)
            .border(2.dp, theme.ink),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .background(color)
                .hatch(Color.Black.copy(alpha = 0.12f), 10.dp, 2.dp)
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Label(title, onColor, Modifier.weight(1f), size = 11.sp)
            badge?.let { Label(it, onColor, size = 13.sp) }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(theme.ink)
        )
        Text(
            text,
            color = theme.ink,
            fontFamily = theme.titleFont,
            fontWeight = FontWeight.Bold,
            fontSize = 17.sp,
            lineHeight = 20.sp,
            modifier = Modifier.padding(10.dp),
        )
    }
}

@Composable
internal fun DossierChip(text: String, color: Color) {
    val neutral = color == theme.ink
    Row(
        Modifier
            .solidShadow(theme.ink, 2.dp, TagShape)
            .background(theme.card, TagShape)
            .border(2.dp, theme.ink, TagShape)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(
            Modifier
                .size(8.dp)
                .rotate(45f)
                .background(if (neutral) tint else color)
        )
        Body(text, theme.ink, size = 14.sp)
    }
}

@Composable
internal fun ScoreBadge(value: Int, color: Color) {
    Box(
        Modifier
            .size(38.dp)
            .solidShadow(theme.ink, 3.dp, TagShape)
            .background(color, TagShape)
            .border(2.dp, theme.ink, TagShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (value > 0) "+$value" else "$value",
            color = color.readable(theme.ink),
            fontFamily = theme.labelFont,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
        )
    }
}

@Composable
internal fun SegmentBar(
    value: Int,
    max: Int,
    color: Color,
    modifier: Modifier = Modifier
        .width(110.dp)
        .height(14.dp),
) {
    val ink = theme.ink
    Canvas(modifier) {
        val gap = 3.dp.toPx()
        val w = (size.width - gap * (max - 1)) / max
        val sw = 1.5.dp.toPx()
        repeat(max) { i ->
            val x = i * (w + gap)
            drawRect(
                if (i < abs(value)) color else ink.copy(alpha = 0.10f),
                Offset(x, 0f), Size(w, size.height),
            )
            drawRect(ink, Offset(x, 0f), Size(w, size.height), style = Stroke(sw))
        }
    }
}
