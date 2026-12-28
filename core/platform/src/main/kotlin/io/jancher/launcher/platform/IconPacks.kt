package io.jancher.launcher.platform

import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.graphics.drawable.Drawable
import android.util.Log
import androidx.core.content.res.ResourcesCompat
import io.jancher.launcher.model.ComponentKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.util.concurrent.ConcurrentHashMap

data class IconPack(val packageName: String, val label: String)

/**
 * Иконпаки в общепринятом формате ADW/Nova: APK с картинками и файлом
 * `appfilter.xml`, где компоненту приложения сопоставлено имя картинки.
 */
class IconPacks(private val context: Context) {

    private class Loaded(val resources: Resources, val byComponent: Map<String, String>)

    private val loaded = ConcurrentHashMap<String, Loaded>()

    suspend fun installed(): List<IconPack> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        ACTIONS.flatMap { action ->
            runCatching { pm.queryIntentActivities(Intent(action), 0) }.getOrDefault(emptyList())
        }
            .distinctBy { it.activityInfo.packageName }
            .map { IconPack(it.activityInfo.packageName, it.activityInfo.applicationInfo.loadLabel(pm).toString()) }
            .sortedBy { it.label.lowercase() }
    }

    /** Имена всех картинок пака, для ручного выбора. */
    suspend fun drawables(pack: String): List<String> = withContext(Dispatchers.IO) {
        open(pack)?.byComponent?.values?.distinct()?.sorted().orEmpty()
    }

    /** Блокирующее чтение: вызывать вне главного потока. */
    fun iconFor(pack: String, key: ComponentKey): Drawable? =
        open(pack)?.byComponent?.get("${key.packageName}/${key.className}")?.let { drawable(pack, it) }

    /** Блокирующее чтение: вызывать вне главного потока. */
    fun drawable(pack: String, name: String): Drawable? = runCatching {
        val res = open(pack)?.resources ?: return null
        val id = res.getIdentifier(name, "drawable", pack)
        if (id == 0) null else ResourcesCompat.getDrawable(res, id, null)
    }.getOrNull()

    /** Пак могли обновить или удалить. */
    fun forget() = loaded.clear()

    private fun open(pack: String): Loaded? = loaded[pack] ?: runCatching {
        val res = context.packageManager.getResourcesForApplication(pack)
        Loaded(res, readFilter(res, pack)).also { loaded[pack] = it }
    }.onFailure { Log.w("Jancher", "Иконпак $pack не читается", it) }.getOrNull()

    private fun readFilter(res: Resources, pack: String): Map<String, String> {
        val id = res.getIdentifier("appfilter", "xml", pack)
        if (id != 0) return res.getXml(id).use { parse(it) }
        return res.assets.open("appfilter.xml").use { stream ->
            parse(XmlPullParserFactory.newInstance().newPullParser().apply { setInput(stream, null) })
        }
    }

    private fun parse(xml: XmlPullParser): Map<String, String> = buildMap {
        while (true) {
            when (xml.next()) {
                XmlPullParser.END_DOCUMENT -> return@buildMap
                XmlPullParser.START_TAG -> if (xml.name == "item") {
                    val component = xml.getAttributeValue(null, "component")?.let(::componentKey)
                    val drawable = xml.getAttributeValue(null, "drawable")
                    if (component != null && drawable != null) putIfAbsent(component, drawable)
                }
            }
        }
    }

    /** `ComponentInfo{пакет/класс}`; класс бывает сокращённым: `пакет/.Main`. */
    private fun componentKey(raw: String): String? {
        val body = raw.substringAfter('{', "").substringBefore('}')
        val pkg = body.substringBefore('/', "")
        val cls = body.substringAfter('/', "")
        if (pkg.isEmpty() || cls.isEmpty()) return null
        return pkg + "/" + if (cls.startsWith(".")) pkg + cls else cls
    }

    private companion object {
        val ACTIONS = listOf("org.adw.launcher.THEMES", "com.novalauncher.THEME")
    }
}
