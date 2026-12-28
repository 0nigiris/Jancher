package io.jancher.launcher.data

/** Время словами: первая строка — часы, вторая — минуты. */
object ClockWords {

    fun of(hour: Int, minute: Int, russian: Boolean): Pair<String, String> =
        if (russian) russian(hour, minute) else english(hour, minute)

    private val RU = listOf(
        "ноль", "один", "два", "три", "четыре", "пять", "шесть", "семь", "восемь", "девять",
        "десять", "одиннадцать", "двенадцать", "тринадцать", "четырнадцать", "пятнадцать",
        "шестнадцать", "семнадцать", "восемнадцать", "девятнадцать",
    )
    private val RU_TENS = listOf("", "", "двадцать", "тридцать", "сорок", "пятьдесят")

    private val EN = listOf(
        "zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine",
        "ten", "eleven", "twelve", "thirteen", "fourteen", "fifteen",
        "sixteen", "seventeen", "eighteen", "nineteen",
    )
    private val EN_TENS = listOf("", "", "twenty", "thirty", "forty", "fifty")

    private fun russian(h: Int, m: Int): Pair<String, String> {
        val hours = number(h, RU, RU_TENS, " ") + " " + plural(h, "час", "часа", "часов")
        if (m == 0) return hours to "ровно"
        // «Минута» женского рода: одна, две — вместо один, два.
        val words = number(m, RU, RU_TENS, " ")
            .replace(Regex("(^| )один$"), "$1одна").replace(Regex("(^| )два$"), "$1две")
        return hours to words + " " + plural(m, "минута", "минуты", "минут")
    }

    private fun english(h: Int, m: Int): Pair<String, String> = number(h, EN, EN_TENS, "-") to when {
        m == 0 -> "o’clock"
        m < 10 -> "oh " + EN[m]
        else -> number(m, EN, EN_TENS, "-")
    }

    private fun number(n: Int, units: List<String>, tens: List<String>, glue: String): String = when {
        n < 20 -> units[n]
        n % 10 == 0 -> tens[n / 10]
        else -> tens[n / 10] + glue + units[n % 10]
    }

    private fun plural(n: Int, one: String, few: String, many: String): String = when {
        n % 100 in 11..14 -> many
        n % 10 == 1 -> one
        n % 10 in 2..4 -> few
        else -> many
    }
}
