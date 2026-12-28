package io.jancher.launcher.home

import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.SystemClock
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleStartEffect
import io.jancher.launcher.data.WidgetConfig
import io.jancher.launcher.data.activeClock
import io.jancher.launcher.designsystem.IosType
import io.jancher.launcher.designsystem.Mono
import io.jancher.launcher.designsystem.WallpaperType
import io.jancher.launcher.designsystem.springPress
import io.jancher.launcher.model.App

/** Цвета «Прибора»: чёрный экран, плитки чуть светлее, один яркий цвет из настроек. */
internal object InstrumentColors {
    val tile = Color(0xFF161718)
    val idle = Color(0xFF2E3133)
    val text = Color(0xFFF2F2EE)
    val secondary = Color(0xFFA9ABA6)
}

private val TILE_SHAPE = RoundedCornerShape(22.dp)
private val caption = IosType.footnote.copy(color = InstrumentColors.secondary)

/** Место справа занимает рельс букв. */
private val RAIL_SPACE = 58.dp

/** Прокручиваемый экран, который занимает не меньше высоты окна. */
@Composable
private fun HomeColumn(padding: PaddingValues, arrangement: Arrangement.Vertical, content: @Composable ColumnScope.() -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().systemBarsPadding()) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .padding(padding),
            verticalArrangement = arrangement,
            content = content,
        )
    }
}

