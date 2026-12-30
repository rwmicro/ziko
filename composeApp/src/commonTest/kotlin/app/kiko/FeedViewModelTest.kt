@file:OptIn(ExperimentalTime::class, ExperimentalCoroutinesApi::class)

package app.kiko

import app.kiko.data.AccountException
import app.kiko.data.DemoFeedService
import app.kiko.data.DemoLearnService
import app.kiko.data.DemoProfileService
import app.kiko.data.FeedService
import app.kiko.feed.FeedViewModel
import app.kiko.feed.FilTab
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest

class FeedViewModelTest {
    @Test
    fun loadsFeedSwitchesTabsAndHandlesOptimisticLikeAndDelete() = runTest {
        val feed = DemoFeedService()
        val vm = FeedViewModel(feed, DemoLearnService(), DemoProfileService(), this)
        advanceUntilIdle()

        val initial = vm.uiState.value.posts
        assertNotNull(initial)
        assertTrue(initial.isNotEmpty())

        // Like optimiste + confirmation serveur
        val target = initial.first()
        vm.like(target)
        advanceUntilIdle()
        val afterLike = vm.uiState.value.posts?.first { it.id == target.id }
        assertNotNull(afterLike)
        assertEquals(!target.liked, afterLike.liked)

        // Mise à jour du compteur de commentaires sur la liste et le fil ouvert
        vm.openPost(afterLike)
        vm.updateCommentCount(afterLike.id, 7)
        assertEquals(7, vm.uiState.value.opened?.comments)
        assertEquals(7, vm.uiState.value.posts?.first { it.id == afterLike.id }?.comments)

        // Suppression ferme aussi le fil ouvert
        vm.deletePost(afterLike)
        advanceUntilIdle()
        assertNull(vm.uiState.value.opened)
        assertTrue(vm.uiState.value.posts?.none { it.id == afterLike.id } == true)

        // Passage sur l'onglet Notes
        vm.selectTab(FilTab.Notes)
        advanceUntilIdle()
        assertEquals(FilTab.Notes, vm.uiState.value.tab)
        assertNotNull(vm.uiState.value.notes)
        assertEquals("A2", vm.uiState.value.paths["id"]?.currentLevel)

        // Une note ouverte est lue dans la liste, sans recharger
        val unread = vm.uiState.value.notes!!.first { !it.read }
        vm.noteOpened(unread.id)
        assertTrue(vm.uiState.value.notes!!.first { it.id == unread.id }.read)
    }

    @Test
    fun revertsOptimisticLikeOnServerFailureAndBoundsMediaCache() = runTest {
        val delegate = DemoFeedService()
        val flakyFeed =
            object : FeedService by delegate {
                override suspend fun like(postId: String, liked: Boolean): Int {
                    throw AccountException("Réseau indisponible")
                }

                override suspend fun media(path: String): ByteArray = ByteArray(128)
            }
        val vm = FeedViewModel(flakyFeed, DemoLearnService(), DemoProfileService(), this)
        advanceUntilIdle()

        val first = vm.uiState.value.posts!!.first()
        vm.like(first)
        advanceUntilIdle()
        // Revenu à l'état d'origine après échec réseau
        val reverted = vm.uiState.value.posts!!.first { it.id == first.id }
        assertEquals(first.liked, reverted.liked)
        assertEquals(first.likes, reverted.likes)

        // Plafond LRU de 36 médias respecté
        for (i in 1..45) {
            vm.loadMedia("feed/img_$i.jpg")
        }
        advanceUntilIdle()
        assertEquals(FeedViewModel.MAX_FEED_MEDIA_ENTRIES, vm.uiState.value.media.size)
        assertFalse(vm.uiState.value.media.containsKey("feed/img_1.jpg"))
        assertTrue(vm.uiState.value.media.containsKey("feed/img_45.jpg"))
    }
}
