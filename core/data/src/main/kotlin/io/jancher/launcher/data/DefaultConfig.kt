package io.jancher.launcher.data

import io.jancher.launcher.model.GroupLayout
import io.jancher.launcher.model.GroupRole
import io.jancher.launcher.model.GroupSort
import java.util.Locale

/**
 * Конфигурация первого запуска, как в Ниагаре: избранное, «#» для всего,
 * что не начинается с буквы, и отдельная группа на каждую букву.
 *
 * Буквы берутся из алфавита локали: на русском телефоне латиница и кириллица.
 * Пустые буквы на рельсе не показываются, так что лишних групп не видно.
 */
object DefaultConfig {

    private const val LATIN = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
    private const val CYRILLIC = "АБВГДЕЁЖЗИЙКЛМНОПРСТУФХЦЧШЩЪЫЬЭЮЯ"

    fun create(locale: Locale = Locale.getDefault()): LauncherConfig {
        val favorites = GroupConfig(
            id = 1L,
            title = if (locale.language == "ru") "Избранное" else "Favorites",
            position = 0,
            role = GroupRole.FAVORITES,
            layout = GroupLayout.LIST_COMFORT,
            sort = GroupSort.MANUAL,
            rule = null,
        )
        val rest = letterGroups(locale, firstId = 2L, firstPosition = 1)
        return LauncherConfig(groups = listOf(favorites) + rest, nextGroupId = 2L + rest.size)
    }

    /** «#» и по группе на букву. */
    private fun letterGroups(locale: Locale, firstId: Long, firstPosition: Int): List<GroupConfig> {
        var id = firstId
        var position = firstPosition
        val letters = LATIN + if (locale.language == "ru") CYRILLIC else ""
        return buildList {
            add(GroupConfig(id++, "#", position++, layout = GroupLayout.LIST_COMFORT, rule = RuleConfig.Unassigned))
            letters.forEach { c ->
                add(GroupConfig(id++, c.toString(), position++, layout = GroupLayout.LIST_COMFORT, rule = RuleConfig.Alpha(c, c)))
            }
        }
    }

    /**
     * Версия 1 делила алфавит на диапазоны по четыре буквы. Версия 2 — по букве.
     * Избранное и группы, созданные руками, остаются как были и встают перед «#».
     */
    fun migrate(config: LauncherConfig, locale: Locale = Locale.getDefault()): LauncherConfig {
        if (config.groups.isEmpty() || config.version >= LauncherConfig.CURRENT_VERSION) return config
        val generated: (GroupConfig) -> Boolean = { it.rule is RuleConfig.Alpha || it.rule == RuleConfig.Unassigned }
        val kept = config.groups.filterNot(generated).sortedBy { it.position }
            .mapIndexed { i, g -> g.copy(position = i) }
        val keptIds = kept.map { it.id }.toSet()
        val letters = letterGroups(locale, firstId = config.nextGroupId, firstPosition = kept.size)
        return config.copy(
            version = LauncherConfig.CURRENT_VERSION,
            groups = kept + letters,
            members = config.members.filter { it.groupId in keptIds },
            nextGroupId = config.nextGroupId + letters.size,
        )
    }
}