/** «Прибор»: часы, показания и избранное плитками на чёрном. */
@Composable
internal fun InstrumentHome(state: HomeUiState, accent: Color, onLongClickApp: (App) -> Unit, open: (SettingsPage) -> Unit) {
    val bornAt = remember { SystemClock.uptimeMillis() }
    val now = rememberNow()
    HomeColumn(PaddingValues(start = 16.dp, end = RAIL_SPACE, top = 16.dp, bottom = 40.dp), Arrangement.spacedBy(12.dp)) {
        Box(
            Modifier
                .staggerIn(0, bornAt).fillMaxWidth().clip(TILE_SHAPE).background(InstrumentColors.tile)
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Clock(state.settings.activeClock, onLongClick = { open(SettingsPage.CLOCK) }, accent = accent)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BatteryTile(accent, Modifier.weight(1f).staggerIn(1, bornAt))
            val passed = (now.hour * 60 + now.minute) / 1440f
            InfoTile(
                stringResource(R.string.day_passed, (passed * 100).toInt()),
                Modifier.weight(1f).staggerIn(2, bornAt),
            ) {
                // Сутки по часам: два ряда по двенадцать.
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    repeat(2) { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            repeat(12) { i ->
                                Box(
                                    Modifier.weight(1f).height(20.dp).clip(RoundedCornerShape(3.dp))
                                        .background(if (row * 12 + i <= now.hour) accent else InstrumentColors.idle),
                                )
                            }
                        }
                    }
                }
            }
        }
        WidgetStack(state.widgets, TILE_SHAPE, InstrumentColors.tile)
        if (state.favorites.isEmpty()) {
            Text(
                stringResource(R.string.favorites_hint),
                style = IosType.subheadline,
                color = InstrumentColors.secondary,
                modifier = Modifier.fillMaxWidth().clip(TILE_SHAPE).background(InstrumentColors.tile).padding(16.dp),
            )
        }
        state.favorites.chunked(2).forEachIndexed { i, pair ->
            Row(Modifier.staggerIn(i + 3, bornAt), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                pair.forEach { app -> key(app.key) { FavoriteTile(app, onLongClickApp, Modifier.weight(1f)) } }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun FavoriteTile(app: App, onLongClick: (App) -> Unit, modifier: Modifier) {
    Column(
        modifier
            .launchable(app, onLongClick)
            .clip(TILE_SHAPE)
            .background(InstrumentColors.tile)
            .heightIn(min = 108.dp)
            .padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        AppIcon(key = app.key, size = 38.dp * LocalIconScale.current)
        Text(
            app.displayLabel,
            style = IosType.subheadline.copy(fontWeight = FontWeight.Medium),
            color = InstrumentColors.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 14.dp),
        )
    }
}

@Composable
private fun InfoTile(label: String, modifier: Modifier, content: @Composable () -> Unit) {
    Column(
        modifier.clip(TILE_SHAPE).background(InstrumentColors.tile).height(112.dp).padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        content()
        Text(label, style = caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun BatteryTile(accent: Color, modifier: Modifier) {
    val context = LocalContext.current
    val battery = rememberBattery()
    InfoTile(
        stringResource(if (battery.charging) R.string.battery_charging else R.string.battery),
        modifier.springPress(onClick = {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_POWER_USAGE_SUMMARY).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }),
    ) {
        Text(
            if (battery.percent < 0) "–" else "${battery.percent}%",
            style = TextStyle(fontFamily = Mono, fontSize = 38.sp, lineHeight = 44.sp, letterSpacing = (-2).sp),
            color = if (battery.percent in 0..15) accent else InstrumentColors.text,
            maxLines = 1,
            softWrap = false,
        )
    }
}

private data class Battery(val percent: Int, val charging: Boolean)

private fun Intent?.toBattery(): Battery {
    val level = this?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = this?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
    val plugged = (this?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
    return Battery(if (level < 0 || scale <= 0) -1 else level * 100 / scale, plugged)
}

/** Система хранит последнее показание и отдаёт его сразу при подписке. */
@Composable
private fun rememberBattery(): Battery {
    val context = LocalContext.current
    var battery by remember { mutableStateOf(Battery(-1, false)) }
    LifecycleStartEffect(context) {
        val receiver = receiver { battery = it.toBattery() }
        context.registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.let { battery = it.toBattery() }
        onStopOrDispose { context.unregisterReceiver(receiver) }
    }
    return battery
}

/** «Стекло»: обои, часы по центру и полупрозрачная панель избранного внизу. */
@Composable
internal fun GlassHome(
    state: HomeUiState,
    onLongClickApp: (App) -> Unit,
    onOpenSearch: () -> Unit,
    open: (SettingsPage) -> Unit,
) {
    val bornAt = remember { SystemClock.uptimeMillis() }
    HomeColumn(PaddingValues(start = 16.dp, end = RAIL_SPACE, top = 44.dp, bottom = 28.dp), Arrangement.SpaceBetween) {
        Clock(
            state.settings.activeClock,
            onLongClick = { open(SettingsPage.CLOCK) },
            // Часы стоят по центру экрана, а не остатка слева от рельса.
            modifier = Modifier.fillMaxWidth().padding(start = RAIL_SPACE - 16.dp).staggerIn(0, bornAt),
            centered = true,
        )
        Column(Modifier.padding(top = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            WidgetStack(state.widgets, RoundedCornerShape(28.dp))
            Column(
                Modifier.staggerIn(2, bornAt).fillMaxWidth().glass(RoundedCornerShape(32.dp)).padding(vertical = 20.dp, horizontal = 8.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                if (state.favorites.isEmpty()) {
                    Text(stringResource(R.string.favorites_hint), style = WallpaperType.appSmall, modifier = Modifier.padding(horizontal = 14.dp))
                }
                state.favorites.chunked(3).forEach { line ->
                    Row {
                        line.forEach { app -> key(app.key) { GlassIcon(app, onLongClickApp) } }
                        repeat(3 - line.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            Text(
                stringResource(R.string.search),
                style = WallpaperType.app.copy(fontSize = 17.sp),
                modifier = Modifier
                    .staggerIn(4, bornAt).fillMaxWidth()
                    .springPress(onClick = onOpenSearch)
                    .glass(RoundedCornerShape(26.dp))
                    .padding(horizontal = 22.dp, vertical = 14.dp),
            )
        }
    }
}

@Composable
private fun RowScope.GlassIcon(app: App, onLongClick: (App) -> Unit) {
    Column(Modifier.weight(1f).launchable(app, onLongClick), horizontalAlignment = Alignment.CenterHorizontally) {
        AppIcon(key = app.key, size = 54.dp * LocalIconScale.current)
        Text(
            app.displayLabel,
            style = WallpaperType.appSmall.copy(fontSize = 13.sp, lineHeight = 16.sp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp, start = 4.dp, end = 4.dp),
        )
    }
}

/**
 * Полупрозрачная панель. Размыть под ней обои нельзя: система отдаёт их
 * картинку только с доступом ко всем файлам. Поэтому панель тёмная:
 * белый текст на ней читается и поверх светлых обоев.
 */
internal fun Modifier.glass(shape: RoundedCornerShape): Modifier =
    clip(shape).background(Color(0x66141A20)).border(1.dp, Color(0x38FFFFFF), shape)

@Composable
private fun WidgetStack(widgets: List<WidgetConfig>, shape: RoundedCornerShape, plate: Color = Color.Transparent) {
    val source = LocalWidgets.current
    val activity = LocalContext.current
    widgets.forEach { widget ->
        key(widget.id) {
            val view = remember { source.createView(activity, widget.id) }
            if (view != null) {
                BoxWithConstraints(Modifier.fillMaxWidth().height(widget.heightDp.dp).clip(shape).background(plate)) {
                    val width = maxWidth.value
                    AndroidView(
                        // Экран пересоздаётся при возврате из списка букв, а вид виджета один:
                        // прежнего родителя он должен покинуть.
                        factory = { FrameLayout(it).apply { addView(view) } },
                        update = { source.resize(view, width, widget.heightDp.toFloat()) },
                        onRelease = { it.removeAllViews() },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}
