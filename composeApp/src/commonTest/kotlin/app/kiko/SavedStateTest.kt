package app.kiko

import androidx.compose.runtime.saveable.SaverScope
import app.kiko.learn.WordStage
import app.kiko.main.MainNavigator
import app.kiko.main.Route
import app.kiko.main.SettingsSection
import app.kiko.main.TAB_FEED
import app.kiko.main.TAB_ME
import app.kiko.onboarding.OnboardingState
import app.kiko.onboarding.OnboardingStep
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** Ce que l'app retrouve quand le système l'a fermée en arrière-plan. */
class SavedStateTest {
    private val scope = SaverScope { true }

    private fun saved(screen: Screen): String = with(Screen.Saver) { assertNotNull(scope.save(screen)) }

    @Test
    fun onboardingComesBackWithoutPasswordNorCode() {
        val state = OnboardingState(
            step = OnboardingStep.City,
            firstName = "Ayu",
            password = "Secret12345",
            code = "123456",
            nativeLanguages = setOf("id"),
            interests = setOf("Cuisine"),
        )
        val text = saved(Screen.Onboarding(state))
        assertFalse("Secret12345" in text)
        assertFalse("123456" in text)
        assertEquals(Screen.Onboarding(state.copy(password = "", code = "")), Screen.Saver.restore(text))
    }

    @Test
    fun homeGoesThroughLoadingSoTheSessionIsReadFirst() {
        assertEquals(Screen.Loading, Screen.Saver.restore(saved(Screen.Home("Ayu"))))
        assertEquals(Screen.SignIn, Screen.Saver.restore(saved(Screen.ResetPassword("a@b.fr"))))
        assertNull(Screen.Saver.restore("n'importe quoi"))
    }

    @Test
    fun navigatorKeepsTabSettingsAndRoutes() {
        val nav = MainNavigator(TAB_FEED)
        nav.selectTab(TAB_ME)
        nav.settings = SettingsSection.Account
        nav.push(Route.Path("id", null))
        nav.push(Route.Note("n1"))
        nav.push(Route.Notebook(stage = WordStage.Known))
        val back = assertNotNull(MainNavigator.restore(nav.save()))
        assertEquals(TAB_ME, back.tab)
        assertEquals(SettingsSection.Account, back.settings)
        assertEquals(nav.routes.toList(), back.routes.toList())
    }

    @Test
    fun selectingATabClosesWhatCoveredIt() {
        val nav = MainNavigator(TAB_FEED)
        nav.push(Route.Notebook())
        nav.selectTab(TAB_ME)
        assertEquals(0, nav.routes.size)
        nav.push(Route.NewPost(null))
        nav.published()
        assertEquals(1, nav.feedRefresh)
        assertEquals(0, nav.routes.size)
    }
}
