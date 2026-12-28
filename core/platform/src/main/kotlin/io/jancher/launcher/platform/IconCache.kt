package io.jancher.launcher.platform

import android.content.Context
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.os.Process
import android.util.LruCache
import androidx.core.graphics.drawable.toBitmap
import androidx.core.graphics.drawable.toDrawable
import io.jancher.launcher.model.ComponentKey
import io.jancher.launcher.model.CustomIcon
import io.jancher.launcher.model.IconShape
import io.jancher.launcher.model.IconTreatment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** Как рисовать иконки: общий вид и исключения для отдельных приложений. */
data class IconLook(
    val pack: String?,
    val shape: IconShape,
    val treatment: IconTreatment,
    val color: Int,
    /** Ключ приложения → [CustomIcon] строкой. */
    val custom: Map<String, String>,
)

/**
 * Кеш иконок в памяти.
 *
 * Считать иконку у чужого приложения дорого: это чтение ресурсов другого APK
 * и растеризация. При скролле списка на 250 приложений без кеша кадры
 * гарантированно проседают.
 *
 * Дисковый уровень появится, когда станет видно время холодного старта:
 * пока список приложений всё равно читается заново, экономить нечего.
 */
class IconCache(
    private val context: Context,
    private val iconSizePx: Int,
) {
    val packs = IconPacks(context)

    private val users = UserResolver(context)

    private val renderer = IconRenderer(context, iconSizePx)

    private val launcherApps: LauncherApps =
        context.getSystemService(LauncherApps::class.java)

    private val density: Int = context.resources.displayMetrics.densityDpi

    // Ограничение по памяти, а не по числу элементов: иконки разного размера
    // на разных плотностях отличаются в разы.
    private val memory = object : LruCache<String, Bitmap>(MEMORY_BUDGET_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
    }

    /** null, пока настройки не прочитаны: иначе на старте мелькнули бы иконки без пака. */
    private val _look = MutableStateFlow<IconLook?>(null)
    val look: StateFlow<IconLook?> = _look.asStateFlow()

    fun configure(value: IconLook) {
        if (_look.value == value) return
        _look.value = value
        memory.evictAll()
    }

    fun peek(key: ComponentKey): Bitmap? = _look.value?.let { memory.get(cacheKey(key, it)) }

    suspend fun load(key: ComponentKey): Bitmap? {
        val look = _look.filterNotNull().first()
        // Вид — часть ключа: загрузка, начатая до смены вида, не попадёт в новый кеш.
        val id = cacheKey(key, look)
        memory.get(id)?.let { return it }
        val bitmap = withContext(Dispatchers.IO) { runCatching { render(key, look) }.getOrNull() }
        if (bitmap != null && _look.value == look) memory.put(id, bitmap)
        return bitmap
    }

    /** Картинка пака для сетки выбора. */
    suspend fun preview(pack: String, drawable: String): Bitmap? = withContext(Dispatchers.IO) {
        runCatching { packs.drawable(pack, drawable)?.toBitmap(iconSizePx, iconSizePx) }.getOrNull()
    }

    private fun render(key: ComponentKey, look: IconLook): Bitmap? {
        val user = users.resolve(key) ?: return null
        val custom = look.custom[key.asString()]?.let(CustomIcon::parse)
        // Пак удалён или картинки в нём больше нет — берётся родная иконка.
        val packed: Drawable? = when (custom) {
            is CustomIcon.FromPack -> packs.drawable(custom.pack, custom.drawable)
            CustomIcon.Original -> null
            null -> look.pack?.let { packs.iconFor(it, key) }
        }
        val icon = packed ?: launcherApps.getActivityList(key.packageName, user)
            .firstOrNull { it.componentName.className == key.className }
            ?.getIcon(density) ?: return null

        val bitmap = renderer.render(icon, look.shape, look.treatment, look.color, fromPack = packed != null)
        if (user == Process.myUserHandle()) return bitmap
        // Значок рабочего профиля ставится поверх готовой иконки, чтобы маска его не срезала.
        return context.packageManager
            .getUserBadgedIcon(bitmap.toDrawable(context.resources), user)
            .toBitmap(iconSizePx, iconSizePx)
    }

    private fun cacheKey(key: ComponentKey, look: IconLook) = "${System.identityHashCode(look)}|${key.asString()}"

    private companion object {
        const val MEMORY_BUDGET_BYTES = 40 * 1024 * 1024
    }
}
