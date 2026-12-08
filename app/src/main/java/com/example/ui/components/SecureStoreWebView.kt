package com.example.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.StoreConfig
import com.example.ui.WebCommand
import com.example.util.ExternalIntents
import kotlinx.coroutines.flow.SharedFlow

private fun isTrustedStoreOrCheckoutHost(host: String?): Boolean {
    if (host.isNullOrBlank()) return false
    val normalized = host.lowercase()
    return StoreConfig.TRUSTED_CHECKOUT_HOST_SUFFIXES.any { suffix ->
        normalized == suffix || normalized.endsWith(".$suffix")
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SecureStoreWebView(
    webCommands: SharedFlow<WebCommand>,
    onPageStarted: (url: String?, canGoBack: Boolean) -> Unit,
    onPageFinished: (url: String?, canGoBack: Boolean) -> Unit,
    onProgressChanged: (progress: Int, canGoBack: Boolean) -> Unit,
    onMainFrameError: (errorCode: Int) -> Unit,
    onExternalLaunchFailed: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val latestOnPageStarted by rememberUpdatedState(onPageStarted)
    val latestOnPageFinished by rememberUpdatedState(onPageFinished)
    val latestOnProgressChanged by rememberUpdatedState(onProgressChanged)
    val latestOnMainFrameError by rememberUpdatedState(onMainFrameError)
    val latestOnExternalLaunchFailed by rememberUpdatedState(onExternalLaunchFailed)

    var pendingFileCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }

    // Zero-permission Android Photo Picker for any store image upload form
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        val callback = pendingFileCallback
        pendingFileCallback = null
        if (callback != null) {
            callback.onReceiveValue(if (uri != null) arrayOf(uri) else emptyArray())
        }
    }

    val webView = remember(context) {
        createConfiguredWebView(
            context = context,
            onPageStarted = { url, canGoBack -> latestOnPageStarted(url, canGoBack) },
            onPageFinished = { url, canGoBack -> latestOnPageFinished(url, canGoBack) },
            onProgressChanged = { progress, canGoBack -> latestOnProgressChanged(progress, canGoBack) },
            onMainFrameError = { code -> latestOnMainFrameError(code) },
            onExternalLaunchFailed = { latestOnExternalLaunchFailed() },
            onRequestFilePicker = { callback ->
                pendingFileCallback?.onReceiveValue(null)
                pendingFileCallback = callback
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            }
        )
    }

    LaunchedEffect(webCommands, webView) {
        webCommands.collect { command ->
            when (command) {
                WebCommand.GoHome -> {
                    webView.stopLoading()
                    webView.loadUrl(StoreConfig.STORE_URL)
                }

                WebCommand.GoBack -> {
                    if (webView.canGoBack()) {
                        webView.goBack()
                    }
                }

                WebCommand.Reload -> {
                    val url = webView.url
                    if (url.isNullOrBlank() || url == "about:blank") {
                        webView.loadUrl(StoreConfig.STORE_URL)
                    } else {
                        webView.reload()
                    }
                }
            }
        }
    }

    DisposableEffect(webView) {
        onDispose {
            pendingFileCallback?.onReceiveValue(null)
            pendingFileCallback = null
            webView.stopLoading()
            webView.destroy()
        }
    }

    AndroidView(
        factory = { webView },
        modifier = modifier
            .fillMaxSize()
            .testTag("store_webview")
    )
}

@SuppressLint("SetJavaScriptEnabled")
private fun createConfiguredWebView(
    context: Context,
    onPageStarted: (url: String?, canGoBack: Boolean) -> Unit,
    onPageFinished: (url: String?, canGoBack: Boolean) -> Unit,
    onProgressChanged: (progress: Int, canGoBack: Boolean) -> Unit,
    onMainFrameError: (errorCode: Int) -> Unit,
    onExternalLaunchFailed: () -> Unit,
    onRequestFilePicker: (ValueCallback<Array<Uri>>) -> Unit
): WebView {
    return WebView(context).apply {
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )

        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            useWideViewPort = true
            loadWithOverviewMode = true
            setSupportZoom(false)
            builtInZoomControls = false
            displayZoomControls = false
            cacheMode = WebSettings.LOAD_DEFAULT

            // Security hardening: block local file/content access & mixed plaintext content
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                safeBrowsingEnabled = true
            }
        }

        val storeWebView = this
        CookieManager.getInstance().apply {
            setAcceptCookie(true)
            setAcceptThirdPartyCookies(storeWebView, true)
        }

        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                val uri = request?.url ?: return true
                val scheme = uri.scheme?.lowercase() ?: return true
                val host = uri.host?.lowercase()

                // Strictly block dangerous or local schemes inside WebView
                if (scheme == "javascript" || scheme == "file" || scheme == "content" || scheme == "data") {
                    return true
                }

                // Upgrade plaintext laketomart.com links to HTTPS; refuse other cleartext HTTP URLs
                if (scheme == "http") {
                    if (isTrustedStoreOrCheckoutHost(host)) {
                        val upgraded = uri.buildUpon().scheme("https").build().toString()
                        view?.loadUrl(upgraded)
                    }
                    return true
                }

                if (scheme == "https") {
                    // Open WhatsApp links in WhatsApp app when tapped on the website
                    if (host == "wa.me" || host == "api.whatsapp.com" || host == "chat.whatsapp.com") {
                        val opened = ExternalIntents.openValidatedExternalUri(context, uri)
                        if (!opened) onExternalLaunchFailed()
                        return true
                    }

                    // Keep store & trusted checkout providers inside the app WebView
                    if (isTrustedStoreOrCheckoutHost(host)) {
                        return false
                    }

                    // Open other external HTTPS websites safely in system browser
                    val opened = ExternalIntents.openValidatedExternalUri(context, uri)
                    if (!opened) onExternalLaunchFailed()
                    return true
                }

                // Safely handle tel:, mailto:, upi:, whatsapp:, geo: links
                if (scheme in StoreConfig.ALLOWED_EXTERNAL_SCHEMES) {
                    val opened = ExternalIntents.openValidatedExternalUri(context, uri)
                    if (!opened) onExternalLaunchFailed()
                    return true
                }

                return true
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
                onPageStarted(url, view?.canGoBack() == true)
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                onPageFinished(url, view?.canGoBack() == true)
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?
            ) {
                super.onReceivedError(view, request, error)
                if (request?.isForMainFrame == true) {
                    onMainFrameError(error?.errorCode ?: ERROR_CONNECT)
                }
            }

            override fun onReceivedSslError(
                view: WebView?,
                handler: SslErrorHandler?,
                error: SslError?
            ) {
                // Never bypass SSL certificate verification
                handler?.cancel()
                onMainFrameError(ERROR_FAILED_SSL_HANDSHAKE)
            }
        }

        webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                super.onProgressChanged(view, newProgress)
                onProgressChanged(newProgress, view?.canGoBack() == true)
            }

            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback: ValueCallback<Array<Uri>>?,
                fileChooserParams: FileChooserParams?
            ): Boolean {
                if (filePathCallback == null) return false
                onRequestFilePicker(filePathCallback)
                return true
            }
        }

        loadUrl(StoreConfig.STORE_URL)
    }
}
