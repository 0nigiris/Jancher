package io.jancher.launcher.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.jancher.launcher.data.ClockStyle
import io.jancher.launcher.data.ClockWords
import io.jancher.launcher.designsystem.WallpaperType
import java.time.LocalDateTime
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

// Цифры одной ширины: иначе время «дышит» при каждой смене минуты.
private val thin = WallpaperType.clock.copy(fontFeatureSettings = "tnum")
private val bold = thin.copy(fontWeight = FontWeight.SemiBold)

@Composable
internal fun TimeFace(style: ClockStyle, now: LocalDateTime, is24: Boolean, color: Color, accent: Color? = null) {
    val hour = if (is24) now.hour else (now.hour + 11) % 12 + 1
    val hh = if (is24) "%02d".format(hour) else hour.toString()
    val mm = "%02d".format(now.minute)
    when (style) {
        ClockStyle.THIN -> Text("$hh:$mm", style = thin, color = color, maxLines = 1, softWrap = false)
        ClockStyle.BOLD -> Text("$hh:$mm", style = bold.copy(fontSize = 88.sp), color = color, maxLines = 1, softWrap = false)
        ClockStyle.COMPACT -> Text(
            "$hh:$mm",
            style = bold.copy(fontSize = 46.sp, lineHeight = 52.sp, letterSpacing = (-1).sp),
            color = color, maxLines = 1, softWrap = false,
        )
        ClockStyle.STACKED -> Column(Modifier.padding(bottom = 10.dp)) {
            val big = bold.copy(fontSize = 118.sp, lineHeight = 104.sp, letterSpacing = (-5).sp)
            Text(hh, style = big, color = color)
            Text(mm, style = big, color = color.copy(alpha = 0.62f))
        }
        ClockStyle.OUTLINE -> Text(
            "$hh:$mm",
            style = bold.copy(fontSize = 90.sp, drawStyle = Stroke(width = 5f), shadow = null),
            color = color, maxLines = 1, softWrap = false,
        )
        ClockStyle.WORDS -> {
            val (h, m) = ClockWords.of(hour, now.minute, Locale.getDefault().language == "ru")
            Column(Modifier.padding(bottom = 10.dp)) {
                val words = thin.copy(fontSize = 34.sp, lineHeight = 40.sp, letterSpacing = (-0.8).sp)
                Text(h, style = words.copy(fontWeight = FontWeight.SemiBold), color = color)
                Text(m, style = words, color = color)
            }
        }
        ClockStyle.DAY -> Column(Modifier.width(250.dp).padding(bottom = 12.dp)) {
            Text("$hh:$mm", style = thin.copy(fontSize = 72.sp, lineHeight = 78.sp), color = color, maxLines = 1, softWrap = false)
            Box(
                Modifier.padding(top = 4.dp).fillMaxWidth().height(6.dp)
                    .clip(RoundedCornerShape(3.dp)).background(color.copy(alpha = 0.28f)),
            ) {
                Box(
                    Modifier.fillMaxWidth(((now.hour * 60 + now.minute) / 1440f).coerceAtLeast(0.02f)).height(6.dp)
                        .clip(RoundedCornerShape(3.dp)).background(color),
                )
            }
        }
        ClockStyle.FLIP -> Row(
            Modifier.padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FlipCard(hh, color)
            FlipCard(mm, color)
        }
        ClockStyle.DIGITAL -> Canvas(Modifier.padding(vertical = 12.dp).size(228.dp, 80.dp)) { segments("$hh:$mm", color) }
        ClockStyle.DOTS -> Canvas(Modifier.padding(vertical = 12.dp).size(265.dp, 74.dp)) { dots("$hh:$mm", color, accent) }
        ClockStyle.ANALOG -> Canvas(Modifier.padding(vertical = 10.dp).size(168.dp)) { dial(now, color, null) }
        ClockStyle.ANALOG_NUMBERS -> {
            val measurer = rememberTextMeasurer()
            Canvas(Modifier.padding(vertical = 10.dp).size(176.dp)) { dial(now, color, measurer) }
        }
    }
}

@Composable
private fun FlipCard(text: String, color: Color) {
    Box(
        Modifier.size(112.dp, 104.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xCC17171A)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = bold.copy(fontSize = 76.sp, lineHeight = 80.sp, letterSpacing = (-2).sp, shadow = null),
            color = color,
            maxLines = 1,
        )
        Box(Modifier.fillMaxWidth().height(2.dp).background(Color(0xE6000000)))
    }
}

/** Какие из семи сегментов горят: верх, верх-право, низ-право, низ, низ-лево, верх-лево, середина. */
private val SEGMENTS = listOf(0x3F, 0x06, 0x5B, 0x4F, 0x66, 0x6D, 0x7D, 0x07, 0x7F, 0x6F)

