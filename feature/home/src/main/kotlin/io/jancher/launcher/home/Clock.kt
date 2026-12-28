package io.jancher.launcher.home

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.provider.AlarmClock
import android.text.format.DateFormat
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Density
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleStartEffect
import io.jancher.launcher.data.ClockSettings
import io.jancher.launcher.data.ClockStyle
import io.jancher.launcher.designsystem.WallpaperType
import io.jancher.launcher.designsystem.springPress
import io.jancher.launcher.model.COLOR_FROM_WALLPAPER
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Часы главного экрана. Нажатие на время открывает будильники, на дату —
 * календарь, долгое нажатие — настройки.
 */
@Composable
fun Clock(
    settings: ClockSettings,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    centered: Boolean = false,
    accent: Color? = null,
) {
    val context = LocalContext.current
    val now = rememberNow()

    fun open(intent: Intent) {
        runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    ClockFace(
        settings = settings,
        now = now,
        modifier = modifier,
        centered = centered,
        accent = accent,
        timeModifier = Modifier.springPress(
            onClick = { open(Intent(AlarmClock.ACTION_SHOW_ALARMS)) },
            onLongClick = onLongClick,
        ),
        dateModifier = Modifier.springPress(
            onClick = {
                open(Intent(Intent.ACTION_VIEW, "content://com.android.calendar/time/${System.currentTimeMillis()}".toUri()))
            },
            onLongClick = onLongClick,
        ),
    )
}

/** Часы в выбранном стиле, без действий: они же — образцы в настройках. */
@Composable
fun ClockFace(
    settings: ClockSettings,
    now: LocalDateTime,
    modifier: Modifier = Modifier,
    timeModifier: Modifier = Modifier,
    dateModifier: Modifier = Modifier,
    previewScale: Float = 1f,
    centered: Boolean = false,
    /** Второй цвет для циферблатов, у которых он есть; задан — часы стоят на плитке, а не на обоях. */
    accent: Color? = null,
) {
    val context = LocalContext.current
    val locale = Locale.getDefault()
    val is24 = DateFormat.is24HourFormat(context)
    val dateFormat = remember(locale) {
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM"), locale)
    }
    val color = resolveColor(settings.color)
    val spoken = remember(now, is24) { now.format(DateTimeFormatter.ofPattern(if (is24) "HH:mm" else "h:mm a", locale)) }

    // Размер меняется плотностью, поэтому масштабируются и шрифты, и рисованные
    // циферблаты. Системный размер шрифта не добавляется: часы и так крупные,
    // а при двойном увеличении они не поместились бы в строку.
    val density = LocalDensity.current
    val factor = settings.scale.coerceIn(0.5f, 1.3f) * previewScale
    CompositionLocalProvider(LocalDensity provides Density(density.density * factor, 1f)) {
        Column(modifier, horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start) {
            val date = @Composable {
                if (settings.showDate) {
                    Text(
                        text = now.format(dateFormat).replaceFirstChar { it.titlecase(locale) },
                        style = WallpaperType.date,
                        color = color.copy(alpha = 0.92f),
                        maxLines = 1,
                        modifier = dateModifier,
                    )
                }
            }
            val dateAbove = settings.style == ClockStyle.THIN || settings.style == ClockStyle.BOLD
            if (dateAbove) date()
            androidx.compose.foundation.layout.Box(
                // Рисованные циферблаты экранный диктор прочесть не может, а
                // «ноль девять двоеточие» ему ни к чему: время проговаривается целиком.
                timeModifier.clearAndSetSemantics { contentDescription = spoken },
            ) { TimeFace(settings.style, now, is24, color, accent) }
            if (!dateAbove) date()
        }
    }
}

@Composable
fun resolveColor(value: Int): Color {
    val context = LocalContext.current
    return if (value == COLOR_FROM_WALLPAPER) {
        Color(context.getColor(android.R.color.system_accent1_200))
    } else {
        Color(value)
    }
}

/**
 * Текущая минута. Источник — системный ACTION_TIME_TICK, а не свой таймер:
 * таймер стоит, пока телефон спит, и после пробуждения часы отставали бы.
 */
@Composable
fun rememberNow(): LocalDateTime {
    val context = LocalContext.current
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LifecycleStartEffect(context) {
        now = LocalDateTime.now()
        val receiver = receiver { now = LocalDateTime.now() }
        val filter = IntentFilter(Intent.ACTION_TIME_TICK).apply {
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onStopOrDispose { context.unregisterReceiver(receiver) }
    }
    return now
}

internal fun receiver(block: (Intent) -> Unit) = object : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = block(intent)
}
