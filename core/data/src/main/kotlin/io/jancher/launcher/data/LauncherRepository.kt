package io.jancher.launcher.data

import io.jancher.launcher.model.App
import io.jancher.launcher.model.ComponentKey
import io.jancher.launcher.model.Group
import io.jancher.launcher.model.GroupMember
import io.jancher.launcher.model.GroupRole
import io.jancher.launcher.model.GroupSort
import io.jancher.launcher.model.MemberKind
import io.jancher.launcher.model.Visibility
import io.jancher.launcher.platform.InstalledAppsSource
import io.jancher.launcher.platform.LauncherApp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.Dispatchers
import java.util.Locale

/** Состояние главного экрана: приложения, уже разложенные по группам. */
data class LauncherState(
    val groups: List<ComposedGroup>,
    val allApps: List<App>,
    val settings: Settings = Settings(),
    /** Свои иконки приложений: ключ приложения → значение из [AppPrefs.customIcon]. */
    val customIcons: Map<String, String> = emptyMap(),
    val widgets: List<WidgetConfig> = emptyList(),
)

/**
 * Соединяет то, что установлено (система), с тем, что решил пользователь
 * (конфигурация). Ниже этого слоя UI не спускается.
 */
class LauncherRepository(
    private val source: InstalledAppsSource,
    private val store: ConfigStore,
) {

    val state: Flow<LauncherState> =
        combine(source.observe(), store.config) { installed, config ->
            val effective = config.ensureInitialised()
            val apps = installed.toApps(effective.appPrefs)
            LauncherState(
                groups = GroupComposer.compose(apps, effective.toGroups(), effective.toMembers()),
                allApps = apps.sortedBy { it.displayLabel.lowercase() },
                settings = effective.settings,
                widgets = effective.widgets,
                customIcons = effective.appPrefs
                    .mapNotNull { (key, pref) -> pref.customIcon?.let { key to it } }.toMap(),
            )
        }.flowOn(Dispatchers.Default)

    /**
     * Первый запуск: пустая конфигурация превращается в набор групп
     * по алфавиту локали. Делается на лету, а не при установке, чтобы
     * смена языка системы до первого запуска не давала неверный алфавит.
     */
    suspend fun initialiseIfEmpty() {
        store.update { current ->
            current.ensureInitialised()
        }
        store.backup()
    }

    suspend fun updateSettings(transform: (Settings) -> Settings) {
        store.update { it.copy(settings = transform(it.settings)) }
    }

    suspend fun exportConfig(): String = ConfigJson.encode(store.config.first())

    /** false — файл не похож на настройки Jancher; текущие настройки остаются как были. */
    suspend fun importConfig(text: String): Boolean {
        val imported = ConfigJson.decodeForImport(text) ?: return false
        store.backup()
        // Номера виджетов из чужого файла здесь недействительны: остаются свои.
        store.update { current -> imported.ensureInitialised().copy(widgets = current.widgets) }
        return true
    }

    suspend fun widgetIds(): Set<Int> = store.config.first().widgets.map { it.id }.toSet()

    suspend fun updateWidgets(transform: (List<WidgetConfig>) -> List<WidgetConfig>) {
        store.update { it.copy(widgets = transform(it.widgets)) }
    }

    suspend fun setCustomIcon(key: ComponentKey, icon: String?) {
        store.update { config ->
            val id = key.asString()
            val pref = config.appPrefs[id] ?: AppPrefs()
            config.copy(appPrefs = config.appPrefs + (id to pref.copy(customIcon = icon)))
        }
    }

    suspend fun toggleFavorite(key: ComponentKey) {
        store.update { config ->
            val favorites = config.groups.firstOrNull { it.role == GroupRole.FAVORITES }
                ?: return@update config
            val existing = config.members.firstOrNull {
                it.groupId == favorites.id && it.key == key.asString() && it.kind == MemberKind.PINNED
            }
            if (existing != null) {
                config.copy(members = config.members - existing)
            } else {
                val position = config.members.count { it.groupId == favorites.id }
                config.copy(
                    members = config.members + MemberConfig(
                        groupId = favorites.id,
                        key = key.asString(),
                        kind = MemberKind.PINNED,
                        position = position,
                    ),
                )
            }
        }
    }

    suspend fun recordLaunch(key: ComponentKey) {
        store.update { config ->
            val id = key.asString()
            val pref = config.appPrefs[id] ?: AppPrefs()
            config.copy(appPrefs = config.appPrefs + (id to pref.copy(launchCount = pref.launchCount + 1)))
        }
    }

    suspend fun renameApp(key: ComponentKey, label: String?) {
        store.update { config ->
            val id = key.asString()
            val pref = config.appPrefs[id] ?: AppPrefs()
            config.copy(appPrefs = config.appPrefs + (id to pref.copy(customLabel = label?.trim()?.ifEmpty { null })))
        }
    }

    suspend fun updateGroup(id: Long, transform: (GroupConfig) -> GroupConfig) {
        store.update { config ->
            config.copy(groups = config.groups.map { if (it.id == id) transform(it) else it })
        }
    }

    /** Новая группа встаёт перед «Прочим», чтобы страховочная группа оставалась последней. */
    suspend fun createGroup(title: String): Long {
        var created = 0L
        store.update { config ->
            created = config.nextGroupId
            val sorted = config.groups.sortedBy { it.position }
            val tail = sorted.indexOfFirst { it.rule == RuleConfig.Unassigned }.takeIf { it >= 0 } ?: sorted.size
            val group = GroupConfig(id = created, title = title, position = 0, sort = GroupSort.MANUAL)
            val reordered = sorted.toMutableList().apply { add(tail, group) }
            config.copy(
                groups = reordered.mapIndexed { i, g -> g.copy(position = i) },
                nextGroupId = created + 1,
            )
        }
        return created
    }

    suspend fun deleteGroup(id: Long) {
        store.update { config ->
            config.copy(
                groups = config.groups.filter { it.id != id || it.role == GroupRole.FAVORITES },
                members = config.members.filter { it.groupId != id },
            )
        }
    }

    suspend fun moveGroup(id: Long, delta: Int) {
        store.update { config ->
            val sorted = config.groups.sortedBy { it.position }.toMutableList()
            val from = sorted.indexOfFirst { it.id == id }
            val to = from + delta
            if (from < 0 || to !in sorted.indices) return@update config
            sorted.add(to, sorted.removeAt(from))
            config.copy(groups = sorted.mapIndexed { i, g -> g.copy(position = i) })
        }
    }

    /**
     * Ручное решение «в группе / не в группе». Прежняя правка по этой паре стирается:
     * решение одно, последнее. Включение — PINNED даже если правило и так выбирает
     * приложение: тогда оно переживёт смену правила.
     */
    suspend fun setMembership(groupId: Long, key: ComponentKey, include: Boolean) {
        store.update { config ->
            val id = key.asString()
            val rest = config.members.filterNot { it.groupId == groupId && it.key == id }
            val position = (rest.filter { it.groupId == groupId }.maxOfOrNull { it.position } ?: -1) + 1
            config.copy(
                members = rest + MemberConfig(
                    groupId = groupId,
                    key = id,
                    kind = if (include) MemberKind.PINNED else MemberKind.EXCLUDED,
                    position = position,
                ),
            )
        }
    }

    /**
     * Ручной порядок: текущий порядок группы записывается целиком, затем элемент
     * сдвигается. Так «вверх/вниз» работает и для приложений, пришедших по правилу.
     */
    suspend fun moveApp(groupId: Long, order: List<ComponentKey>, key: ComponentKey, delta: Int) {
        val list = order.toMutableList()
        val from = list.indexOf(key)
        val to = from + delta
        if (from < 0 || to !in list.indices) return
        list.add(to, list.removeAt(from))
        store.update { config ->
            val ids = list.map { it.asString() }.toSet()
            val kept = config.members.filterNot { it.groupId == groupId && it.key in ids }
            config.copy(
                members = kept + list.mapIndexed { i, k ->
                    MemberConfig(groupId, k.asString(), MemberKind.PINNED, i)
                },
            )
        }
    }

    private fun LauncherConfig.ensureInitialised(): LauncherConfig =
        if (groups.isEmpty()) DefaultConfig.create(Locale.getDefault()) else DefaultConfig.migrate(this)

    private fun List<LauncherApp>.toApps(prefs: Map<String, AppPrefs>): List<App> =
        map { raw ->
            val pref = prefs[raw.key.asString()]
            App(
                key = raw.key,
                label = raw.label,
                visibility = pref?.visibility ?: Visibility.VISIBLE,
                customLabel = pref?.customLabel,
                categoryHint = raw.categoryHint,
                firstInstallTime = raw.firstInstallTime,
                isSystem = raw.isSystem,
                launchCount = pref?.launchCount ?: 0,
            )
        }

    private fun LauncherConfig.toGroups(): List<Group> =
        groups.sortedBy { it.position }.map { g ->
            Group(
                id = g.id,
                title = g.title,
                position = g.position,
                parentId = g.parentId,
                role = g.role,
                layout = g.layout,
                sort = g.sort,
                rule = g.rule?.toDomain(),
                showOnRail = g.showOnRail,
                hidden = g.hidden,
            )
        }

    private fun LauncherConfig.toMembers(): List<GroupMember> =
        members.mapNotNull { m ->
            val key = ComponentKey.parse(m.key) ?: return@mapNotNull null
            GroupMember(m.groupId, key, m.kind, m.position)
        }
}
