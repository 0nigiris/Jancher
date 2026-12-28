package io.jancher.launcher.home

import android.graphics.Rect
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.delay
import io.jancher.launcher.designsystem.IosType
import io.jancher.launcher.designsystem.LocalIos
import io.jancher.launcher.designsystem.WallpaperType
import io.jancher.launcher.designsystem.springPress
import io.jancher.launcher.model.App
import io.jancher.launcher.model.GroupLayout

/**
 * Запуск по нажатию с пружинным откликом. Границы элемента запоминаются:
 * системе нужен прямоугольник источника, иначе окно разворачивается из центра.
 */
@Composable
internal fun Modifier.launchable(app: App, onLongClick: (App) -> Unit): Modifier {
    val launcher = LocalAppLauncher.current
    val view = LocalView.current
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    return onGloballyPositioned { coordinates = it }
        .springPress(
            onClick = {
                val bounds = coordinates?.boundsInWindow()?.let {
                    Rect(it.left.toInt(), it.top.toInt(), it.right.toInt(), it.bottom.toInt())
                }
                launcher.launch(app.key, view, bounds)
            },
            onLongClick = { onLongClick(app) },
        )
}

/** Строка списка: компактная или просторная. */
@Composable
fun AppRow(
    app: App,
    modifier: Modifier = Modifier,
    iconSize: Dp = 40.dp,
    onLongClick: (App) -> Unit = {},
    textColor: Color = Color.White,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .launchable(app, onLongClick)
            .padding(vertical = if (iconSize < 40.dp) 4.dp else 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (iconSize < 40.dp) 14.dp else 16.dp),
    ) {
        AppIcon(key = app.key, size = iconSize * LocalIconScale.current)
        Text(
            text = app.displayLabel,
            style = (if (iconSize < 40.dp) WallpaperType.appSmall else WallpaperType.app).let {
                // Тень нужна белому тексту на обоях, тёмный на цветной плашке она смазывает.
                if (textColor == Color.White) it else it.copy(shadow = null)
            },
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Сколько приложений в одной строке списка при данном виде группы. */
fun GroupLayout.columns(): Int = when (this) {
    GroupLayout.GRID -> 4
    GroupLayout.LARGE_BUTTONS -> 2
    else -> 1
}

/** Одна строка группы в выбранном виде. */
@Composable
fun AppLine(apps: List<App>, layout: GroupLayout, onLongClick: (App) -> Unit, textColor: Color = Color.White) {
    when (layout) {
        GroupLayout.LIST_COMPACT -> AppRow(apps.first(), iconSize = 32.dp, onLongClick = onLongClick, textColor = textColor)
        GroupLayout.LIST_COMFORT -> AppRow(apps.first(), iconSize = 40.dp, onLongClick = onLongClick, textColor = textColor)
        GroupLayout.GRID, GroupLayout.LARGE_BUTTONS -> Row(
            Modifier.fillMaxWidth().padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            apps.forEach { app ->
                if (layout == GroupLayout.GRID) {
                    AppTile(app, onLongClick, Modifier.weight(1f))
                } else {
                    AppButton(app, onLongClick, Modifier.weight(1f))
                }
            }
            repeat(layout.columns() - apps.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/** Плитка сетки: иконка и подпись под ней, как на домашнем экране iPhone. */
@Composable
private fun AppTile(app: App, onLongClick: (App) -> Unit, modifier: Modifier) {
    Column(
        modifier.launchable(app, onLongClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AppIcon(key = app.key, size = 56.dp * LocalIconScale.current)
        Text(
            app.displayLabel,
            style = WallpaperType.appSmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

/** Крупная кнопка на подложке-материале, как плитки Пункта управления. */
@Composable
private fun AppButton(app: App, onLongClick: (App) -> Unit, modifier: Modifier) {
    val ios = LocalIos.current
    Row(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(ios.material)
            .launchable(app, onLongClick)
            .padding(horizontal = 12.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AppIcon(key = app.key, size = 40.dp * LocalIconScale.current)
        Text(
            app.displayLabel,
            style = IosType.subheadline,
            color = ios.label,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Появление строк лесенкой: каждая следующая чуть позже, снизу вверх, на пружине.
 * Только для строк, родившихся вместе с экраном ([bornAt]): при прокрутке
 * длинного списка новые строки не должны каждый раз «выпрыгивать».
 */
@Composable
fun Modifier.staggerIn(index: Int, bornAt: Long): Modifier {
    val fresh = SystemClock.uptimeMillis() - bornAt < 400
    val progress = remember { Animatable(if (fresh) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (progress.value < 1f) {
            delay(index.coerceAtMost(10) * 22L)
            progress.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = 380f))
        }
    }
    return graphicsLayer {
        val p = progress.value
        alpha = p.coerceIn(0f, 1f)
        translationY = (1f - p) * 28.dp.toPx()
        val s = 0.96f + 0.04f * p
        scaleX = s; scaleY = s
        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)
    }
}
