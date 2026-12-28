package io.jancher.launcher.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Язык «iOS-Ниагара»: системная палитра Apple, её шрифтовая шкала, пружины
 * и сгруппированные списки. Значения цветов взяты из системных цветов iOS
 * (systemBackground, secondarySystemGroupedBackground, label и т. д.),
 * чтобы оттенки совпадали, а не напоминали.
 *
 * Шрифт — системный: SF Pro по лицензии Apple нельзя встраивать в Android.
 */
@Immutable
data class IosColors(
    val dark: Boolean,
    val groupedBackground: Color,
    val cell: Color,
    val cellPressed: Color,
    val fill: Color,
    val label: Color,
    val secondaryLabel: Color,
    val tertiaryLabel: Color,
    val separator: Color,
    val tint: Color,
    val green: Color,
    val red: Color,
    val material: Color,
)

val IosLight = IosColors(
    dark = false,
    groupedBackground = Color(0xFFF2F2F7),
    cell = Color(0xFFFFFFFF),
    cellPressed = Color(0xFFD1D1D6),
    fill = Color(0x1F787880),
    label = Color(0xFF000000),
    secondaryLabel = Color(0x993C3C43),
    tertiaryLabel = Color(0x4D3C3C43),
    separator = Color(0x4A3C3C43),
    tint = Color(0xFF007AFF),
    green = Color(0xFF34C759),
    red = Color(0xFFFF3B30),
    material = Color(0xCCF2F2F7),
)

val IosDark = IosColors(
    dark = true,
    groupedBackground = Color(0xFF000000),
    cell = Color(0xFF1C1C1E),
    cellPressed = Color(0xFF3A3A3C),
    fill = Color(0x3D787880),
    label = Color(0xFFFFFFFF),
    secondaryLabel = Color(0x99EBEBF5),
    tertiaryLabel = Color(0x4DEBEBF5),
    separator = Color(0xA6545458),
    tint = Color(0xFF0A84FF),
    green = Color(0xFF30D158),
    red = Color(0xFFFF453A),
    material = Color(0xCC1C1C1E),
)

val LocalIos = staticCompositionLocalOf { IosDark }

/** Шкала Dynamic Type в размере «Large» — по умолчанию в iOS. */
object IosType {
    val largeTitle = TextStyle(fontFamily = Inter, fontSize = 34.sp, lineHeight = 41.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.4.sp)
    val title2 = TextStyle(fontFamily = Inter, fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.26).sp)
    val title3 = TextStyle(fontFamily = Inter, fontSize = 20.sp, lineHeight = 25.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.45).sp)
    val headline = TextStyle(fontFamily = Inter, fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.43).sp)
    val body = TextStyle(fontFamily = Inter, fontSize = 17.sp, lineHeight = 22.sp, letterSpacing = (-0.43).sp)
    val subheadline = TextStyle(fontFamily = Inter, fontSize = 15.sp, lineHeight = 20.sp, letterSpacing = (-0.23).sp)
    val footnote = TextStyle(fontFamily = Inter, fontSize = 13.sp, lineHeight = 18.sp, letterSpacing = (-0.08).sp)
    val caption = TextStyle(fontFamily = Inter, fontSize = 12.sp, lineHeight = 16.sp)
}

/** Пружины UIKit: «по умолчанию» и «быстрая» для откликов на палец. */
object IosMotion {
    fun <T> smooth() = spring<T>(dampingRatio = 1f, stiffness = 380f)
    fun <T> snappy() = spring<T>(dampingRatio = 0.86f, stiffness = Spring.StiffnessMedium)
    fun <T> bouncy() = spring<T>(dampingRatio = 0.72f, stiffness = 500f)
}

@Composable
fun ProvideIos(dark: Boolean, trueBlack: Boolean, tint: Color? = null, content: @Composable () -> Unit) {
    val colors = when {
        !dark -> IosLight
        trueBlack -> IosDark
        // Не «чистый чёрный»: фон чуть светлее, как в iOS на подложке.
        else -> IosDark.copy(groupedBackground = Color(0xFF0B0B0C))
    }
    CompositionLocalProvider(LocalIos provides (if (tint != null) colors.copy(tint = tint) else colors), content = content)
}

/** Нажатие в духе iOS: подсветка ячейки, без ряби Material. */
@Composable
fun Modifier.iosPress(
    enabled: Boolean = true,
    role: Role = Role.Button,
    onClick: () -> Unit,
): Modifier {
    val source = remember { MutableInteractionSource() }
    return clickable(source, indication = null, enabled = enabled, role = role, onClick = onClick)
}

