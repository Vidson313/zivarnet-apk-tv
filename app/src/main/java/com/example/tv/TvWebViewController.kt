package com.example.tv

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.os.Message
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout

class TvWebViewController(
    private val viewModel: TvViewModel,
) {
    var webView: WebView? = null
        private set

    private var fullscreenContainer: FrameLayout? = null
    private var customView: View? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null

    @Volatile
    var isEditingInput: Boolean = false
        private set

    @SuppressLint("SetJavaScriptEnabled")
    fun createOrGetWebView(
        context: Context,
        fullscreenHost: FrameLayout,
    ): WebView {
        fullscreenContainer = fullscreenHost
        webView?.let { existing ->
            (existing.parent as? ViewGroup)?.removeView(existing)
            return existing
        }

        val wv = WebView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
            setBackgroundColor(Color.parseColor("#090C12"))
            setLayerType(View.LAYER_TYPE_HARDWARE, null)
            isFocusable = true
            isFocusableInTouchMode = true
            descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS

            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                mediaPlaybackRequiresUserGesture = false
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                useWideViewPort = true
                loadWithOverviewMode = true
                setSupportZoom(true)
                builtInZoomControls = false
                displayZoomControls = false
                setSupportMultipleWindows(true)
                javaScriptCanOpenWindowsAutomatically = false
                allowFileAccess = false
                allowContentAccess = false
                cacheMode = WebSettings.LOAD_DEFAULT
                userAgentString = DESKTOP_TV_USER_AGENT
            }

            val currentWebView = this
            CookieManager.getInstance().apply {
                setAcceptCookie(true)
                setAcceptThirdPartyCookies(currentWebView, true)
            }

            addJavascriptInterface(ZivarnetJsBridge(), "ZivarnetBridge")

            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?,
                ): Boolean {
                    val scheme = request?.url?.scheme?.lowercase() ?: return false
                    return scheme != "http" && scheme != "https"
                }

                override fun onPageStarted(
                    view: WebView?,
                    url: String?,
                    favicon: android.graphics.Bitmap?,
                ) {
                    super.onPageStarted(view, url, favicon)
                    isEditingInput = false
                    viewModel.onPageStarted(url)
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    viewModel.onPageFinished(url)
                    view?.evaluateJavascript(TvSpatialNavigationScript.injectionScript, null)
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?,
                ) {
                    super.onReceivedError(view, request, error)
                    if (request?.isForMainFrame == true) {
                        val code = error?.errorCode ?: ERROR_UNKNOWN
                        // Ignore aborted loads triggered by fast user navigation
                        if (code != -1 && code != ERROR_UNSUPPORTED_SCHEME) {
                            viewModel.onPageError(error?.description?.toString())
                        }
                    }
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    super.onProgressChanged(view, newProgress)
                    viewModel.onProgressChanged(newProgress)
                }

                override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                    if (view == null) {
                        callback?.onCustomViewHidden()
                        return
                    }
                    if (customView != null) {
                        callback?.onCustomViewHidden()
                        return
                    }
                    customView = view
                    customViewCallback = callback
                    fullscreenContainer?.apply {
                        removeAllViews()
                        addView(
                            view,
                            FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            ),
                        )
                        visibility = View.VISIBLE
                        requestFocus()
                    }
                    viewModel.setVideoFullscreen(true)
                }

                override fun onHideCustomView() {
                    val container = fullscreenContainer
                    customView?.let { container?.removeView(it) }
                    customView = null
                    container?.visibility = View.GONE
                    customViewCallback?.onCustomViewHidden()
                    customViewCallback = null
                    viewModel.setVideoFullscreen(false)
                    webView?.requestFocus()
                }

                override fun onPermissionRequest(request: PermissionRequest?) {
                    if (request == null) return
                    val protectedMedia = PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID
                    if (request.resources.contains(protectedMedia)) {
                        request.grant(arrayOf(protectedMedia))
                    } else {
                        request.deny()
                    }
                }

                override fun onCreateWindow(
                    view: WebView?,
                    isDialog: Boolean,
                    isUserGesture: Boolean,
                    resultMsg: Message?,
                ): Boolean {
                    if (!isUserGesture || resultMsg == null || view == null) return false
                    // Route legitimate target=_blank links into the main WebView cleanly
                    val tempWebView = WebView(view.context)
                    tempWebView.webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            popupView: WebView?,
                            request: WebResourceRequest?,
                        ): Boolean {
                            val targetUrl = request?.url?.toString()
                            if (!targetUrl.isNullOrBlank() &&
                                (targetUrl.startsWith("https://") || targetUrl.startsWith("http://"))
                            ) {
                                view.loadUrl(targetUrl)
                            }
                            popupView?.destroy()
                            return true
                        }
                    }
                    val transport = resultMsg.obj as? WebView.WebViewTransport ?: return false
                    transport.webView = tempWebView
                    resultMsg.sendToTarget()
                    return true
                }
            }

            loadUrl(TvBrowserUiState.HOME_URL)
        }

        webView = wv
        return wv
    }

    fun moveDpad(direction: DpadDirection) {
        webView?.evaluateJavascript(
            "window.__zivarnetTv && window.__zivarnetTv.move('${direction.jsName}');",
            null,
        )
    }

    fun activateFocused() {
        webView?.evaluateJavascript(
            "window.__zivarnetTv && window.__zivarnetTv.activate();",
            null,
        )
    }

    fun blurInputIfEditing() {
        isEditingInput = false
        webView?.evaluateJavascript(
            "window.__zivarnetTv && window.__zivarnetTv.blurInput();",
            null,
        )
    }

    fun sendMediaAction(action: String) {
        webView?.evaluateJavascript(
            "window.__zivarnetTv && window.__zivarnetTv.mediaAction('$action');",
            null,
        )
    }

    fun scrollCursorEdge(xNorm: Float, yNorm: Float) {
        webView?.evaluateJavascript(
            "window.__zivarnetTv && window.__zivarnetTv.scrollForCursor($xNorm, $yNorm);",
            null,
        )
    }

    fun dispatchCursorClick(xNorm: Float, yNorm: Float) {
        val targetView: View = customView ?: webView ?: return
        if (targetView.width <= 0 || targetView.height <= 0) return

        val xPx = xNorm.coerceIn(0.01f, 0.99f) * targetView.width
        val yPx = yNorm.coerceIn(0.01f, 0.99f) * targetView.height

        val downTime = SystemClock.uptimeMillis()
        val downEvent = MotionEvent.obtain(
            downTime,
            downTime,
            MotionEvent.ACTION_DOWN,
            xPx,
            yPx,
            0,
        )
        val upEvent = MotionEvent.obtain(
            downTime,
            downTime + 45L,
            MotionEvent.ACTION_UP,
            xPx,
            yPx,
            0,
        )
        targetView.dispatchTouchEvent(downEvent)
        targetView.dispatchTouchEvent(upEvent)
        downEvent.recycle()
        upEvent.recycle()
    }

    fun exitVideoFullscreen(): Boolean {
        if (customView == null) return false
        val container = fullscreenContainer
        customView?.let { container?.removeView(it) }
        customView = null
        container?.visibility = View.GONE
        customViewCallback?.onCustomViewHidden()
        customViewCallback = null
        viewModel.setVideoFullscreen(false)
        webView?.requestFocus()
        return true
    }

    fun canGoBack(): Boolean = webView?.canGoBack() == true

    fun goBack() {
        webView?.goBack()
    }

    fun reload() {
        viewModel.clearError()
        val current = webView?.url
        if (current.isNullOrBlank() || current == "about:blank") {
            webView?.loadUrl(TvBrowserUiState.HOME_URL)
        } else {
            webView?.reload()
        }
    }

    fun loadHome() {
        viewModel.clearError()
        webView?.loadUrl(TvBrowserUiState.HOME_URL)
    }

    fun onResume() {
        webView?.onResume()
        webView?.resumeTimers()
    }

    fun onPause() {
        webView?.onPause()
    }

    fun destroy() {
        exitVideoFullscreen()
        webView?.apply {
            stopLoading()
            (parent as? ViewGroup)?.removeView(this)
            removeJavascriptInterface("ZivarnetBridge")
            destroy()
        }
        webView = null
        fullscreenContainer = null
    }

    private inner class ZivarnetJsBridge {
        @JavascriptInterface
        fun onInputFocusChanged(editing: Boolean) {
            isEditingInput = editing
        }

        @JavascriptInterface
        fun onVideoStateChanged(playing: Boolean) {
            viewModel.setMediaPlaying(playing)
        }
    }

    companion object {
        private const val DESKTOP_TV_USER_AGENT =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    }
}
