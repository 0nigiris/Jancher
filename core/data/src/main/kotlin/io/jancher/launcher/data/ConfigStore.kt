package io.jancher.launcher.data

import android.content.Context
import android.util.Log
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.Serializer
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import io.jancher.launcher.model.GroupRole
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.io.InputStream
import java.io.OutputStream

/**
 * Хранилище конфигурации: один JSON-файл, записываемый атомарно.
 *
 * Повреждённый файл не должен ронять лаунчер: без домашнего экрана телефон
 * бесполезен. Поэтому нечитаемый файл откладывается в сторону, а настройки
 * берутся из копии, снятой при прошлом запуске.
 */
class ConfigStore(context: Context, scope: CoroutineScope) {

    private val file = File(context.filesDir, "config.json")
    private val backupFile = File(context.filesDir, "config.backup.json")

    private val store: DataStore<LauncherConfig> = DataStoreFactory.create(
        serializer = ConfigSerializer,
        corruptionHandler = ReplaceFileCorruptionHandler { error ->
            Log.e("Jancher", "Настройки не читаются, восстанавливаю из копии", error)
            runCatching { file.copyTo(File(file.parentFile, "config.broken.json"), overwrite = true) }
            runCatching { ConfigJson.decode(backupFile.readText()) }.getOrDefault(LauncherConfig())
        },
        scope = scope,
        produceFile = { file },
    )

    val config: Flow<LauncherConfig> get() = store.data

    suspend fun update(transform: (LauncherConfig) -> LauncherConfig) {
        store.updateData(transform)
    }

    /** Копия пишется через временный файл: обрыв записи не испортит прежнюю. */
    suspend fun backup() {
        val text = ConfigJson.encode(store.data.first())
        withContext(Dispatchers.IO) {
            runCatching {
                val tmp = File(backupFile.path + ".tmp")
                tmp.writeText(text)
                check(tmp.renameTo(backupFile))
            }.onFailure { Log.w("Jancher", "Копия настроек не записана", it) }
        }
    }
}

/** Один формат и для хранения, и для экспорта. */
object ConfigJson {

    private val json = Json {
        ignoreUnknownKeys = true
        // Незнакомое значение (файл от более новой версии) становится значением
        // по умолчанию, а не ошибкой чтения всего документа.
        coerceInputValues = true
        encodeDefaults = true
        prettyPrint = true
    }

    fun encode(config: LauncherConfig): String = json.encodeToString(LauncherConfig.serializer(), config)

    fun decode(text: String): LauncherConfig = json.decodeFromString(LauncherConfig.serializer(), text)

    /**
     * Чужой файл проверяется строже своего: `{}` — тоже корректный JSON,
     * но он молча стёр бы все группы.
     */
    fun decodeForImport(text: String): LauncherConfig? =
        runCatching { decode(text) }.getOrNull()?.takeIf { config ->
            val ids = config.groups.map { it.id }
            config.version in 1..LauncherConfig.CURRENT_VERSION &&
                config.groups.count { it.role == GroupRole.FAVORITES } == 1 &&
                ids.toSet().size == ids.size &&
                config.nextGroupId > ids.max()
        }
}

private object ConfigSerializer : Serializer<LauncherConfig> {

    // Пустая конфигурация, а не дефолтная: какие группы создать при первом
    // запуске, решает DefaultConfig, и это зависит от локали устройства.
    override val defaultValue = LauncherConfig()

    override suspend fun readFrom(input: InputStream): LauncherConfig =
        try {
            ConfigJson.decode(input.readBytes().decodeToString())
        } catch (e: IllegalArgumentException) { // включая SerializationException
            throw CorruptionException("Не удалось прочитать конфигурацию", e)
        }

    override suspend fun writeTo(t: LauncherConfig, output: OutputStream) {
        output.write(ConfigJson.encode(t).encodeToByteArray())
    }
}
