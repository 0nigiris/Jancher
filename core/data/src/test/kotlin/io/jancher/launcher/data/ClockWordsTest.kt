package io.jancher.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ClockWordsTest {

    private fun ru(h: Int, m: Int) = ClockWords.of(h, m, russian = true).let { "${it.first} ${it.second}" }
    private fun en(h: Int, m: Int) = ClockWords.of(h, m, russian = false).let { "${it.first} ${it.second}" }

    @Test
    fun `склонения и род`() {
        assertEquals("двадцать один час двадцать одна минута", ru(21, 21))
        assertEquals("два часа две минуты", ru(2, 2))
        assertEquals("одиннадцать часов двенадцать минут", ru(11, 12))
        assertEquals("ноль часов тридцать две минуты", ru(0, 32))
        assertEquals("девять часов ровно", ru(9, 0))
        assertEquals("один час одиннадцать минут", ru(1, 11))
    }

    @Test
    fun `английский`() {
        assertEquals("nine o’clock", en(9, 0))
        assertEquals("twenty-one oh five", en(21, 5))
        assertEquals("twelve forty", en(12, 40))
    }

    @Test
    fun `любая минута суток читается`() {
        for (h in 0..23) for (m in 0..59) check(ru(h, m).isNotBlank() && en(h, m).isNotBlank())
    }
}