/** Кнопка, которая чуть сжимается под пальцем и отпружинивает обратно. */
@Composable
fun Modifier.springPress(onClick: () -> Unit, onLongClick: (() -> Unit)? = null): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by androidx.compose.animation.core.animateFloatAsState(
        if (pressed) 0.96f else 1f, IosMotion.snappy(), label = "press",
    )
    return graphicsLayer { scaleX = scale; scaleY = scale }
        .then(
            if (onLongClick == null) {
                clickable(source, indication = null, onClick = onClick)
            } else {
                Modifier.combinedClickable(
                    interactionSource = source, indication = null,
                    onClick = onClick, onLongClick = onLongClick,
                )
            },
        )
}

/** Сгруппированная секция: подпись сверху, скруглённый блок, сноска снизу. */
@Composable
fun IosSection(
    header: String? = null,
    footer: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val ios = LocalIos.current
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        if (header != null) {
            Text(
                header.uppercase(),
                style = IosType.footnote,
                color = ios.secondaryLabel,
                modifier = Modifier.padding(start = 16.dp, bottom = 6.dp, top = 22.dp),
            )
        } else {
            Box(Modifier.height(22.dp))
        }
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(ios.cell),
        ) { content() }
        if (footer != null) {
            Text(
                footer,
                style = IosType.footnote,
                color = ios.secondaryLabel,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp),
            )
        }
    }
}

/**
 * Строка ячейки. Разделитель отступает на ширину текста, как в UIKit,
 * а у последней строки его нет.
 */
@Composable
fun IosRow(
    title: String,
    modifier: Modifier = Modifier,
    value: String? = null,
    titleColor: Color = LocalIos.current.label,
    chevron: Boolean = false,
    last: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val ios = LocalIos.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val bg by animateColorAsState(if (pressed) ios.cellPressed else ios.cell, label = "cell")
    Column(
        modifier
            .fillMaxWidth()
            .background(bg)
            .then(
                if (onClick != null) {
                    Modifier.clickable(source, indication = null, role = Role.Button, onClick = onClick)
                } else {
                    Modifier
                },
            ),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            leading?.invoke()
            Text(
                title,
                style = IosType.body,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (value != null) {
                Text(value, style = IosType.body, color = ios.secondaryLabel, maxLines = 1)
            }
            trailing?.invoke(this)
            if (chevron) {
                Text("›", style = IosType.title3.copy(fontWeight = FontWeight.Normal), color = ios.tertiaryLabel)
            }
        }
        if (!last) {
            Box(
                Modifier
                    .padding(start = if (leading != null) 60.dp else 16.dp)
                    .fillMaxWidth()
                    .height(0.5.dp)
                    .background(ios.separator),
            )
        }
    }
}

/** Переключатель UISwitch: 51×31, зелёный, белый кружок с тенью. */
@Composable
fun IosSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val ios = LocalIos.current
    val track by animateColorAsState(if (checked) ios.green else ios.fill, IosMotion.smooth(), label = "track")
    val x by animateDpAsState(if (checked) 22.dp else 2.dp, IosMotion.bouncy(), label = "thumb")
    Box(
        modifier
            .size(width = 51.dp, height = 31.dp)
            .clip(CircleShape)
            .background(track)
            .iosPress(role = Role.Switch) { onCheckedChange(!checked) },
    ) {
        Box(
            Modifier
                .offset(x = x, y = 2.dp)
                .size(27.dp)
                .shadow(3.dp, CircleShape)
                .background(Color.White, CircleShape),
        )
    }
}

/** Сегментированный переключатель UISegmentedControl с выезжающей плашкой. */
@Composable
fun IosSegmented(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ios = LocalIos.current
    androidx.compose.foundation.layout.BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(32.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(ios.fill)
            .padding(2.dp),
    ) {
        val w = maxWidth / options.size
        val x by animateDpAsState(w * selected, IosMotion.snappy(), label = "seg")
        Box(
            Modifier
                .offset(x = x)
                .width(w)
                .height(28.dp)
                .shadow(2.dp, RoundedCornerShape(7.dp))
                .background(if (ios.dark) Color(0xFF636366) else Color.White, RoundedCornerShape(7.dp)),
        )
        Row(Modifier.fillMaxWidth()) {
            options.forEachIndexed { i, label ->
                Box(
                    Modifier.weight(1f).height(28.dp).iosPress(role = Role.Tab) { onSelect(i) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label,
                        style = IosType.footnote.copy(
                            fontWeight = if (i == selected) FontWeight.SemiBold else FontWeight.Medium,
                        ),
                        color = ios.label,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** Галочка выбора, как в списках выбора iOS. */
@Composable
fun IosCheck(visible: Boolean) {
    val ios = LocalIos.current
    Text(
        if (visible) "✓" else "",
        style = IosType.headline,
        color = ios.tint,
        modifier = Modifier.width(18.dp),
    )
}
