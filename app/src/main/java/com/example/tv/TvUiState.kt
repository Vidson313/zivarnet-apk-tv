package com.example.tv

import androidx.annotation.StringRes

enum class NavigationMode {
    DPAD_SMART,
    VIRTUAL_CURSOR,
}

enum class DpadDirection(val jsName: String) {
    UP("up"),
    DOWN("down"),
    LEFT("left"),
    RIGHT("right"),
}

data class TvBrowserUiState(
    val currentUrl: String = HOME_URL,
    val isLoading: Boolean = true,
    val loadingProgress: Int = 0,
    val hasInitialLoadFinished: Boolean = false,
    val errorMessage: String? = null,
    val navigationMode: NavigationMode = NavigationMode.DPAD_SMART,
    val cursorX: Float = 0.5f,
    val cursorY: Float = 0.5f,
    @StringRes val modeToastMessageRes: Int? = null,
    val isVideoFullscreen: Boolean = false,
    val isMediaPlaying: Boolean = false,
    val showExitDialog: Boolean = false,
) {
    companion object {
        const val HOME_URL = "https://www.zivarnet.top/"
    }
}
