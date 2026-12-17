package com.example

import android.annotation.SuppressLint
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.example.tv.DpadDirection
import com.example.tv.ModeToastPill
import com.example.tv.NavigationMode
import com.example.tv.TopLoadingBar
import com.example.tv.TvBrowserUiState
import com.example.tv.TvErrorOverlay
import com.example.tv.TvExitDialog
import com.example.tv.TvViewModel
import com.example.tv.TvWebViewController
import com.example.tv.VirtualCursorOverlay
import com.example.ui.theme.ZivarnetTvTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val viewModel: TvViewModel by viewModels()
    private lateinit var webController: TvWebViewController

    private var longPressJob: Job? = null
    private var longPressTriggered = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        configureTvImmersiveWindow()

        webController = TvWebViewController(viewModel)

        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    handleTvBackNavigation()
                }
            },
        )

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            LaunchedEffect(uiState.isVideoFullscreen, uiState.isMediaPlaying) {
                val keepOn = uiState.isVideoFullscreen || uiState.isMediaPlaying
                if (keepOn) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            ZivarnetTvTheme {
                ZivarnetTvScreen(
                    uiState = uiState,
                    webController = webController,
                    onRetry = { webController.reload() },
                    onGoHome = { webController.loadHome() },
                    onConfirmExit = { finish() },
                    onDismissExit = { viewModel.setShowExitDialog(false) },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        configureTvImmersiveWindow()
        webController.onResume()
    }

    override fun onPause() {
        super.onPause()
        webController.onPause()
    }

    override fun onDestroy() {
        longPressJob?.cancel()
        webController.destroy()
        super.onDestroy()
    }

    private fun configureTvImmersiveWindow() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }

    private fun handleTvBackNavigation() {
        val state = viewModel.uiState.value
        when {
            state.showExitDialog -> viewModel.setShowExitDialog(false)
            webController.exitVideoFullscreen() -> Unit
            webController.isEditingInput -> webController.blurInputIfEditing()
            webController.canGoBack() -> webController.goBack()
            else -> viewModel.setShowExitDialog(true)
        }
    }

    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val state = viewModel.uiState.value

        // When native TV error overlay or exit dialog is open, let Compose focus handle keys
        if (state.showExitDialog || state.errorMessage != null) {
            return super.dispatchKeyEvent(event)
        }

        val keyCode = event.keyCode

        // Hardware media keys on Google TV remotes always control active HTML5 video
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            val mediaAction = when (keyCode) {
                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> "play_pause"
                KeyEvent.KEYCODE_MEDIA_PLAY -> "play"
                KeyEvent.KEYCODE_MEDIA_PAUSE -> "pause"
                KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> "forward"
                KeyEvent.KEYCODE_MEDIA_REWIND -> "rewind"
                KeyEvent.KEYCODE_MEDIA_STOP -> "stop"
                else -> null
            }
            if (mediaAction != null) {
                webController.sendMediaAction(mediaAction)
                return true
            }

            // Dedicated Menu / Info / Bookmark keys toggle mouse pointer mode immediately
            if (keyCode == KeyEvent.KEYCODE_MENU ||
                keyCode == KeyEvent.KEYCODE_INFO ||
                keyCode == KeyEvent.KEYCODE_BOOKMARK
            ) {
                viewModel.toggleNavigationMode()
                return true
            }
        }

        // Long-press DPAD_CENTER / ENTER toggles between Smart D-Pad and Virtual Mouse Cursor
        if (isSelectKey(keyCode)) {
            when (event.action) {
                KeyEvent.ACTION_DOWN -> {
                    if (event.repeatCount == 0) {
                        longPressTriggered = false
                        longPressJob?.cancel()
                        longPressJob = lifecycleScope.launch {
                            delay(LONG_PRESS_MODE_TOGGLE_MS)
                            longPressTriggered = true
                            viewModel.toggleNavigationMode()
                        }
                    }
                    return true
                }

                KeyEvent.ACTION_UP -> {
                    longPressJob?.cancel()
                    if (longPressTriggered) {
                        longPressTriggered = false
                        return true
                    }
                    if (state.navigationMode == NavigationMode.VIRTUAL_CURSOR) {
                        webController.dispatchCursorClick(state.cursorX, state.cursorY)
                    } else if (state.isVideoFullscreen) {
                        // Toggle play/pause or pass to fullscreen player controls
                        webController.sendMediaAction("play_pause")
                    } else {
                        webController.activateFocused()
                    }
                    return true
                }
            }
        }

        // Directional D-Pad navigation
        if (event.action == KeyEvent.ACTION_DOWN && isDpadDirectionKey(keyCode)) {
            if (state.navigationMode == NavigationMode.VIRTUAL_CURSOR) {
                val accel = (1f + (event.repeatCount.coerceAtMost(10) * 0.25f))
                val stepX = 0.015f * accel
                val stepY = 0.022f * accel
                val (dx, dy) = when (keyCode) {
                    KeyEvent.KEYCODE_DPAD_UP -> 0f to -stepY
                    KeyEvent.KEYCODE_DPAD_DOWN -> 0f to stepY
                    KeyEvent.KEYCODE_DPAD_LEFT -> -stepX to 0f
                    KeyEvent.KEYCODE_DPAD_RIGHT -> stepX to 0f
                    else -> 0f to 0f
                }
                viewModel.moveCursor(dx, dy)
                val updated = viewModel.uiState.value
                webController.scrollCursorEdge(updated.cursorX, updated.cursorY)
                return true
            }

            if (state.isVideoFullscreen) {
                // In fullscreen video, Left/Right seeks -10s/+10s cleanly
                when (keyCode) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> {
                        webController.sendMediaAction("rewind")
                        return true
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        webController.sendMediaAction("forward")
                        return true
                    }
                }
                return super.dispatchKeyEvent(event)
            }

            // If typing inside an HTML text input, allow Left/Right caret movement
            if (webController.isEditingInput) {
                if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
                    return super.dispatchKeyEvent(event)
                }
                webController.blurInputIfEditing()
            }

            val dir = when (keyCode) {
                KeyEvent.KEYCODE_DPAD_UP -> DpadDirection.UP
                KeyEvent.KEYCODE_DPAD_DOWN -> DpadDirection.DOWN
                KeyEvent.KEYCODE_DPAD_LEFT -> DpadDirection.LEFT
                KeyEvent.KEYCODE_DPAD_RIGHT -> DpadDirection.RIGHT
                else -> null
            }
            if (dir != null) {
                webController.moveDpad(dir)
                return true
            }
        }

        return super.dispatchKeyEvent(event)
    }

    private fun isSelectKey(keyCode: Int): Boolean =
        keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
            keyCode == KeyEvent.KEYCODE_ENTER ||
            keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER ||
            keyCode == KeyEvent.KEYCODE_BUTTON_A ||
            keyCode == KeyEvent.KEYCODE_BUTTON_SELECT

    private fun isDpadDirectionKey(keyCode: Int): Boolean =
        keyCode == KeyEvent.KEYCODE_DPAD_UP ||
            keyCode == KeyEvent.KEYCODE_DPAD_DOWN ||
            keyCode == KeyEvent.KEYCODE_DPAD_LEFT ||
            keyCode == KeyEvent.KEYCODE_DPAD_RIGHT

    companion object {
        private const val LONG_PRESS_MODE_TOGGLE_MS = 550L
    }
}

