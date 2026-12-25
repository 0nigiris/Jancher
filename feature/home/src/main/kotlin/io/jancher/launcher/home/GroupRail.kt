package io.jancher.launcher.home

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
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

        labels.forEachIndexed { index, label ->
            val center = top + itemPx * (index + 0.5f)
            val t = abs(center - fingerY) / radius
            val bump = if (t < 1f) (1f + cos(PI.toFloat() * t)) / 2f else 0f
            Box(
                Modifier
                    .offset { IntOffset((-shiftPx * bump * strength).roundToInt(), (top + itemPx * index).roundToInt()) }
                    .width(RAIL_WIDTH)
                    .height(itemDp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label.take(1),
                    style = railStyle.copy(
                        fontWeight = if (index == active) FontWeight.SemiBold else FontWeight.Medium,
                    ),
                    textAlign = TextAlign.Center,
                )
            }
        }

        // Кружок с буквой слева от дуги, на высоте пальца.
        val bubblePx = with(density) { BUBBLE.toPx() }
        Box(
            Modifier
                .offset {
                    IntOffset(
                        (-shiftPx - bubblePx - with(density) { 16.dp.toPx() }).roundToInt(),
                        (fingerY - bubblePx / 2).roundToInt(),
                    )
                }
                .size(BUBBLE)
                .graphicsLayer { alpha = strength; scaleX = 0.6f + 0.4f * strength; scaleY = scaleX }
                .background(Color(0xE6393939), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = active?.let { labels[it] }?.take(1) ?: "",
                style = TextStyle(color = Color(0xFFBDBDBD), fontSize = 30.sp, fontWeight = FontWeight.Normal),
            )
        }
    }
}

private val railStyle = TextStyle(
    color = Color.White,
    fontSize = 16.sp,
    shadow = Shadow(Color(0x99000000), blurRadius = 6f),
)

private val RAIL_WIDTH = 28.dp
private val ITEM_MAX = 24.dp
private val ARC_SHIFT = 84.dp
private val BUBBLE = 56.dp
/** Сколько букв в каждую сторону от пальца участвует в дуге. */
private const val ARC_SPAN_ITEMS = 9f
