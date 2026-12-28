package io.jancher.launcher.home

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.jancher.launcher.data.ComposedGroup
import io.jancher.launcher.designsystem.IosCheck
import io.jancher.launcher.designsystem.IosRow
import io.jancher.launcher.designsystem.IosType
import io.jancher.launcher.designsystem.LocalIos
import io.jancher.launcher.designsystem.iosPress
import io.jancher.launcher.designsystem.springPress
import io.jancher.launcher.model.App
import io.jancher.launcher.platform.Shortcut
import androidx.compose.ui.res.stringResource
import io.jancher.launcher.model.CustomIcon
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

private enum class MenuPage { MAIN, GROUPS, RENAME, ICON }

/**
 * Меню приложения по долгому нажатию — лист снизу, как в Ниагаре, в манере iOS.
 * Сверху приложение, под ним четыре кнопки действий, ниже ярлыки приложения
 * и группы. Лист выезжает пружиной и смахивается вниз.
 */
@Composable
fun AppMenu(
    app: App,
    isFavorite: Boolean,
    groups: List<ComposedGroup>,
    onSetMembership: (Long, Boolean) -> Unit,
    onRename: (String?) -> Unit,
    customIcon: String?,
    onSetIcon: (CustomIcon?) -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ios = LocalIos.current
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val shortcutSource = LocalShortcutSource.current
    val scope = rememberCoroutineScope()
    var shortcuts by remember(app.key) { mutableStateOf<List<Shortcut>>(emptyList()) }
    var page by remember(app.key) { mutableStateOf(MenuPage.MAIN) }
    // 0 — лист на месте, 1 — спрятан под краем экрана.
    val offset = remember { Animatable(1f) }
    var sheetHeight by remember { mutableStateOf(1f) }

    fun close() {
        scope.launch {
            offset.animateTo(1f, spring(dampingRatio = 1f, stiffness = 900f))
            onDismiss()
        }
    }

    LaunchedEffect(app.key) {
        haptics.confirm()
        launch { offset.animateTo(0f, spring(dampingRatio = 0.82f, stiffness = 520f)) }
        shortcuts = shortcutSource.load(app.key)
    }

    Box(
        modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f * (1f - offset.value).coerceIn(0f, 1f)))
            .iosPress(onClick = ::close),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            Modifier
                .systemBarsPadding()
                .padding(8.dp)
                .onSizeChanged { sheetHeight = it.height.toFloat().coerceAtLeast(1f) }
                .graphicsLayer { translationY = offset.value * (size.height + 48.dp.toPx()) }
                .draggable(
                    orientation = Orientation.Vertical,
                    state = rememberDraggableState { delta ->
                        scope.launch { offset.snapTo((offset.value + delta / sheetHeight).coerceAtLeast(-0.03f)) }
                    },
                    onDragStopped = { velocity ->
                        if (offset.value > 0.25f || velocity > 1500f) close()
                        else offset.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 600f))
                    },
                )
                .clip(RoundedCornerShape(30.dp))
                .background(ios.groupedBackground)
                .iosPress(onClick = {})
                .padding(horizontal = 16.dp),
        ) {
            Box(
                Modifier
                    .padding(top = 8.dp)
                    .align(Alignment.CenterHorizontally)
                    .width(36.dp)
                    .size(36.dp, 5.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(ios.tertiaryLabel),
            )
            Row(
                Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppIcon(key = app.key, size = 52.dp)
                Column(Modifier.padding(start = 14.dp)) {
                    Text(app.displayLabel, style = IosType.headline, color = ios.label, maxLines = 1)
                    Text(
                        if (app.customLabel != null) app.label else app.key.packageName,
                        style = IosType.footnote, color = ios.secondaryLabel, maxLines = 1,
                    )
                }
            }

            AnimatedContent(targetState = page, label = "page") { current ->
                // Сетка иконок прокручивается сама: вложить её в прокрутку нельзя.
                if (current == MenuPage.ICON) {
                    IconPicker(customIcon, onBack = { page = MenuPage.MAIN }) { onSetIcon(it); close() }
                    return@AnimatedContent
                }
                Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                    when (current) {
                        MenuPage.MAIN -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                val tile = Modifier.weight(1f)
                                ActionTile(stringResource(if (isFavorite) R.string.favorite_on else R.string.favorite_off), tile, ::drawStar, filled = isFavorite) {
                                    onToggleFavorite(); close()
                                }
                                ActionTile(stringResource(R.string.app_name_action), tile, ::drawPencil) { page = MenuPage.RENAME }
                                ActionTile(stringResource(R.string.app_info), tile, ::drawInfo) { onOpenAppInfo(); close() }
                                ActionTile(stringResource(R.string.app_uninstall), tile, ::drawTrash, tint = ios.red) {
                                    context.startActivity(
                                        Intent(Intent.ACTION_DELETE, Uri.parse("package:" + app.key.packageName))
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                    )
                                    close()
                                }
                            }
                            Column(Modifier.padding(top = 12.dp).clip(RoundedCornerShape(14.dp)).background(ios.cell)) {
                                shortcuts.forEach { shortcut ->
                                    IosRow(shortcut.label) {
                                        shortcutSource.start(shortcut, app.key, null)
                                        close()
                                    }
                                }
                                IosRow(stringResource(R.string.icon), chevron = true) { page = MenuPage.ICON }
                                IosRow(stringResource(R.string.groups), chevron = true, last = true) { page = MenuPage.GROUPS }
                            }
                        }

                        MenuPage.GROUPS -> Column(Modifier.clip(RoundedCornerShape(14.dp)).background(ios.cell)) {
                            IosRow("‹ " + stringResource(R.string.back), titleColor = ios.tint) { page = MenuPage.MAIN }
                            groups.forEachIndexed { i, composed ->
                                val inside = composed.apps.any { it.key == app.key }
                                IosRow(
                                    composed.group.title,
                                    last = i == groups.lastIndex,
                                    trailing = { IosCheck(inside) },
                                ) { onSetMembership(composed.group.id, !inside) }
                            }
                        }

                        MenuPage.ICON -> Unit

                        MenuPage.RENAME -> Column(Modifier.clip(RoundedCornerShape(14.dp)).background(ios.cell)) {
                            IosTextField(
                                initial = app.displayLabel,
                                key = "rename-${app.key}",
                                placeholder = app.label,
                                onCommit = { onRename(it); close() },
                            )
                            if (app.customLabel != null) {
                                IosRow(stringResource(R.string.app_name_reset, app.label), titleColor = ios.tint, last = true) {
                                    onRename(null); close()
                                }
                            }
                        }
                    }
                }
            }
            Box(Modifier.size(1.dp, 16.dp))
        }
    }
}

