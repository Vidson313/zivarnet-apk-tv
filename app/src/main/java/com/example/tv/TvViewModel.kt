package com.example.tv

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class TvViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(TvBrowserUiState())
    val uiState: StateFlow<TvBrowserUiState> = _uiState.asStateFlow()

    private var toastHideJob: Job? = null
    private var hasShownLaunchTip = false

    fun onPageStarted(url: String?) {
        _uiState.update { state ->
            state.copy(
                currentUrl = url ?: state.currentUrl,
                isLoading = true,
                errorMessage = null,
            )
        }
    }

    fun onProgressChanged(progress: Int) {
        _uiState.update { state ->
            state.copy(
                loadingProgress = progress.coerceIn(0, 100),
                isLoading = progress < 100,
            )
        }
    }

    fun onPageFinished(url: String?) {
        _uiState.update { state ->
            state.copy(
                currentUrl = url ?: state.currentUrl,
                isLoading = false,
                loadingProgress = 100,
                hasInitialLoadFinished = true,
            )
        }
        if (!hasShownLaunchTip) {
            hasShownLaunchTip = true
            showTransientToast(R.string.mode_hint_long_press, durationMs = 3500L)
        }
    }

    fun onPageError(description: String?) {
        _uiState.update { state ->
            state.copy(
                isLoading = false,
                hasInitialLoadFinished = true,
                errorMessage = description?.takeIf { it.isNotBlank() } ?: "Network error",
            )
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null, isLoading = true, loadingProgress = 0) }
    }

    fun toggleNavigationMode() {
        val nextMode = if (_uiState.value.navigationMode == NavigationMode.DPAD_SMART) {
            NavigationMode.VIRTUAL_CURSOR
        } else {
            NavigationMode.DPAD_SMART
        }
        val toastRes = if (nextMode == NavigationMode.VIRTUAL_CURSOR) {
            R.string.mode_cursor_active
        } else {
            R.string.mode_dpad_active
        }
        _uiState.update { state ->
            state.copy(navigationMode = nextMode)
        }
        showTransientToast(toastRes, durationMs = 2400L)
    }

    fun moveCursor(dxNormalized: Float, dyNormalized: Float) {
        _uiState.update { state ->
            state.copy(
                cursorX = (state.cursorX + dxNormalized).coerceIn(0.01f, 0.99f),
                cursorY = (state.cursorY + dyNormalized).coerceIn(0.01f, 0.99f),
            )
        }
    }

    fun setVideoFullscreen(fullscreen: Boolean) {
        _uiState.update { it.copy(isVideoFullscreen = fullscreen) }
    }

    fun setMediaPlaying(playing: Boolean) {
        _uiState.update { it.copy(isMediaPlaying = playing) }
    }

    fun setShowExitDialog(show: Boolean) {
        _uiState.update { it.copy(showExitDialog = show) }
    }

    fun dismissToast() {
        toastHideJob?.cancel()
        _uiState.update { it.copy(modeToastMessageRes = null) }
    }

    private fun showTransientToast(messageRes: Int, durationMs: Long) {
        toastHideJob?.cancel()
        _uiState.update { it.copy(modeToastMessageRes = messageRes) }
        toastHideJob = viewModelScope.launch {
            delay(durationMs)
            _uiState.update { it.copy(modeToastMessageRes = null) }
        }
    }
}
