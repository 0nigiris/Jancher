package io.jancher.launcher.data

import io.jancher.launcher.model.GroupRole
import io.jancher.launcher.model.MemberKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class DefaultConfigTest {

    private val ru = Locale.forLanguageTag("ru")

    @Test
    fun `каждая буква — своя группа`() {
        val titles = DefaultConfig.create(ru).groups.map { it.title }
        assertEquals(listOf("Избранное", "#", "A", "B"), titles.take(4))
        assertTrue("Ё" in titles && "Я" in titles)
        assertEquals(1 + 1 + 26 + 33, titles.size)
    }

    @Test
    fun `миграция с диапазонов сохраняет избранное и свои группы`() {
        val old = LauncherConfig(
            version = 1,
            groups = listOf(
                GroupConfig(1, "Избранное", 0, role = GroupRole.FAVORITES),
                GroupConfig(2, "A–D", 1, rule = RuleConfig.Alpha('A', 'D')),
                GroupConfig(3, "Работа", 2),
                GroupConfig(4, "Прочее", 3, rule = RuleConfig.Unassigned),
            ),
            members = listOf(
                MemberConfig(1, "a/b", MemberKind.PINNED, 0),
                MemberConfig(2, "c/d", MemberKind.PINNED, 0),
            ),
            nextGroupId = 5,
        )
        val new = DefaultConfig.migrate(old, ru)
        assertEquals(listOf("Избранное", "Работа", "#", "A"), new.groups.take(4).map { it.title })
        assertEquals(new.groups.map { it.id }.toSet().size, new.groups.size)
        assertEquals(listOf(1L), new.members.map { it.groupId })
        assertEquals(new, DefaultConfig.migrate(new, ru))
    }
}