/** Квадратная кнопка действия: значок и подпись, как в листе «Поделиться» iOS. */
@Composable
private fun ActionTile(
    label: String,
    modifier: Modifier,
    icon: DrawScope.(Color, Boolean) -> Unit,
    filled: Boolean = false,
    tint: Color = LocalIos.current.label,
    onClick: () -> Unit,
) {
    val ios = LocalIos.current
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(ios.cell)
            .springPress(onClick = onClick)
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Canvas(Modifier.size(22.dp)) { icon(tint, filled) }
        Text(
            label,
            style = IosType.caption,
            color = tint,
            maxLines = 1,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 6.dp, start = 4.dp, end = 4.dp),
        )
    }
}

private fun DrawScope.line() = Stroke(width = 1.7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)

private fun drawStar(scope: DrawScope, color: Color, filled: Boolean) = with(scope) {
    val c = center
    val outer = size.minDimension / 2f
    val path = Path()
    for (i in 0 until 10) {
        val r = if (i % 2 == 0) outer else outer * 0.45f
        val a = Math.toRadians(-90.0 + i * 36.0)
        val p = Offset(c.x + r * cos(a).toFloat(), c.y + r * sin(a).toFloat())
        if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
    }
    path.close()
    if (filled) drawPath(path, color) else drawPath(path, color, style = line())
}

private fun drawPencil(scope: DrawScope, color: Color, filled: Boolean) = with(scope) {
    val w = size.width
    val path = Path().apply {
        moveTo(w * 0.18f, w * 0.82f)
        lineTo(w * 0.24f, w * 0.6f)
        lineTo(w * 0.68f, w * 0.16f)
        lineTo(w * 0.84f, w * 0.32f)
        lineTo(w * 0.4f, w * 0.76f)
        close()
    }
    drawPath(path, color, style = line())
}

private fun drawInfo(scope: DrawScope, color: Color, filled: Boolean) = with(scope) {
    val r = size.minDimension / 2f - 1.dp.toPx()
    drawCircle(color, r, style = line())
    drawLine(color, Offset(center.x, center.y - r * 0.1f), Offset(center.x, center.y + r * 0.5f), 1.9.dp.toPx(), StrokeCap.Round)
    drawCircle(color, 1.3.dp.toPx(), Offset(center.x, center.y - r * 0.45f))
}

private fun drawTrash(scope: DrawScope, color: Color, filled: Boolean) = with(scope) {
    val w = size.width
    drawLine(color, Offset(w * 0.16f, w * 0.26f), Offset(w * 0.84f, w * 0.26f), 1.7.dp.toPx(), StrokeCap.Round)
    drawLine(color, Offset(w * 0.4f, w * 0.14f), Offset(w * 0.6f, w * 0.14f), 1.7.dp.toPx(), StrokeCap.Round)
    drawRoundRect(
        color,
        topLeft = Offset(w * 0.26f, w * 0.34f),
        size = Size(w * 0.48f, w * 0.52f),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.08f),
        style = line(),
    )
}
