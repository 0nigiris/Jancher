package io.jancher.launcher.home

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import io.jancher.launcher.designsystem.InterDisplay
import io.jancher.launcher.designsystem.WallpaperType
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt

/**
 * Рельс букв, как в Ниагаре: ведёшь пальцем, и буквы выгибаются дугой
 * от пальца влево, а рядом висит кружок с текущей буквой.
 *
 * Ловит касания только узкая полоса у края. Дуга и кружок рисуются левее,
 * за её границами, и строки приложений под ними нажатий не теряют.
 * Буква выбирается только по высоте пальца, поэтому вести можно и по дуге.
 */
@Composable
fun GroupRail(
    labels: List<String>,
    onPreview: (Int?) -> Unit,
    onCommit: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (labels.isEmpty()) return

    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    var touching by remember { mutableStateOf(false) }
    var fingerY by remember { mutableFloatStateOf(0f) }
    var active by remember { mutableStateOf<Int?>(null) }
    var downCount by remember { mutableIntStateOf(0) }
    var bubbleDown by remember { mutableIntStateOf(0) }
    // Дуга вырастает и опадает пружиной, а не появляется рывком.
    val strength by animateFloatAsState(
        targetValue = if (touching) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
        label = "arc",
    )

    BoxWithConstraints(modifier.fillMaxHeight().width(RAIL_WIDTH)) {
        val total = constraints.maxHeight.toFloat()
        val itemPx = minOf(with(density) { ITEM_MAX.toPx() }, total / labels.size)
        val top = (total - itemPx * labels.size) / 2f
        val itemDp = with(density) { itemPx.toDp() }
        val shiftPx = with(density) { ARC_SHIFT.toPx() }
        val radius = itemPx * ARC_SPAN_ITEMS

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
                            active = current
                            onPreview(current)
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            while (true) {
                                val change = awaitPointerEvent().changes.firstOrNull() ?: break
                                if (!change.pressed) {
                                    onCommit(current)
                                    touching = false
                                    active = null
                                    onPreview(null)
                                    change.consume()
                                    break
                                }
                                fingerY = change.position.y
                                val next = indexAt(change.position.y)
                                if (next != current) {
                                    current = next
                                    active = next
                                    onPreview(next)
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                change.consume()
                            }
                        }
                    }
                },
        )

        // Кружок догоняет палец пружиной: так он плывёт, а не дёргается по пикселям.
        // При новом касании кружок встаёт под палец сразу, а не летит со старого места.
        val bubble = remember { Animatable(0f) }
        LaunchedEffect(fingerY, downCount) {
            if (bubble.value == 0f || downCount != bubbleDown) {
                bubbleDown = downCount
                bubble.snapTo(fingerY)
            } else {
                bubble.animateTo(fingerY, spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessHigh))
            }
        }
        val bubbleY = bubble.value

        labels.forEachIndexed { index, label ->
            val center = top + itemPx * (index + 0.5f)
            val t = abs(center - fingerY) / radius
            val bump = (if (t < 1f) (1f + cos(PI.toFloat() * t)) / 2f else 0f) * strength
            val isActive = index == active
            Box(
                Modifier
                    .offset { IntOffset((-shiftPx * bump).roundToInt(), (top + itemPx * index).roundToInt()) }
                    .width(RAIL_WIDTH)
                    .height(itemDp)
                    .graphicsLayer {
                        val scale = 1f + 0.55f * bump + if (isActive) 0.25f else 0f
                        scaleX = scale; scaleY = scale
                        alpha = 0.72f + 0.28f * maxOf(bump, if (isActive) 1f else 0f)
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label.take(1),
                    style = WallpaperType.rail.copy(fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold),
                    textAlign = TextAlign.Center,
                )
            }
        }

        val bubblePx = with(density) { BUBBLE.toPx() }
        val gapPx = with(density) { 14.dp.toPx() }
        Box(
            Modifier
                .offset {
                    IntOffset(
                        (-shiftPx - bubblePx - gapPx).roundToInt(),
                        (bubbleY - bubblePx / 2).roundToInt(),
                    )
                }
                .size(BUBBLE)
                .graphicsLayer {
                    alpha = strength.coerceIn(0f, 1f)
                    val s = 0.5f + 0.5f * strength
                    scaleX = s; scaleY = s
                    shadowElevation = 18f * strength
                    shape = CircleShape
                    clip = true
                }
                .background(Color(0xF22C2C2E))
                .border(0.5.dp, Color.White.copy(alpha = 0.14f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = active?.let { labels[it] }?.take(1) ?: "",
                style = TextStyle(fontFamily = InterDisplay, color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.SemiBold),
            )
        }
    }
}

private val RAIL_WIDTH = 28.dp
private val ITEM_MAX = 22.dp
private val ARC_SHIFT = 76.dp
private val BUBBLE = 64.dp
/** Сколько букв в каждую сторону от пальца участвует в дуге. */
private const val ARC_SPAN_ITEMS = 9f
