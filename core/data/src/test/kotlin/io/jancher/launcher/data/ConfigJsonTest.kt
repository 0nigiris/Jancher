package io.jancher.launcher.data

import io.jancher.launcher.model.CustomIcon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Locale

class ConfigJsonTest {

    private val config = DefaultConfig.create(Locale.forLanguageTag("ru"))

    @Test
    fun `экспорт и импорт возвращают то же самое`() {
        val changed = config.copy(
            settings = Settings(clock = ClockSettings(ClockStyle.FLIP, 1.2f), icons = IconSettings(pack = "a.b")),
            appPrefs = mapOf("x/y#0" to AppPrefs(customIcon = "a.b/mail")),
        )
        assertEquals(changed, ConfigJson.decodeForImport(ConfigJson.encode(changed)))
    }

    @Test
    fun `чужие файлы не принимаются`() {
        assertNull(ConfigJson.decodeForImport(""))
        assertNull(ConfigJson.decodeForImport("{}"))
        assertNull(ConfigJson.decodeForImport("[1, 2]"))
        assertNull(ConfigJson.decodeForImport(ConfigJson.encode(config.copy(version = 99))))
        assertNull(ConfigJson.decodeForImport(ConfigJson.encode(config.copy(nextGroupId = 1))))
    }

    @Test
    fun `конфигурация 0_4_3 без новых полей читается`() {
        val old = """{"version":2,"groups":[],"settings":{"trueBlack":true},"nextGroupId":1}"""
        assertEquals(Settings(trueBlack = true), ConfigJson.decode(old).settings)
    }

    @Test
    fun `неизвестный стиль часов не ломает остальное`() {
        val s = ConfigJson.decode("""{"settings":{"trueBlack":true,"clock":{"style":"FROM_FUTURE","scale":1.2}}}""").settings
        assertEquals(ClockStyle.THIN, s.clock.style)
        assertEquals(1.2f, s.clock.scale)
        assertEquals(true, s.trueBlack)
    }

    @Test
    fun `своя иконка разбирается обратно`() {
        for (icon in listOf(CustomIcon.Original, CustomIcon.FromPack("a.b", "mail_1"))) {
            assertEquals(icon, CustomIcon.parse(icon.asString()))
        }
        assertNull(CustomIcon.parse("мусор"))
        assertNull(CustomIcon.parse("a/b/c"))
    }

    @Test
    fun `после обновления с 0_5_0 открывается Прибор, а часы и иконки остаются у Стекла`() {
        val s = ConfigJson.decode("""{"settings":{"clock":{"style":"FLIP"},"icons":{"pack":"a.b"}}}""").settings
        assertEquals(HomeLook.INSTRUMENT, s.look)
        assertEquals(ClockStyle.DOTS, s.activeClock.style)
        val glass = s.copy(look = HomeLook.GLASS)
        assertEquals(ClockStyle.FLIP, glass.activeClock.style)
        assertEquals("a.b", glass.activeIcons.pack)
        assertEquals(s.instrumentClock, glass.withClock(ClockSettings(ClockStyle.THIN)).instrumentClock)
    }
}
