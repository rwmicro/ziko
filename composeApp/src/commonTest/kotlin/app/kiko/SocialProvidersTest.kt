package app.kiko

import app.kiko.data.SocialProvider
import app.kiko.data.enabledSocialProviders
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails

class SocialProvidersTest {
    @Test
    fun onlyEmailEnabled() {
        val settings = """{"external":{"apple":false,"google":false,"email":true},"disable_signup":false}"""
        assertEquals(emptySet(), enabledSocialProviders(settings))
    }

    @Test
    fun enabledProvidersAreKept() {
        val googleOnly = """{"external":{"apple":false,"google":true}}"""
        assertEquals(setOf(SocialProvider.Google), enabledSocialProviders(googleOnly))
        val both = """{"external":{"apple":true,"google":true}}"""
        assertEquals(SocialProvider.entries.toSet(), enabledSocialProviders(both))
    }

    @Test
    fun missingProviderIsDisabled() {
        assertEquals(emptySet(), enabledSocialProviders("""{"external":{"email":true}}"""))
    }

    @Test
    fun anErrorAnswerIsNotAnEmptyList() {
        assertFails { enabledSocialProviders("""{"message":"No API key found in request"}""") }
    }
}