@Composable
fun ZivarnetTvScreen(
    uiState: TvBrowserUiState,
    webController: TvWebViewController,
    onRetry: () -> Unit,
    onGoHome: () -> Unit,
    onConfirmExit: () -> Unit,
    onDismissExit: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("zivarnet_tv_root"),
    ) {
        AndroidView(
            factory = { context ->
                FrameLayout(context).apply {
                    val fullscreenHost = FrameLayout(context).apply {
                        visibility = View.GONE
                        setBackgroundColor(android.graphics.Color.BLACK)
                    }
                    val webView = webController.createOrGetWebView(context, fullscreenHost)
                    addView(
                        webView,
                        FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT,
                            FrameLayout.LayoutParams.MATCH_PARENT,
                        ),
                    )
                    addView(
                        fullscreenHost,
                        FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT,
                            FrameLayout.LayoutParams.MATCH_PARENT,
                        ),
                    )
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .testTag("zivarnet_webview_host"),
        )

        if (uiState.errorMessage != null) {
            TvErrorOverlay(
                onRetry = onRetry,
                onGoHome = onGoHome,
            )
        }

        VirtualCursorOverlay(
            cursorX = uiState.cursorX,
            cursorY = uiState.cursorY,
            visible = uiState.navigationMode == NavigationMode.VIRTUAL_CURSOR &&
                uiState.errorMessage == null &&
                !uiState.showExitDialog,
        )

        TopLoadingBar(
            isLoading = uiState.isLoading,
            progress = uiState.loadingProgress,
            modifier = Modifier.align(Alignment.TopCenter),
        )

        ModeToastPill(
            messageRes = uiState.modeToastMessageRes,
            modifier = Modifier.align(Alignment.BottomCenter),
        )

        if (uiState.showExitDialog) {
            TvExitDialog(
                onConfirmExit = onConfirmExit,
                onDismiss = onDismissExit,
            )
        }
    }
}
