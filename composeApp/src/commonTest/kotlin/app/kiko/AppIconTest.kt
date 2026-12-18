package app.kiko

import app.kiko.main.AppIconVariant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AppIconTest {
    @Test
    fun `soleil est la variante par defaut et reste toujours debloquee`() {
        assertEquals(AppIconVariant.Sun, AppIconVariant.fromKey(null))
        assertEquals(AppIconVariant.Sun, AppIconVariant.fromKey("inconnue"))
        assertEquals(AppIconVariant.Sun, AppIconVariant.fromIosName(null))
        assertNull(AppIconVariant.Sun.iosIconName)
        assertFalse(AppIconVariant.Sun.isLocked(isPlus = false))
        assertFalse(AppIconVariant.Sun.isLocked(isPlus = true))
    }

    @Test
    fun `toutes les variantes ont des cles et alias Android distincts`() {
        val entries = AppIconVariant.entries
        assertEquals(entries.size, entries.map { it.key }.distinct().size)
        assertEquals(entries.size, entries.map { it.androidAliasClass }.distinct().size)
        val alternates = entries.filter { it != AppIconVariant.Sun }
        assertEquals(alternates.size, alternates.mapNotNull { it.iosIconName }.distinct().size)
        alternates.forEach { variant ->
            assertEquals(variant, AppIconVariant.fromKey(variant.key))
            assertEquals(variant, AppIconVariant.fromIosName(variant.iosIconName))
            assertTrue(variant.androidAliasClass.startsWith("app.kiko.android."))
            assertFalse(variant.isLocked(isPlus = true))
            assertEquals(FeatureFlags.PLUS_ENABLED, variant.isLocked(isPlus = false))
        }
    }
}
