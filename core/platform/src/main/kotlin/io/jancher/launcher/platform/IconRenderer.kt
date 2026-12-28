package io.jancher.launcher.platform

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.createBitmap
import io.jancher.launcher.model.COLOR_FROM_WALLPAPER
import io.jancher.launcher.model.IconShape
import io.jancher.launcher.model.IconTreatment
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

/** Рисует иконку в выбранной форме и цвете. */
class IconRenderer(private val context: Context, private val size: Int) {

    /** @param fromPack картинка из иконпака: её форму задал автор, маска не нужна. */
    fun render(source: Drawable, shape: IconShape, treatment: IconTreatment, color: Int, fromPack: Boolean): Bitmap {
        val icon = source.mutate()
        return when (treatment) {
            IconTreatment.THEMED -> themed(icon, shape, color)
            else -> {
                val plain = if (fromPack) draw(icon) else shaped(icon, shape)
                if (treatment == IconTreatment.GRAYSCALE) filtered(plain, grayscale()) else plain
            }
        }
    }

    private fun draw(icon: Drawable): Bitmap = bitmap { canvas ->
        icon.setBounds(0, 0, size, size)
        icon.draw(canvas)
    }

    private fun shaped(icon: Drawable, shape: IconShape): Bitmap = when {
        shape == IconShape.SYSTEM -> draw(icon)
        icon is AdaptiveIconDrawable -> {
            val layers = bitmap { canvas ->
                if (shape != IconShape.NONE) icon.background?.drawLayer(canvas)
                icon.foreground?.drawLayer(canvas)
            }
            if (shape == IconShape.NONE) layers else masked(layers, shape)
        }
        shape == IconShape.NONE -> draw(icon)
        // Старая иконка без слоёв: уменьшается и кладётся на белую подложку нужной формы.
        else -> masked(
            bitmap { canvas ->
                canvas.drawColor(Color.WHITE)
                val inset = (size * LEGACY_INSET).toInt()
                icon.setBounds(inset, inset, size - inset, size - inset)
                icon.draw(canvas)
            },
            shape,
        )
    }

    private fun themed(icon: Drawable, shape: IconShape, color: Int): Bitmap {
        val hue = if (color == COLOR_FROM_WALLPAPER) context.getColor(android.R.color.system_accent1_200) else color
        val plate = ColorUtils.blendARGB(hue, Color.BLACK, 0.84f)
        val glyph = ColorUtils.blendARGB(hue, Color.WHITE, 0.25f)
        val layer = if (Build.VERSION.SDK_INT >= 33) (icon as? AdaptiveIconDrawable)?.monochrome else null
        val art = bitmap { canvas ->
            if (shape != IconShape.NONE) canvas.drawColor(plate)
            if (layer != null) {
                layer.mutate().apply { setTint(glyph) }.drawLayer(canvas)
            } else {
                // Одноцветного слоя нет: яркость исходной иконки перекрашивается в тон.
                val adaptive = icon as? AdaptiveIconDrawable
                val base = bitmap { c ->
                    if (adaptive?.foreground != null) {
                        adaptive.foreground.drawLayer(c)
                    } else {
                        val inset = (size * LEGACY_INSET).toInt()
                        icon.setBounds(inset, inset, size - inset, size - inset)
                        icon.draw(c)
                    }
                }
                canvas.drawBitmap(filtered(base, tinted(glyph)), 0f, 0f, null)
            }
        }
        if (shape == IconShape.NONE) return art
        return masked(art, if (shape == IconShape.SYSTEM) IconShape.SQUIRCLE else shape)
    }

    /** Слой адаптивной иконки больше видимой области в полтора раза: 108dp против 72dp. */
    private fun Drawable.drawLayer(canvas: Canvas) {
        val extra = size / 4
        setBounds(-extra, -extra, size + extra, size + extra)
        draw(canvas)
    }

    private fun masked(art: Bitmap, shape: IconShape): Bitmap = bitmap { canvas ->
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        canvas.drawPath(outline(shape), paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(art, 0f, 0f, paint)
    }

    private fun outline(shape: IconShape): Path {
        val s = size.toFloat()
        val path = Path()
        when (shape) {
            IconShape.CIRCLE -> path.addCircle(s / 2, s / 2, s / 2, Path.Direction.CW)
            IconShape.ROUNDED -> path.addRoundRect(0f, 0f, s, s, s * 0.22f, s * 0.22f, Path.Direction.CW)
            IconShape.SQUARE -> path.addRoundRect(0f, 0f, s, s, s * 0.08f, s * 0.08f, Path.Direction.CW)
            IconShape.TEARDROP -> {
                val r = s / 2
                path.addRoundRect(0f, 0f, s, s, floatArrayOf(r, r, r, r, s * 0.12f, s * 0.12f, r, r), Path.Direction.CW)
            }
            // Суперэллипс: стык прямой и дуги не виден, в отличие от скруглённого квадрата.
            else -> {
                for (i in 0 until 180) {
                    val a = Math.toRadians(i * 2.0)
                    val x = s / 2 * (1 + curve(cos(a)))
                    val y = s / 2 * (1 + curve(sin(a)))
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
            }
        }
        return path
    }

    private fun curve(v: Double): Float = (sign(v) * abs(v).pow(2.0 / 5.0)).toFloat()

    private fun filtered(art: Bitmap, matrix: ColorMatrix): Bitmap = bitmap { canvas ->
        canvas.drawBitmap(art, 0f, 0f, Paint().apply { colorFilter = ColorMatrixColorFilter(matrix) })
    }

    private fun grayscale() = ColorMatrix().apply { setSaturation(0f) }

    /** Яркость сжата в верхнюю часть диапазона: тёмный рисунок не должен слиться с подложкой. */
    private fun tinted(color: Int) = grayscale().apply {
        fun channel(value: Int) = value / 255f * 0.65f
        fun floor(value: Int) = value * 0.35f
        postConcat(
            ColorMatrix(
                floatArrayOf(
                    channel(Color.red(color)), 0f, 0f, 0f, floor(Color.red(color)),
                    0f, channel(Color.green(color)), 0f, 0f, floor(Color.green(color)),
                    0f, 0f, channel(Color.blue(color)), 0f, floor(Color.blue(color)),
                    0f, 0f, 0f, 1f, 0f,
                ),
            ),
        )
    }

    private inline fun bitmap(block: (Canvas) -> Unit): Bitmap = createBitmap(size, size).also { block(Canvas(it)) }

    private companion object {
        const val LEGACY_INSET = 0.16f
    }
}
