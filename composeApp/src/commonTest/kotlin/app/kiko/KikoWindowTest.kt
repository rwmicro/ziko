package app.kiko

import androidx.compose.ui.unit.dp
import app.kiko.ui.components.KikoTwoPaneWidth
import app.kiko.ui.components.KikoWindow
import app.kiko.ui.components.listPaneWidth
import kotlin.test.Test
import kotlin.test.assertEquals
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

    @Test
    fun the_chat_list_is_roomier_but_always_leaves_a_phone_to_the_chat() {
        // Tablette couchée (1280 dp moins le rail), debout, et le plus étroit des écrans à deux panneaux.
        assertEquals(460.dp, listPaneWidth(1192.dp, roomy = true))
        assertEquals(400.dp, listPaneWidth(1192.dp, roomy = false))
        assertEquals(360.dp, listPaneWidth(712.dp, roomy = true))
        assertEquals(340.dp, listPaneWidth(KikoTwoPaneWidth, roomy = true))
    }
}
