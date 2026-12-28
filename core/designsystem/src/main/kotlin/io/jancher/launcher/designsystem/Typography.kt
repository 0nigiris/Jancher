package io.jancher.launcher.designsystem

import androidx.compose.material3.Typography
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Inter (SIL OFL, лицензия в licenses/Inter-OFL.txt) — ближайший к SF Pro
 * открытый шрифт: те же пропорции, есть кириллица. SF Pro встраивать нельзя.
 * Inter Display — его оптическая версия для крупных размеров: часы, буквы.
 */
val Inter = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
)

val InterDisplay = FontFamily(
    Font(R.font.inter_display_light, FontWeight.Light),
    Font(R.font.inter_display_semibold, FontWeight.SemiBold),
)

/** JetBrains Mono (SIL OFL, лицензия в licenses/JetBrainsMono-OFL.txt): показания и буквы в «Приборе». */
val Mono = FontFamily(Font(R.font.jetbrains_mono_medium, FontWeight.Medium))

/** Тень, которая держит белый текст читаемым на любых обоях. */
val WallpaperShadow = Shadow(Color(0x73000000), Offset(0f, 1f), blurRadius = 10f)

/** Текст прямо на обоях: белый, с мягкой тенью. */
object WallpaperType {
    val clock = TextStyle(fontFamily = InterDisplay, fontWeight = FontWeight.Light, fontSize = 92.sp,
        lineHeight = 96.sp, letterSpacing = (-3).sp, color = Color.White, shadow = WallpaperShadow)
    val date = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 17.sp,
        lineHeight = 22.sp, letterSpacing = (-0.2).sp, color = Color.White.copy(alpha = 0.92f), shadow = WallpaperShadow)
    val app = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 18.sp,
        lineHeight = 22.sp, letterSpacing = (-0.2).sp, color = Color.White, shadow = WallpaperShadow)
    val appSmall = app.copy(fontSize = 16.sp, lineHeight = 20.sp)
    val letter = TextStyle(fontFamily = InterDisplay, fontWeight = FontWeight.SemiBold, fontSize = 30.sp,
        lineHeight = 34.sp, letterSpacing = (-0.5).sp, color = Color.White, shadow = WallpaperShadow)
    val rail = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
        lineHeight = 16.sp, color = Color.White, shadow = WallpaperShadow)
}

val JancherTypography = Typography(
    displayLarge = WallpaperType.clock,
    titleMedium = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 16.sp),
    bodyLarge = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 17.sp, lineHeight = 22.sp, letterSpacing = (-0.4).sp),
    bodyMedium = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 20.sp, letterSpacing = (-0.2).sp),
    labelLarge = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
    labelSmall = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 14.sp),
)
