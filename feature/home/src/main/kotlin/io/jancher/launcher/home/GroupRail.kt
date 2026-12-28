package io.jancher.launcher.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.jancher.launcher.designsystem.InterDisplay
import io.jancher.launcher.designsystem.Mono
import io.jancher.launcher.designsystem.WallpaperType
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt

/**
 * Рельс букв, как в Ниагаре. Ведёшь пальцем вверх-вниз, буквы выгибаются
 * дугой от пальца, рядом плывёт кружок с текущей буквой.
 *
 * Если увести палец влево, на список, рельс переходит в выбор приложения:
 * буква замирает, а [onPick] сообщает высоту пальца в координатах экрана.
 * Отпустил там — [onPickRelease] запускает подсвеченное приложение.
 *
 * Касания ловит только узкая полоса у края; дуга и кружок рисуются левее.
 */
@Composable
fun GroupRail(
    labels: List<String>,
    onPreview: (Int?) -> Unit,
    onCommit: (Int) -> Unit,
    onPick: (Float?) -> Unit,
    onPickRelease: () -> Unit,
    /** Задан — рельс рисуется шкалой прибора: деления и буква этого цвета вместо кружка. */
    scaleColor: Color? = null,
    modifier: Modifier = Modifier,
) {
    if (labels.isEmpty()) return

    val haptics = rememberHaptics()
    val density = LocalDensity.current
    var touching by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    var fingerY by remember { mutableFloatStateOf(0f) }
    var active by remember { mutableStateOf<Int?>(null) }
    var downCount by remember { mutableIntStateOf(0) }
    var rootTop by remember { mutableFloatStateOf(0f) }
    val strength by animateFloatAsState(
        targetValue = if (touching && !picking) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium),
        label = "arc",
    )
    val bubbleShown by animateFloatAsState(
        targetValue = if (touching && !picking) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
        label = "bubble",
    )

    BoxWithConstraints(
        modifier
            .fillMaxHeight()
            .width(RAIL_WIDTH)
            .onGloballyPositioned { rootTop = it.positionInRoot().y },
    ) {
        val total = constraints.maxHeight.toFloat()
        val itemPx = minOf(with(density) { ITEM_MAX.toPx() }, total / labels.size)
        val top = (total - itemPx * labels.size) / 2f
        val itemDp = with(density) { itemPx.toDp() }
        val shiftPx = with(density) { (if (scaleColor == null) ARC_SHIFT else SCALE_SHIFT).toPx() }
        val pickPx = with(density) { PICK_DISTANCE.toPx() }
        val radius = itemPx * ARC_SPAN_ITEMS
        // Буква шкалы стоит левее своего деления.
        val scaleInset = if (scaleColor == null) 0f else with(density) { 6.dp.toPx() }

        fun indexAt(y: Float) = ((y - top) / itemPx).toInt().coerceIn(0, labels.size - 1)

        Box(
            Modifier
                .fillMaxHeight()
                .width(RAIL_WIDTH)
                .pointerInput(labels.size, itemPx) {
                    awaitPointerEventScope {
                        while (true) {
                            val down = awaitPointerEvent().changes.firstOrNull { it.pressed } ?: continue
                            var current = indexAt(down.position.y)
                            fingerY = down.position.y
                            downCount++
                            touching = true
                            picking = false
                            active = current
                            onPreview(current)
                            haptics.select()
                            while (true) {
                                val change = awaitPointerEvent().changes.firstOrNull() ?: break
                                if (!change.pressed) {
                                    if (picking) onPickRelease() else onCommit(current)
                                    touching = false
                                    picking = false
                                    active = null
                                    onPick(null)
                                    onPreview(null)
                                    change.consume()
                                    break
                                }
                                fingerY = change.position.y
                                val nowPicking = change.position.x < -pickPx
                                if (nowPicking != picking) {
                                    picking = nowPicking
                                    if (!nowPicking) onPick(null)
                                }
                                if (picking) {
                                    onPick(rootTop + change.position.y)
                                } else {
                                    val next = indexAt(change.position.y)
                                    if (next != current) {
                                        current = next
                                        active = next
                                        onPreview(next)
                                        haptics.tick()
                                    }
                                }
                                change.consume()
                            }
                        }
                    }
                },
        )

        // Кружок догоняет палец пружиной; при новом касании встаёт под палец сразу.
        val bubble = remember { Animatable(0f) }
        var bubbleDown by remember { mutableIntStateOf(-1) }
        LaunchedEffect(fingerY, downCount) {
            if (downCount != bubbleDown) {
                bubbleDown = downCount
                bubble.snapTo(fingerY)
            } else {
                bubble.animateTo(fingerY, spring(dampingRatio = 0.86f, stiffness = 1100f))
            }
        }

        if (scaleColor != null) {
            Canvas(Modifier.fillMaxHeight().width(RAIL_WIDTH)) {
                labels.indices.forEach { index ->
                    val y = top + itemPx * (index + 0.5f)
                    val t = abs(y - fingerY) / radius
                    val bump = (if (t < 1f) (1f + cos(PI.toFloat() * t)) / 2f else 0f) * strength
                    val on = index == active && !picking
                    drawLine(
                        if (on) scaleColor else Color.White.copy(alpha = 0.34f + 0.3f * bump),
                        Offset(size.width - (6.dp.toPx() + shiftPx * bump), y),
                        Offset(size.width, y),
                        (if (on) 2.5.dp else 1.5.dp).toPx(),
                    )
                }
            }
        }

        labels.forEachIndexed { index, label ->
            val center = top + itemPx * (index + 0.5f)
            val t = abs(center - fingerY) / radius
            val bump = (if (t < 1f) (1f + cos(PI.toFloat() * t)) / 2f else 0f) * strength
            val isActive = index == active
            Box(
                Modifier
                    .offset { IntOffset((-shiftPx * bump - scaleInset).roundToInt(), (top + itemPx * index).roundToInt()) }
                    .width(RAIL_WIDTH)
                    .height(itemDp)
                    .graphicsLayer {
                        val scale = 1f + 0.35f * bump + if (isActive && !picking) 0.3f else 0f
                        scaleX = scale; scaleY = scale
                        alpha = if (isActive) 1f else 0.5f + 0.5f * bump
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label.take(1),
                    color = if (isActive && scaleColor != null) scaleColor else Color.White,
                    style = WallpaperType.rail.copy(
                        fontFamily = if (scaleColor != null) Mono else WallpaperType.rail.fontFamily,
                        fontSize = if (scaleColor != null) 12.sp else WallpaperType.rail.fontSize,
                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                    ),
                    textAlign = TextAlign.Center,
                )
            }
        }

        if (scaleColor != null) return@BoxWithConstraints

        // Кружок шире рельса: wrapContentSize(unbounded) не даёт родителю
        // ужать его до 28dp, иначе он сплющивается в капсулу.
        val bubblePx = with(density) { BUBBLE.toPx() }
        val gapPx = with(density) { 12.dp.toPx() }
        Box(
            Modifier
                .offset {
                    IntOffset(
                        (-shiftPx - bubblePx - gapPx).roundToInt(),
                        (bubble.value - bubblePx / 2).roundToInt(),
                    )
                }
                .wrapContentSize(Alignment.TopStart, unbounded = true)
                .size(BUBBLE)
                .graphicsLayer {
                    alpha = bubbleShown.coerceIn(0f, 1f)
                    val s = 0.4f + 0.6f * bubbleShown
                    scaleX = s; scaleY = s
                    shadowElevation = 16.dp.toPx() * bubbleShown
                    shape = CircleShape
                    clip = true
                }
                .background(Color(0xEB1C1C1E))
                .border(0.5.dp, Color.White.copy(alpha = 0.16f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = active?.let { labels[it] }?.take(1) ?: "",
                style = TextStyle(
                    fontFamily = InterDisplay,
                    color = Color.White,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
        }
    }
}

private val RAIL_WIDTH = 28.dp
private val ITEM_MAX = 21.dp
private val ARC_SHIFT = 56.dp
private val SCALE_SHIFT = 44.dp
private val BUBBLE = 52.dp
/** Насколько увести палец влево от рельса, чтобы начать выбирать приложение. */
private val PICK_DISTANCE = 96.dp
/** Сколько букв в каждую сторону от пальца участвует в дуге. */
private const val ARC_SPAN_ITEMS = 7f
