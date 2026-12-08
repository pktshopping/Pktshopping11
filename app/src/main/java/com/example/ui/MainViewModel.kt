package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppLanguage
import com.example.data.LanguagePreferencesRepository
import com.example.data.NetworkMonitor
import com.example.data.StoreConfig
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class MainDestination {
    STORE,
    CONTACT
}

sealed interface WebLoadError {
    data object None : WebLoadError
    data object Offline : WebLoadError
    data class ConnectionFailed(val errorCode: Int = 0) : WebLoadError
}

sealed interface WebCommand {
    data object GoHome : WebCommand
    data object GoBack : WebCommand
    data object Reload : WebCommand
}

data class MainUiState(
    val showSplash: Boolean = true,
    val language: AppLanguage = AppLanguage.ENGLISH,
    val destination: MainDestination = MainDestination.STORE,
    val isOnline: Boolean = true,
    val isWebLoading: Boolean = true,
    val webProgress: Int = 0,
    val canGoBack: Boolean = false,
    val currentUrl: String = StoreConfig.STORE_URL,
    val webError: WebLoadError = WebLoadError.None,
    val hasCompletedInitialLoad: Boolean = false
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val languageRepository = LanguagePreferencesRepository(application)
    private val networkMonitor = NetworkMonitor(application)

    private val _uiState = MutableStateFlow(
        MainUiState(isOnline = networkMonitor.isCurrentlyConnected())
    )
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private val _webCommands = MutableSharedFlow<WebCommand>(extraBufferCapacity = 8)
    val webCommands: SharedFlow<WebCommand> = _webCommands.asSharedFlow()

    init {
        viewModelScope.launch {
            languageRepository.selectedLanguage.collect { lang ->
                _uiState.update { it.copy(language = lang) }
            }
        }

        viewModelScope.launch {
            networkMonitor.isOnline.collect { online ->
                val wasOfflineWithError =
                    !_uiState.value.isOnline || _uiState.value.webError is WebLoadError.Offline
                _uiState.update { current ->
                    val updatedError = when {
                        !online && !current.hasCompletedInitialLoad -> WebLoadError.Offline
                        online && current.webError is WebLoadError.Offline -> WebLoadError.None
                        else -> current.webError
                    }
                    current.copy(isOnline = online, webError = updatedError)
                }
                if (online && wasOfflineWithError) {
                    _webCommands.tryEmit(WebCommand.Reload)
                }
            }
        }

        // Smooth branded splash experience while WebView warms up in the background
        viewModelScope.launch {
            delay(1850L)
            _uiState.update { it.copy(showSplash = false) }
        }
    }

    fun toggleLanguage() {
        val next = _uiState.value.language.toggled()
        setLanguage(next)
    }

    fun setLanguage(language: AppLanguage) {
        _uiState.update { it.copy(language = language) }
        viewModelScope.launch {
            languageRepository.setLanguage(language)
        }
    }

    fun openContact() {
        _uiState.update { it.copy(destination = MainDestination.CONTACT) }
    }

    fun navigateHome() {
        val online = networkMonitor.isCurrentlyConnected()
        _uiState.update {
            it.copy(
                destination = MainDestination.STORE,
                isOnline = online,
                webError = if (online) WebLoadError.None else WebLoadError.Offline
            )
        }
        if (online) {
            _webCommands.tryEmit(WebCommand.GoHome)
        }
    }

    fun openStoreWithoutReset() {
        _uiState.update { it.copy(destination = MainDestination.STORE) }
    }

    fun navigateBack(): Boolean {
        val state = _uiState.value
        if (state.destination == MainDestination.CONTACT) {
            _uiState.update { it.copy(destination = MainDestination.STORE) }
            return true
        }
        if (state.canGoBack) {
            _webCommands.tryEmit(WebCommand.GoBack)
            return true
        }
        return false
    }

    fun reloadStore() {
        val online = networkMonitor.isCurrentlyConnected()
        _uiState.update {
            it.copy(
                destination = MainDestination.STORE,
                isOnline = online,
                webError = if (online) WebLoadError.None else WebLoadError.Offline,
                isWebLoading = online
            )
        }
        if (online) {
            _webCommands.tryEmit(WebCommand.Reload)
        }
    }

    fun onPageStarted(url: String?, canGoBack: Boolean) {
        _uiState.update {
            it.copy(
                isWebLoading = true,
                currentUrl = url ?: it.currentUrl,
                canGoBack = canGoBack,
                webError = WebLoadError.None
            )
        }
    }

    fun onPageFinished(url: String?, canGoBack: Boolean) {
        _uiState.update {
            it.copy(
                isWebLoading = false,
                webProgress = 100,
                currentUrl = url ?: it.currentUrl,
                canGoBack = canGoBack,
                hasCompletedInitialLoad = if (it.webError == WebLoadError.None) true else it.hasCompletedInitialLoad
            )
        }
    }

    fun onProgressChanged(progress: Int, canGoBack: Boolean) {
        _uiState.update {
            it.copy(
                webProgress = progress.coerceIn(0, 100),
                isWebLoading = progress < 100,
                canGoBack = canGoBack
            )
        }
    }

    fun onMainFrameError(errorCode: Int) {
        val online = networkMonitor.isCurrentlyConnected()
        _uiState.update {
            it.copy(
                isOnline = online,
                isWebLoading = false,
                webError = if (!online) WebLoadError.Offline else WebLoadError.ConnectionFailed(errorCode)
            )
        }
    }
}
