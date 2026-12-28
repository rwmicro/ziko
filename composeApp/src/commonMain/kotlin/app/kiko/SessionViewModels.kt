package app.kiko

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel

/**
 * Les ViewModel d'une personne connectée. Rangés dans l'activité, ils survivraient à la déconnexion et
 * montreraient au compte suivant les partenaires et le quota du précédent : [clear] les jette.
 */
class SessionViewModels : ViewModel(), ViewModelStoreOwner {
    override val viewModelStore = ViewModelStore()

    fun clear() = viewModelStore.clear()

    override fun onCleared() = viewModelStore.clear()
}

@Composable
internal fun rememberSessionViewModels(): SessionViewModels = viewModel { SessionViewModels() }

@Composable
internal fun ProvideSessionViewModels(session: SessionViewModels, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalViewModelStoreOwner provides session, content = content)
}
