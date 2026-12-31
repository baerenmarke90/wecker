// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.wecker.ui

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import de.reiswienudel.optik.OptikType
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.sin
import kotlin.math.tan
import kotlinx.coroutines.delay

/** Der Himmel zu einer Uhrzeit. Hier wird nur gerechnet. Minuten zählen ab Mitternacht. */
object Sky {
    const val DAY = 1440f

    /** Auf- und Untergang der Sonne. */
    data class Sun(val rise: Float, val set: Float)

    /** Drei Farben von oben nach unten. */
    data class Colors(val top: Color, val middle: Color, val bottom: Color)

    // Farben eines Himmels, darum eigene Werte. Oben und in der Mitte dunkel genug für weiße Schrift.
    private val NIGHT = Colors(Color(0xFF080C20), Color(0xFF1A2450), Color(0xFF3A4078))
    private val DAWN = Colors(Color(0xFF33407A), Color(0xFFA24C66), Color(0xFFFFB07A))
    private val NOON = Colors(Color(0xFF1F5593), Color(0xFF3270B2), Color(0xFF8FBEE6))
    private val DUSK = Colors(Color(0xFF1C2754), Color(0xFF70497F), Color(0xFFE9785F))

    /** Ohne Standort: in Europa nach dem Tag im Jahr auf 50° Nord, sonst sechs und achtzehn Uhr. Es ist Schmuck, keine Angabe. */
    fun sun(date: LocalDate, zone: ZoneId): Sun {
        val summer = if (zone.rules.isDaylightSavings(date.atTime(12, 0).atZone(zone).toInstant())) 60f else 0f
        if (!zone.id.startsWith("Europe/")) return Sun(360f + summer, 1080f + summer)
        val tilt = Math.toRadians(23.44) * sin(2 * PI * (284 + date.dayOfYear) / 365)
        val half = (acos((-tan(Math.toRadians(50.0)) * tan(tilt)).coerceIn(-1.0, 1.0)) / PI * DAY / 2).toFloat() + 5
        return Sun(740 + summer - half, 740 + summer + half)
    }

    fun minute(at: Long, zone: ZoneId): Float = Instant.ofEpochMilli(at).atZone(zone).toLocalTime().toSecondOfDay() / 60f

    fun isDay(minute: Float, sun: Sun) = minute >= sun.rise && minute < sun.set

    fun colors(minute: Float, sun: Sun): Colors {
        val stops = listOf(sun.rise - 100 to NIGHT, sun.rise - 5 to DAWN, sun.rise + 75 to NOON, sun.set - 75 to NOON, sun.set + 10 to DUSK, sun.set + 110 to NIGHT)
        val i = stops.indexOfLast { it.first <= minute }
        if (i < 0 || i == stops.lastIndex) return NIGHT
        val (from, a) = stops[i]; val (to, b) = stops[i + 1]
        val part = (minute - from) / (to - from)
        return Colors(lerp(a.top, b.top, part), lerp(a.middle, b.middle, part), lerp(a.bottom, b.bottom, part))
    }

    /** Wie dunkel es ist, für die Sterne: 0 am Tag, 1 in der Nacht. */
    fun darkness(minute: Float, sun: Sun): Float = if (isDay(minute, sun)) 0f else (minOf(abs(minute - sun.rise), abs(minute - sun.set), DAY - abs(minute - sun.rise), DAY - abs(minute - sun.set)) / 90f).coerceIn(0f, 1f)

    /** Der Ort auf der Bahn, 0 bis 1 von links: erst die Nacht, dann der Tag. */
    fun along(minute: Float, sun: Sun): Float = ((minute - sun.set + DAY) % DAY) / DAY

    /** Die Höhe dort, 0 am Horizont und 1 am höchsten Punkt. */
    fun height(along: Float, sun: Sun): Float {
        val night = ((sun.rise - sun.set + DAY) % DAY) / DAY
        return sin(PI.toFloat() * if (along < night) along / night else (along - night) / (1 - night)).coerceAtLeast(0f)
    }

