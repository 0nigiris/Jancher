package io.jancher.launcher.home

import android.content.Intent
import android.provider.AlarmClock
import android.text.format.DateFormat
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import io.jancher.launcher.designsystem.WallpaperType
import io.jancher.launcher.designsystem.springPress
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Часы как на экране блокировки iPhone: дата мелко сверху, время крупно.
 * Нажатие на время открывает будильники, на дату — календарь.
 * Обновление по границе минуты, чтобы не отставать от системных часов.
 */
@Composable
fun Clock(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val locale = Locale.getDefault()
    val is24 = DateFormat.is24HourFormat(context)
    val timeFormat = remember(locale, is24) { SimpleDateFormat(if (is24) "HH:mm" else "h:mm", locale) }
    val dateFormat = remember(locale) { SimpleDateFormat("EEEE, d MMMM", locale) }

    val now by produceState(initialValue = Date()) {
        while (true) {
            value = Date()
            delay(60_000L - System.currentTimeMillis() % 60_000L)
        }
    }

    fun open(intent: Intent) {
        runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    Column(modifier) {
        Text(
            text = dateFormat.format(now).replaceFirstChar { it.titlecase(locale) },
            style = WallpaperType.date,
            modifier = Modifier.springPress(onClick = {
                open(Intent(Intent.ACTION_VIEW, "content://com.android.calendar/time/${System.currentTimeMillis()}".toUri()))
            }),
        )
        Text(
            text = timeFormat.format(now),
            style = WallpaperType.clock,
            modifier = Modifier.springPress(onClick = { open(Intent(AlarmClock.ACTION_SHOW_ALARMS)) }),
        )
    }
}