private fun DrawScope.segments(text: String, color: Color) {
    val h = size.height
    val w = h * 0.54f
    val t = h * 0.115f
    var x = 0f
    for (c in text) {
        if (c == ':') {
            drawRect(color, Offset(x, h * 0.3f), Size(t, t))
            drawRect(color, Offset(x, h * 0.62f), Size(t, t))
            x += t + h * 0.14f
            continue
        }
        val mask = SEGMENTS[c.digitToInt()]
        val half = h / 2
        val g = t * 0.16f
        fun horizontal(y: Float, bit: Int) = segment(
            if (mask shr bit and 1 == 1) color else color.copy(alpha = 0.1f),
            Offset(x + t / 2 + g, y), Offset(x + w - t / 2 - g, y), t,
        )
        fun vertical(cx: Float, top: Float, bit: Int) = segment(
            if (mask shr bit and 1 == 1) color else color.copy(alpha = 0.1f),
            Offset(cx, top + t / 2 + g), Offset(cx, top + half - t / 2 + t / 2 - g), t,
        )
        horizontal(t / 2, 0)
        vertical(x + w - t / 2, 0f, 1)
        vertical(x + w - t / 2, half - t / 2, 2)
        horizontal(h - t / 2, 3)
        vertical(x + t / 2, half - t / 2, 4)
        vertical(x + t / 2, 0f, 5)
        horizontal(half, 6)
        x += w + h * 0.14f
    }
}

/** Сегмент с заострёнными концами, как на настоящем индикаторе. */
private fun DrawScope.segment(color: Color, from: Offset, to: Offset, t: Float) {
    val r = t / 2
    val path = Path()
    if (from.y == to.y) {
        path.moveTo(from.x, from.y); path.lineTo(from.x + r, from.y - r); path.lineTo(to.x - r, to.y - r)
        path.lineTo(to.x, to.y); path.lineTo(to.x - r, to.y + r); path.lineTo(from.x + r, from.y + r)
    } else {
        path.moveTo(from.x, from.y); path.lineTo(from.x + r, from.y + r); path.lineTo(to.x + r, to.y - r)
        path.lineTo(to.x, to.y); path.lineTo(to.x - r, to.y - r); path.lineTo(from.x - r, from.y + r)
    }
    path.close()
    drawPath(path, color)
}

/** Матрица 5×7, строка — пять бит. */
private val DOT_DIGITS = listOf(
    intArrayOf(14, 17, 17, 17, 17, 17, 14), intArrayOf(4, 12, 4, 4, 4, 4, 14),
    intArrayOf(14, 17, 1, 2, 4, 8, 31), intArrayOf(31, 2, 4, 2, 1, 17, 14),
    intArrayOf(2, 6, 10, 18, 31, 2, 2), intArrayOf(31, 16, 30, 1, 1, 17, 14),
    intArrayOf(6, 8, 16, 30, 17, 17, 14), intArrayOf(31, 1, 2, 4, 8, 8, 8),
    intArrayOf(14, 17, 17, 14, 17, 17, 14), intArrayOf(14, 17, 17, 15, 1, 2, 12),
)

private fun DrawScope.dots(text: String, color: Color, accent: Color?) {
    val step = size.height / 7
    val r = step * 0.4f
    var column = 0
    for (c in text) {
        if (c == ':') {
            listOf(2, 4).forEach { drawCircle(accent ?: color, r, Offset((column + 0.5f) * step, (it + 0.5f) * step)) }
            column += 2
            continue
        }
        DOT_DIGITS[c.digitToInt()].forEachIndexed { row, bits ->
            for (i in 0 until 5) {
                val at = Offset((column + i + 0.5f) * step, (row + 0.5f) * step)
                if (bits shr (4 - i) and 1 == 1) {
                    drawCircle(color, r, at)
                } else if (accent != null) {
                    // Погасшие точки матрицы видны только на плитке: на обоях это был бы шум.
                    drawCircle(color.copy(alpha = 0.14f), r * 0.32f, at)
                }
            }
        }
        column += 6
    }
}

private fun DrawScope.dial(now: LocalDateTime, color: Color, numbers: TextMeasurer?) {
    val r = size.minDimension / 2
    fun at(turn: Float, radius: Float): Offset {
        val a = Math.toRadians(turn * 360.0 - 90.0)
        return Offset(center.x + radius * cos(a).toFloat(), center.y + radius * sin(a).toFloat())
    }
    // Подложка держит стрелки видимыми на пёстрых обоях.
    drawCircle(Color.Black.copy(alpha = 0.22f), r)
    if (numbers == null) {
        for (i in 0 until 12) {
            val main = i % 3 == 0
            drawLine(
                color.copy(alpha = if (main) 1f else 0.5f),
                at(i / 12f, r * if (main) 0.8f else 0.86f), at(i / 12f, r * 0.93f),
                (if (main) 3.dp else 2.dp).toPx(), StrokeCap.Round,
            )
        }
    } else {
        for (i in 1..12) {
            val text = numbers.measure(
                i.toString(),
                WallpaperType.app.copy(color = color, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, shadow = null),
            )
            val p = at(i / 12f, r * 0.8f)
            drawText(text, topLeft = Offset(p.x - text.size.width / 2f, p.y - text.size.height / 2f))
        }
    }
    drawLine(color, center, at((now.hour % 12 + now.minute / 60f) / 12f, r * 0.46f), 6.dp.toPx(), StrokeCap.Round)
    drawLine(color, center, at(now.minute / 60f, r * if (numbers == null) 0.74f else 0.64f), 3.5.dp.toPx(), StrokeCap.Round)
    drawCircle(color, 6.dp.toPx())
    drawCircle(Color.Black.copy(alpha = 0.7f), 2.dp.toPx())
}
