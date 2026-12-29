package com.nubo.nubo.ui.weather

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nubo.nubo.data.remote.AvailableUpdate
import com.nubo.nubo.data.remote.UpdateService.UpdateCheck
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class UpdateUiState(
    /** Versión que se ofrece; nula si no hay o si se ha dejado para más tarde. */
    val available: AvailableUpdate? = null,
    /** Cuánto se ha descargado, de 0 a 1, o nulo si no se está descargando. */
    val progress: Float? = null,
    val checking: Boolean = false,
    /** Lo que ha dicho una comprobación **manual** sin novedades. */
    val manualResult: UpdateCheck? = null,
)

/**
 * Comprobación y descarga de la versión nueva.
 *
 * Aparte de la composición, para que girar el móvil no corte la descarga ni
 * vuelva a ofrecer lo que ya se dejó para más tarde.
 */
class UpdateViewModel(
    private val check: suspend () -> UpdateCheck,
    private val install: suspend (url: String, onProgress: (Float) -> Unit) -> Boolean,
) : ViewModel() {

    private val _uiState = MutableStateFlow(UpdateUiState())
    val uiState: StateFlow<UpdateUiState> = _uiState.asStateFlow()

    // La del arranque no la ha pedido nadie: solo habla si hay algo que instalar.
    private val startupCheck = viewModelScope.launch {
        (check() as? UpdateCheck.Available)?.let { found -> _uiState.update { it.copy(available = found.update) } }
    }

    fun checkNow() {
        if (_uiState.value.checking) return
        // Si llegara después, repetiría lo que aquí se deje para más tarde.
        startupCheck.cancel()
        _uiState.update { it.copy(checking = true) }
        viewModelScope.launch {
            val result = check()
            _uiState.update {
                if (result is UpdateCheck.Available) {
                    it.copy(checking = false, available = result.update)
                } else {
                    it.copy(checking = false, manualResult = result)
                }
            }
        }
    }

    fun install() {
        val state = _uiState.value
        val update = state.available ?: return
        if (state.progress != null) return
        _uiState.update { it.copy(progress = 0f) }
        viewModelScope.launch {
            val done = install(update.downloadUrl) { progress -> _uiState.update { it.copy(progress = progress) } }
            // Al lanzar el instalador el diálogo ya no pinta nada.
            _uiState.update { it.copy(progress = null, available = if (done) null else it.available) }
        }
    }

    /** «Más tarde». Mientras descarga no se puede: dejaría un APK a medias. */
    fun postpone() = _uiState.update { if (it.progress == null) it.copy(available = null) else it }

    fun dismissResult() = _uiState.update { it.copy(manualResult = null) }
}
