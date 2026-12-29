package app.kiko

import androidx.compose.ui.unit.dp
import app.kiko.ui.components.KikoWindow
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Quelle mise en page pour quelle fenêtre : téléphone, téléphone couché, tablette. */
class KikoWindowTest {
    @Test
    fun a_phone_keeps_the_bottom_bar_and_sheets() {
        val phone = KikoWindow(412.dp, 900.dp)
        assertFalse(phone.hasRail)
        assertFalse(phone.isTablet)
    }

    @Test
    fun a_phone_on_its_side_gets_the_rail_but_no_dialogs() {
        val phone = KikoWindow(900.dp, 412.dp)
        assertTrue(phone.hasRail)
        assertFalse(phone.isTablet)
        assertFalse(phone.isLandscapeTablet)
        // Couché, le formulaire défile en entier ; debout, son bouton reste en bas.
        assertTrue(phone.isShort)
        assertFalse(KikoWindow(412.dp, 640.dp).isShort)
    }

    @Test
    fun a_tablet_is_landscape_only_when_wider_than_tall() {
        val upright = KikoWindow(800.dp, 1280.dp)
        assertTrue(upright.hasRail && upright.isTablet)
        assertFalse(upright.isLandscapeTablet)
        assertTrue(KikoWindow(1280.dp, 800.dp).isLandscapeTablet)
    }

    @Test
    fun a_narrow_split_screen_on_a_tablet_is_a_phone() {
        assertFalse(KikoWindow(400.dp, 800.dp).hasRail)
    }
}
