package app.kiko

import app.kiko.i18n.AppLanguage
import app.kiko.i18n.DateWords
import app.kiko.i18n.decimalLabel
import app.kiko.i18n.manualUiLanguage
import app.kiko.i18n.setUiLanguage
import app.kiko.notifications.remainingLabel
import app.kiko.partners.countryName
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate

class AppLanguageTest {
    private var before: String? = null
    private val day = LocalDate(2026, 11, 4)

    @BeforeTest
    fun remember() {
        before = manualUiLanguage()
    }

    @AfterTest
    fun restore() = setUiLanguage(before)

    private fun <T> inEach(block: () -> T): Map<AppLanguage, T> = AppLanguage.entries.associateWith {
        setUiLanguage(it.code)
        block()
    }

    @Test
    fun deviceTagsFindTheirLanguage() {
        assertEquals(AppLanguage.Portuguese, AppLanguage.of("pt-BR"))
        assertEquals(AppLanguage.Indonesian, AppLanguage.of("in_ID"))
        assertEquals(AppLanguage.Japanese, AppLanguage.of("JA"))
        assertNull(AppLanguage.of("ko"))
        assertNull(AppLanguage.of(null))
        assertEquals(AppLanguage.English, AppLanguage.Default)
    }

    @Test
    fun datesFollowTheLanguage() {
        val long = inEach { DateWords.current().longDate(day, withYear = true) }
        assertEquals("4 novembre 2026", long[AppLanguage.French])
        assertEquals("4 November 2026", long[AppLanguage.Indonesian])
        assertEquals("4 November 2026", long[AppLanguage.English])
        assertEquals("4 de noviembre de 2026", long[AppLanguage.Spanish])
        assertEquals("4 de novembro de 2026", long[AppLanguage.Portuguese])
        assertEquals("2026年11月4日", long[AppLanguage.Japanese])
        val short = inEach { DateWords.current().fullShortDate(day) }
        assertEquals("Mer. 4 nov.", short[AppLanguage.French])
        assertEquals("11月4日(水)", short[AppLanguage.Japanese])
        assertEquals("04/11", inEach { DateWords.current().numericDate(day) }[AppLanguage.Spanish])
    }

    @Test
    fun everyLanguageHasSevenDaysAndTwelveMonths() {
        inEach { DateWords.current() }.forEach { (language, words) ->
            listOf(words.shortDays, words.longDays).forEach { assertEquals(7, it.distinct().size, "$language") }
            listOf(words.months, words.shortMonths).forEach { assertEquals(12, it.distinct().size, "$language") }
        }
    }

    @Test
    fun remainingTimeReadsNaturally() {
        val label = inEach { remainingLabel(135) }
        assertEquals("2 h 15", label[AppLanguage.French])
        assertEquals("2 jam 15 menit", label[AppLanguage.Indonesian])
        assertEquals("2 h 15 min", label[AppLanguage.English])
        assertEquals("2時間15分", label[AppLanguage.Japanese])
    }

    @Test
    fun ratingsUseTheRightSeparator() {
        val label = inEach { decimalLabel(4.8) }
        assertEquals("4,8", label[AppLanguage.French])
        assertEquals("4.8", label[AppLanguage.English])
        assertEquals("4.8", label[AppLanguage.Japanese])
    }

    @Test
    fun languagesAndCountriesHaveANameEverywhere() {
        val missing = inEach { Languages.all.filter { it.displayName().isBlank() }.map { it.code } }
        assertTrue(missing.values.all { it.isEmpty() }, "$missing")
        val french = inEach { Languages.byCode("fr")?.displayName() }
        assertEquals(AppLanguage.entries.size, french.values.toSet().size, "$french")
        assertEquals("日本", inEach { countryName("JP") }[AppLanguage.Japanese])
    }
}
