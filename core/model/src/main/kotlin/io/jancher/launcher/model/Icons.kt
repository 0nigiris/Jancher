package io.jancher.launcher.model

/** Цвет «из обоев»: конкретное значение берётся у системы в момент показа. */
const val COLOR_FROM_WALLPAPER = 0

/** Имена уходят в config.json: не переименовывать. */
enum class IconShape { SYSTEM, CIRCLE, SQUIRCLE, ROUNDED, SQUARE, TEARDROP, NONE }

/** ORIGINAL — как есть, GRAYSCALE — чёрно-белые, THEMED — одноцветные на цветной подложке. */
enum class IconTreatment { ORIGINAL, GRAYSCALE, THEMED }

/**
 * Своя иконка одного приложения: картинка из иконпака либо [Original] —
 * «оставить родную», даже когда для всех включён иконпак.
 */
sealed interface CustomIcon {

    data object Original : CustomIcon
    data class FromPack(val pack: String, val drawable: String) : CustomIcon

    fun asString(): String = when (this) {
        Original -> "original"
        is FromPack -> "$pack/$drawable"
    }

    companion object {
        fun parse(raw: String): CustomIcon? = when {
            raw == "original" -> Original
            raw.count { it == '/' } == 1 && !raw.startsWith("/") && !raw.endsWith("/") ->
                FromPack(raw.substringBefore('/'), raw.substringAfter('/'))
            else -> null
        }
    }
}
