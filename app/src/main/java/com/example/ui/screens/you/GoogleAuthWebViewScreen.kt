package com.example.ui.screens.you

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.os.Message
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import com.example.ui.icons.filled.VerifiedUser
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.auth.GoogleAuthConfig
import com.example.ui.components.LiquidGlassButton
import com.example.ui.components.LiquidGlassCard
import com.example.ui.theme.LocalLiquidGlassColors

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun GoogleAuthWebViewScreen(
    switchAccount: Boolean,
    viewModel: YouViewModel,
    onClose: () -> Unit,
    onLoginSuccess: () -> Unit
) {
    val context = LocalContext.current
    val glass = LocalLiquidGlassColors.current
    val isCompletingSignIn by viewModel.isSigningIn.collectAsStateWithLifecycle()
    val authErrorMessage by viewModel.authErrorMessage.collectAsStateWithLifecycle()

    var loadProgress by remember { mutableIntStateOf(0) }
    var isPageLoading by remember { mutableStateOf(true) }
    var canGoBack by remember { mutableStateOf(false) }
    var webViewBlockedDetected by remember { mutableStateOf(false) }
    var pageErrorMessage by remember { mutableStateOf<String?>(null) }
    var completionDispatched by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var cookiesReady by remember(switchAccount) { mutableStateOf(!switchAccount) }

    LaunchedEffect(switchAccount) {
        viewModel.prepareWebLogin(clearPreviousCookies = switchAccount)
        cookiesReady = true
    }

    fun inspectAndHandlePostLogin(url: String?) {
        if (url.isNullOrBlank() || completionDispatched) return
        if (GoogleAuthConfig.isWebViewBlockedUrl(url)) {
            webViewBlockedDetected = true
            return
        }
        if (GoogleAuthConfig.isYouTubePostLoginLandingUrl(url)) {
            val cookieManager = runCatching { CookieManager.getInstance() }.getOrNull() ?: return
            val youtubeCookies = cookieManager.getCookie("https://www.youtube.com").orEmpty()
            val mobileCookies = cookieManager.getCookie("https://m.youtube.com").orEmpty()
            val googleCookies = cookieManager.getCookie("https://accounts.google.com").orEmpty()
            val combinedYtCookies = if (youtubeCookies.length >= mobileCookies.length) {
                youtubeCookies
            } else {
                mobileCookies
            }
            if (GoogleAuthConfig.hasAuthenticatedYouTubeCookies(combinedYtCookies) ||
                GoogleAuthConfig.hasAuthenticatedYouTubeCookies(googleCookies)
            ) {
                completionDispatched = true
                viewModel.completeWebSignIn(
                    youtubeCookies = combinedYtCookies.ifBlank { mobileCookies },
                    googleCookies = googleCookies,
                    onCompleted = onLoginSuccess
                )
            }
        }
    }

    val handleBackNavigation: () -> Unit = {
        val currentWebView = webViewRef
        if (currentWebView != null && currentWebView.canGoBack() && !webViewBlockedDetected) {
            currentWebView.goBack()
        } else {
            onClose()
        }
    }

    BackHandler(onBack = handleBackNavigation)

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.let { wv ->
                wv.stopLoading()
                wv.webChromeClient = null
                wv.destroy()
            }
            webViewRef = null
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .testTag("google_auth_webview_screen"),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Minimalist Chrome-free Top Bar: ONLY Back, safe static title (NO URL bar), and Close
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = handleBackNavigation,
                    modifier = Modifier.testTag("auth_webview_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Geri",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }

                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        tint = Color(0xFF34D399),
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Google Hesabı Girişi",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("auth_webview_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Bağla",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            if (isPageLoading && loadProgress in 1..99) {
                LinearProgressIndicator(
                    progress = { loadProgress / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                )
            } else {
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                )
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (cookiesReady) {
                    AndroidView(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("google_auth_webview_container"),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )

                            runCatching {
                                val cookieManager = CookieManager.getInstance()
                                cookieManager.setAcceptCookie(true)
                                cookieManager.setAcceptThirdPartyCookies(this, true)
                            }

                            settings.apply {
                                javaScriptEnabled = true
                                domStorageEnabled = true
                                @Suppress("DEPRECATION")
                                databaseEnabled = true
                                useWideViewPort = true
                                loadWithOverviewMode = true
                                setSupportZoom(false)
                                builtInZoomControls = false
                                displayZoomControls = false
                                setSupportMultipleWindows(false)
                                javaScriptCanOpenWindowsAutomatically = false
                                allowFileAccess = false
                                allowContentAccess = false
                                @Suppress("DEPRECATION")
                                saveFormData = false
                                @Suppress("DEPRECATION")
                                savePassword = false
                                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                userAgentString = GoogleAuthConfig.MOBILE_USER_AGENT
                            }

                            // Disable link-copy / share context popup on long-press of anchors while keeping text input paste intact
                            setOnLongClickListener { view ->
                                val hitType = (view as? WebView)?.hitTestResult?.type
                                hitType == WebView.HitTestResult.SRC_ANCHOR_TYPE ||
                                    hitType == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE
                            }

                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    loadProgress = newProgress
                                    isPageLoading = newProgress < 100
                                    canGoBack = view?.canGoBack() == true
                                }

                                override fun onCreateWindow(
                                    view: WebView?,
                                    isDialog: Boolean,
                                    isUserGesture: Boolean,
                                    resultMsg: Message?
                                ): Boolean {
                                    // Never open external browser or popup windows
                                    return false
                                }
                            }

                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): Boolean {
                                    val targetUrl = request?.url?.toString().orEmpty()
                                    if (targetUrl.isBlank()) return true

                                    if (GoogleAuthConfig.isWebViewBlockedUrl(targetUrl)) {
                                        webViewBlockedDetected = true
                                        return true
                                    }

                                    // Keep all Google/YouTube auth navigation inside this WebView;
                                    // strictly block Chrome, intent://, and external non-Google URLs.
                                    if (!GoogleAuthConfig.isAllowedInAppAuthUrl(targetUrl)) {
                                        return true
                                    }

                                    inspectAndHandlePostLogin(targetUrl)
                                    return false
                                }

                                override fun onPageStarted(
                                    view: WebView?,
                                    url: String?,
                                    favicon: Bitmap?
                                ) {
                                    isPageLoading = true
                                    pageErrorMessage = null
                                    canGoBack = view?.canGoBack() == true
                                    inspectAndHandlePostLogin(url)
                                }

                                override fun doUpdateVisitedHistory(
                                    view: WebView?,
                                    url: String?,
                                    isReload: Boolean
                                ) {
                                    canGoBack = view?.canGoBack() == true
                                    inspectAndHandlePostLogin(url)
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    isPageLoading = false
                                    canGoBack = view?.canGoBack() == true
                                    val pageTitle = view?.title
                                    if (GoogleAuthConfig.isWebViewBlockedUrl(url.orEmpty()) ||
                                        GoogleAuthConfig.isWebViewBlockedPageContent(pageTitle)
                                    ) {
                                        webViewBlockedDetected = true
                                        return
                                    }
                                    inspectAndHandlePostLogin(url)
                                }

                                override fun onReceivedHttpError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    errorResponse: WebResourceResponse?
                                ) {
                                    if (request?.isForMainFrame == true && errorResponse?.statusCode == 403) {
                                        webViewBlockedDetected = true
                                    }
                                }

                                override fun onReceivedError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    error: WebResourceError?
                                ) {
                                    if (request?.isForMainFrame == true) {
                                        isPageLoading = false
                                        pageErrorMessage = error?.description?.toString()?.takeIf { it.isNotBlank() }
                                            ?: "Google giriş səhifəsi yüklənmədi. İnternet bağlantısını yoxlayın."
                                    }
                                }
                            }

                            webViewRef = this
                            loadUrl(GoogleAuthConfig.GOOGLE_YOUTUBE_SIGNIN_URL)
                        }
                    }
                )
                }

                if (isCompletingSignIn) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.92f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.padding(24.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(36.dp))
                            Text(
                                text = "Google hesabınız YouTube Go ilə sinxronlaşdırılır...",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = glass.textPrimary,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else if (webViewBlockedDetected) {
                    WebViewBlockedFallbackOverlay(
                        isBusy = isCompletingSignIn,
                        errorMessage = authErrorMessage,
                        onUseGoogleIdentity = {
                            viewModel.signInWithGoogleIdentityFallback(
                                uiContext = context,
                                onCompleted = onLoginSuccess
                            )
                        },
                        onRetryWebView = {
                            webViewBlockedDetected = false
                            pageErrorMessage = null
                            viewModel.clearAuthError()
                            webViewRef?.loadUrl(GoogleAuthConfig.GOOGLE_YOUTUBE_SIGNIN_URL)
                        },
                        onClose = onClose
                    )
                } else if (pageErrorMessage != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.96f))
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        LiquidGlassCard(
                            shape = RoundedCornerShape(24.dp),
                            elevated = true,
                            contentPadding = PaddingValues(20.dp)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = "Bağlantı xətası",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = glass.textPrimary
                                )
                                Text(
                                    text = pageErrorMessage.orEmpty(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = glass.textSecondary,
                                    textAlign = TextAlign.Center
                                )
                                LiquidGlassButton(
                                    onClick = {
                                        pageErrorMessage = null
                                        webViewRef?.loadUrl(GoogleAuthConfig.GOOGLE_YOUTUBE_SIGNIN_URL)
                                    },
                                    isAccent = true,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Yenidən yüklə", color = Color.White)
                                }
                                TextButton(onClick = onClose) {
                                    Text("Bağla")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WebViewBlockedFallbackOverlay(
    isBusy: Boolean,
    errorMessage: String?,
    onUseGoogleIdentity: () -> Unit,
    onRetryWebView: () -> Unit,
    onClose: () -> Unit
) {
    val glass = LocalLiquidGlassColors.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.97f))
            .padding(24.dp)
            .testTag("auth_webview_blocked_fallback"),
        contentAlignment = Alignment.Center
    ) {
        LiquidGlassCard(
            shape = RoundedCornerShape(26.dp),
            elevated = true,
            contentPadding = PaddingValues(22.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.VerifiedUser,
                    contentDescription = null,
                    tint = Color(0xFF34D399),
                    modifier = Modifier.size(44.dp)
                )
                Text(
                    text = "Təhlükəsiz Google Identity Girişi",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = glass.textPrimary,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Google daxili veb görünüşünü məhdudlaşdırdı. Xarici brauzer açmadan rəsmi Google Identity üsulu ilə təhlükəsiz daxil ola bilərsiniz.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = glass.textSecondary,
                    textAlign = TextAlign.Center
                )
                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center
                    )
                }
                LiquidGlassButton(
                    onClick = onUseGoogleIdentity,
                    enabled = !isBusy,
                    isAccent = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("auth_fallback_google_identity_button")
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(20.dp)
                        )
                    } else {
                        Text(
                            text = "Google Identity ilə daxil ol",
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    TextButton(onClick = onRetryWebView, enabled = !isBusy) {
                        Text("Yenidən cəhd et")
                    }
                    TextButton(onClick = onClose, enabled = !isBusy) {
                        Text("Bağla")
                    }
                }
            }
        }
    }
}
