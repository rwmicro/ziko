package app.kiko.partners

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kiko.data.AccountException
import app.kiko.data.GreetingQuota
import app.kiko.data.Partner
import app.kiko.data.PartnerService
import app.kiko.data.describe
import app.kiko.resources.Res
import app.kiko.resources.err_unknown_short
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString

sealed interface PartnersLoad {
    data object Loading : PartnersLoad

    data class Failed(
        val message: String,
    ) : PartnersLoad

    @Immutable
    data class Ready(
        val partners: List<Partner>,
    ) : PartnersLoad
}

@Immutable
data class PartnersUiState(
    val load: PartnersLoad = PartnersLoad.Loading,
    val quota: GreetingQuota? = null,
    val filter: PartnerSheetFilter = PartnerSheetFilter(),
    val isFilterOpen: Boolean = false,
    val greetingPartner: Partner? = null,
    val toastMessage: String? = null,
    val isAddingLanguage: Boolean = false,
    val refreshing: Boolean = false,
)

@Suppress("TooManyFunctions") // une action de l'écran par fonction
class PartnersViewModel(
    private val service: PartnerService,
    coroutineScope: CoroutineScope? = null,
) : ViewModel() {
    private val scope = coroutineScope ?: viewModelScope

    private val _uiState = MutableStateFlow(PartnersUiState())
    val uiState: StateFlow<PartnersUiState> = _uiState.asStateFlow()

    init {
        loadSuggestions()
        loadQuota()
    }

    fun loadSuggestions() {
        scope.launch {
            _uiState.update { it.copy(load = PartnersLoad.Loading) }
            try {
                val list = service.suggestions()
                _uiState.update { it.copy(load = PartnersLoad.Ready(list)) }
            } catch (e: AccountException) {
                val msg = e.describe() ?: getString(Res.string.err_unknown_short)
                _uiState.update { it.copy(load = PartnersLoad.Failed(msg)) }
            }
        }
    }

    /** La liste tirée vers le bas : elle reste affichée pendant qu'on la recharge. */
    fun refresh() {
        if (_uiState.value.refreshing) return
        _uiState.update { it.copy(refreshing = true) }
        loadQuota()
        scope.launch {
            try {
                val list = service.suggestions()
                _uiState.update { it.copy(load = PartnersLoad.Ready(list)) }
            } catch (e: AccountException) {
                val msg = e.describe() ?: getString(Res.string.err_unknown_short)
                _uiState.update {
                    if (it.load is PartnersLoad.Ready) {
                        it.copy(toastMessage = msg)
                    } else {
                        it.copy(load = PartnersLoad.Failed(msg))
                    }
                }
            } finally {
                _uiState.update { it.copy(refreshing = false) }
            }
        }
    }

    fun loadQuota() {
        scope.launch {
            val q = service.greetingQuota()
            _uiState.update { it.copy(quota = q) }
        }
    }

    fun openFilters() {
        _uiState.update { it.copy(isFilterOpen = true) }
    }

    fun closeFilters() {
        _uiState.update { it.copy(isFilterOpen = false) }
    }

    fun applyFilter(filter: PartnerSheetFilter) {
        _uiState.update { it.copy(filter = filter, isFilterOpen = false) }
    }

    fun startGreeting(partner: Partner?) {
        _uiState.update { it.copy(greetingPartner = partner) }
    }

    fun showToast(msg: String?) {
        _uiState.update { it.copy(toastMessage = msg) }
    }

    fun dismissToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    fun setAddingLanguage(adding: Boolean) {
        _uiState.update { it.copy(isAddingLanguage = adding) }
    }

    fun onGreetedSuccess(partnerId: String? = null) {
        _uiState.update { current ->
            val updatedLoad = if (partnerId != null && current.load is PartnersLoad.Ready) {
                PartnersLoad.Ready(current.load.partners.filterNot { it.id == partnerId })
            } else {
                current.load
            }
            current.copy(load = updatedLoad, greetingPartner = null)
        }
        loadQuota()
    }
}