    /** Die Wecker der nächsten 24 Stunden als Minuten, der nächste zuerst. */
    fun marks(triggers: List<Long>, now: Long, zone: ZoneId): List<Float> = triggers.filter { it - now in 0..86_400_000L }.sorted().map { minute(it, zone) }.distinct().take(5)
}

private val SunColor = Color(0xFFFFD27A) // Sonne
private val MoonColor = Color(0xFFF3F0E4) // Mond
private val Hill = Color(0xFF141C3C) // Hügel im Gegenlicht
private val Mark = Color(0xFFFF8A5C) // Wecker auf der Bahn, wie am App-Symbol

/** Der gemalte Himmel zur Zeit [now]. Mit [path] ziehen Sonne und Mond ihre Bahn, [marks] sind die Wecker darauf. Ohne steht das Gestirn mit [still] rechts am Himmel. Für TalkBack ist er nicht da. */
@Composable
fun SkyBackdrop(now: Long, modifier: Modifier = Modifier, path: Boolean = false, still: Boolean = false, marks: List<Float> = emptyList(), zone: ZoneId = ZoneId.systemDefault()) {
    val minute = Sky.minute(now, zone)
    val sun = remember(now / 3_600_000, zone) { Sky.sun(Instant.ofEpochMilli(now).atZone(zone).toLocalDate(), zone) }
    val dark = Sky.darkness(minute, sun)
    val measurer = rememberTextMeasurer()
    val context = LocalContext.current
    val names = remember(marks) { marks.map { TimeTexts.time(context, it.toInt()) } }
    // Beim Öffnen steigt das Gestirn einmal auf seinen Platz.
    val rise = remember { Animatable(0f) }
    LaunchedEffect(Unit) { rise.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }
    Box(modifier) {
        val colors = Sky.colors(minute, sun)
        Canvas(Modifier.fillMaxSize()) { drawRect(Brush.verticalGradient(0f to colors.top, 0.55f to colors.middle, 1f to colors.bottom)) }
        if (dark > 0f) Stars(dark)
        Canvas(Modifier.fillMaxSize()) {
            val horizon = size.height - 82.dp.toPx()
            val arc = 76.dp.toPx()
            val inset = 24.dp.toPx()
            fun at(along: Float) = Offset(inset + (size.width - 2 * inset) * along, horizon - arc * Sky.height(along, sun))
            if (path) {
                val line = Path().apply { for (i in 0..96) at(i / 96f).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } }
                drawPath(line, Color.White.copy(alpha = 0.45f), style = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.1f, 7.dp.toPx()))))
            }
            hills(colors)
            if (path) {
                val here = Sky.along(minute, sun)
                val place = at(here)
                marks(marks.map { at(Sky.along(it, sun)) }, names, measurer, place)
                body(Offset(place.x, horizon + 30.dp.toPx() + (place.y - horizon - 30.dp.toPx()) * rise.value), Sky.isDay(minute, sun), rise.value)
            } else if (still) {
                val place = Offset(size.width - 56.dp.toPx(), size.height * 0.56f)
                body(Offset(place.x, place.y + 40.dp.toPx() * (1 - rise.value)), Sky.isDay(minute, sun), rise.value)
            }
        }
    }
}

/** Sterne, die ganz langsam funkeln. Zehn Bilder in der Sekunde reichen dafür und schonen den Akku. Ohne Animationen am Handy stehen sie still. */
@Composable
private fun Stars(dark: Float) {
    val owner = LocalLifecycleOwner.current
    val phase by produceState(0f, owner) {
        if (coroutineContext[MotionDurationScale]?.scaleFactor == 0f) return@produceState
        owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                value = SystemClock.uptimeMillis() % 9000 / 9000f
                delay(100)
            }
        }
    }
    Canvas(Modifier.fillMaxSize()) {
        for (i in 0 until 38) {
            // Immer dieselben Plätze, über die Fläche gestreut.
            val x = (i * 0.618034f) % 1f; val y = (i * 0.381966f + i * i * 0.0137f) % 1f
            val glow = 0.55f + 0.45f * sin(2 * PI.toFloat() * (phase * (1 + i % 3) + i * 0.21f))
            drawCircle(Color.White.copy(alpha = dark * glow * (0.35f + 0.12f * (i % 5))), (0.8f + 0.35f * (i % 3)).dp.toPx(), Offset(size.width * x, size.height * 0.72f * y))
        }
    }
}

private fun DrawScope.hills(colors: Sky.Colors) {
    val w = size.width; val h = size.height
    fun hill(left: Float, crest: Float, dip: Float, right: Float) = Path().apply {
        moveTo(0f, h); lineTo(0f, h - left.dp.toPx())
        cubicTo(w * 0.18f, h - crest.dp.toPx(), w * 0.32f, h - crest.dp.toPx(), w * 0.52f, h - dip.dp.toPx())
        cubicTo(w * 0.7f, h - (dip - 10).dp.toPx(), w * 0.86f, h - right.dp.toPx(), w, h - right.dp.toPx())
        lineTo(w, h); close()
    }
    drawPath(hill(60f, 84f, 58f, 70f), lerp(Hill, colors.middle, 0.45f).copy(alpha = 0.75f))
    drawPath(hill(38f, 58f, 40f, 44f), Hill.copy(alpha = 0.72f))
}

private fun DrawScope.body(at: Offset, day: Boolean, shown: Float) {
    val r = 16.dp.toPx()
    drawCircle(Brush.radialGradient(listOf((if (day) SunColor else Color.White).copy(alpha = 0.38f * shown), Color.Transparent), at, r * 2.9f), r * 2.9f, at)
    if (day) return drawCircle(SunColor.copy(alpha = shown), r, at)
    val full = Path().apply { addOval(Rect(at, r)) }
    val shade = Path().apply { addOval(Rect(at + Offset(r * 0.5f, -r * 0.28f), r * 0.86f)) }
    drawPath(Path().apply { op(full, shade, PathOperation.Difference) }, MoonColor.copy(alpha = shown))
}

/** Punkte mit Uhrzeit. Kommt eine Uhrzeit einer anderen, einem Punkt oder dem Gestirn zu nah, bleibt nur der Punkt. Der nächste Wecker hat Vorrang. */
private fun DrawScope.marks(places: List<Offset>, names: List<String>, measurer: TextMeasurer, body: Offset) {
    val style = OptikType.tiny.copy(color = Color.White, fontWeight = FontWeight(600), fontSize = 12.sp)
    val taken = mutableListOf<Rect>()
    val star = Rect(body, 18.dp.toPx())
    val dots = places.map { Rect(it, 7.dp.toPx()) }
    places.forEachIndexed { i, place ->
        val text = measurer.measure(names[i], style)
        val pad = Size(6.dp.toPx(), 2.dp.toPx())
        val box = Size(text.size.width + 2 * pad.width, text.size.height + 2 * pad.height)
        val left = (place.x - box.width / 2).coerceIn(4.dp.toPx(), size.width - box.width - 4.dp.toPx())
        // Unter dem Punkt, sonst darüber.
        val spot = listOf(place.y + 10.dp.toPx(), place.y - 10.dp.toPx() - box.height).map { Rect(Offset(left, it), box) }.firstOrNull { r -> taken.none { it.overlaps(r) } && !star.overlaps(r) && dots.none { it.overlaps(r) } }
        if (spot != null) {
            taken += spot
            drawRoundRect(Hill.copy(alpha = 0.6f), spot.topLeft, spot.size, CornerRadius(spot.height / 2))
            drawText(text, topLeft = spot.topLeft + Offset(pad.width, pad.height))
        }
    }
    for (place in places.asReversed()) {
        drawCircle(Color.White, 6.5.dp.toPx(), place)
        drawCircle(Mark, 4.5.dp.toPx(), place)
    }
}
