package com.lionne.tv.feature.gamingbrowser

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.lionne.tv.core.designsystem.ClairineClickable
import com.lionne.tv.core.designsystem.ClairineColors
import com.lionne.tv.core.designsystem.holoGlass
import java.io.ByteArrayInputStream
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Navigateur intégré du Gaming Hub, pour les services de cloud gaming sans application sur la TV.
 * Repris de la préversion de ChatGPT : barre d'outils, mode curseur (◀ ▶ ▲ ▼ déplacent un pointeur,
 * OK clique), plein écran, actualisation et ouverture dans le navigateur du système.
 *
 * Retour : quitte le curseur ou le plein écran, puis revient à la barre d'outils, puis au Gaming Hub.
 * La compatibilité de chaque service reste à vérifier sur Fire OS.
 */
@SuppressLint("SetJavaScriptEnabled") // Les services de cloud gaming sont des applications web.
@Composable
fun GamingBrowserScreen(url: String, title: String, onClose: () -> Unit) {
    val context = LocalContext.current
    var fullscreen by rememberSaveable { mutableStateOf(false) }
    var cursorMode by rememberSaveable { mutableStateOf(false) }
    var cursorX by remember { mutableFloatStateOf(0.5f) }
    var cursorY by remember { mutableFloatStateOf(0.5f) }
    var toolbarFocused by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    val toolbarFocus = remember { FocusRequester() }
    var blockAds by rememberSaveable { mutableStateOf(true) }
    val adFilterEnabled = remember { AtomicBoolean(blockAds) }

    val web = remember(url) {
        WebView(context).apply {
            setBackgroundColor(android.graphics.Color.BLACK)
            settings.javaScriptEnabled = true
            settings.javaScriptCanOpenWindowsAutomatically = false
            settings.setSupportMultipleWindows(true)
            settings.domStorageEnabled = true
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            CookieManager.getInstance().setAcceptCookie(true)
            webViewClient = AdFilteringClient(adFilterEnabled)
            webChromeClient = WebChromeClient()
            isFocusable = true
            isFocusableInTouchMode = true
            loadUrl(url)
        }
    }
    DisposableEffect(web) {
        onDispose {
            CookieManager.getInstance().flush()
            web.stopLoading()
            web.destroy()
        }
    }

    // Mode curseur : les flèches déplacent le pointeur, OK simule un appui à l'écran.
    DisposableEffect(web, cursorMode) {
        web.setOnKeyListener { _, key, event ->
            if (!cursorMode || key !in CURSOR_KEYS) return@setOnKeyListener false
            if (event.action == KeyEvent.ACTION_DOWN) {
                val dx = CURSOR_STEP_PX / web.width.coerceAtLeast(1)
                val dy = CURSOR_STEP_PX / web.height.coerceAtLeast(1)
                when (key) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> cursorX = (cursorX - dx).coerceIn(0.01f, 0.99f)
                    KeyEvent.KEYCODE_DPAD_RIGHT -> cursorX = (cursorX + dx).coerceIn(0.01f, 0.99f)
                    KeyEvent.KEYCODE_DPAD_UP -> {
                        if (cursorY <= EDGE) web.scrollBy(0, -SCROLL_PX)
                        cursorY = (cursorY - dy).coerceIn(0.01f, 0.99f)
                    }
                    KeyEvent.KEYCODE_DPAD_DOWN -> {
                        if (cursorY >= 1f - EDGE) web.scrollBy(0, SCROLL_PX)
                        cursorY = (cursorY + dy).coerceIn(0.01f, 0.99f)
                    }
                    else -> if (event.repeatCount == 0) tap(web, cursorX, cursorY)
                }
            }
            true
        }
        if (cursorMode) web.requestFocus()
        onDispose { web.setOnKeyListener(null) }
    }

    // Plein écran : barres du système masquées.
    DisposableEffect(fullscreen) {
        val window = (context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        if (fullscreen) {
            controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller?.hide(WindowInsetsCompat.Type.systemBars())
            web.requestFocus()
        }
        onDispose { controller?.show(WindowInsetsCompat.Type.systemBars()) }
    }

    BackHandler {
        when {
            cursorMode || fullscreen -> {
                cursorMode = false
                fullscreen = false
            }
            !toolbarFocused -> runCatching { toolbarFocus.requestFocus() }
            else -> onClose()
        }
    }

    LaunchedEffect(fullscreen, cursorMode) {
        if (fullscreen || cursorMode) return@LaunchedEffect
        repeat(FOCUS_ATTEMPTS) {
            withFrameNanos { }
            if (toolbarFocused) return@LaunchedEffect
            runCatching { toolbarFocus.requestFocus() }
        }
    }

    LaunchedEffect(notice) {
        if (notice != null) {
            kotlinx.coroutines.delay(NOTICE_MILLIS)
            notice = null
        }
    }

    Column(Modifier.fillMaxSize().background(Color.Black)) {
        if (!fullscreen) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ClairineColors.SpaceDeep)
                    .padding(horizontal = 24.dp, vertical = 10.dp)
                    .onFocusChanged { toolbarFocused = it.hasFocus }
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ToolbarButton("Retour", onClose, Modifier.focusRequester(toolbarFocus))
                ToolbarButton(if (blockAds) "Anti-pub actif" else "Anti-pub inactif", {
                    blockAds = !blockAds
                    adFilterEnabled.set(blockAds)
                    web.reload()
                })
                ToolbarButton("Naviguer dans la page", { web.requestFocus() })
                ToolbarButton("Curseur", { cursorMode = true })
                ToolbarButton("Plein écran", { fullscreen = true })
                ToolbarButton("Actualiser", { web.reload() })
                ToolbarButton("Navigateur externe", {
                    if (!openExternally(context, web.url ?: url)) notice = "Aucun navigateur sur cette TV."
                })
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (cursorMode) "$title · curseur : flèches + OK, Retour pour quitter" else title,
                    style = MaterialTheme.typography.labelMedium,
                    color = ClairineColors.TextMuted,
                    maxLines = 1,
                )
            }
        }
        Box(Modifier.fillMaxSize()) {
            AndroidView(factory = { web }, modifier = Modifier.fillMaxSize())
            if (cursorMode) {
                Canvas(Modifier.fillMaxSize()) {
                    val point = Offset(size.width * cursorX, size.height * cursorY)
                    drawCircle(Color.Black, 10.dp.toPx(), point)
                    drawCircle(Color.White, 7.dp.toPx(), point)
                    drawCircle(ClairineColors.Cyan, 3.dp.toPx(), point)
                }
            }
            notice?.let {
                Text(
                    text = it,
                    color = Color.White,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 32.dp)
                        .background(ClairineColors.SpaceMid, RoundedCornerShape(12.dp))
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
    }
}

private class AdFilteringClient(private val enabled: AtomicBoolean) : WebViewClient() {
    override fun onPageFinished(view: WebView, url: String) {
        if (Uri.parse(url).host.equals("freeonlinek.top", ignoreCase = true)) {
            view.evaluateJavascript(
                """
                (() => {
                    const frame = document.getElementById('main-iframe');
                    if (!frame || frame.offsetHeight > 0) return;
                    const fit = () => {
                        if (window.innerHeight > 0) {
                            frame.style.setProperty('height', window.innerHeight + 'px', 'important');
                        }
                    };
                    fit();
                    window.addEventListener('resize', fit);
                })();
                """.trimIndent(),
                null,
            )
        }
    }

    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
        // Keep the address the viewer chose reachable, even when it uses a listed host.
        if (request.isForMainFrame || !enabled.get()) return null
        val host = request.url.host?.trimEnd('.')?.lowercase() ?: return null
        return if (adHosts.any { host == it || host.endsWith(".$it") }) {
            WebResourceResponse("text/plain", "UTF-8", ByteArrayInputStream(byteArrayOf()))
        } else null
    }

    private companion object {
        val adHosts = setOf(
            "adnxs.com",
            "adsrvr.org",
            "adsterra.com",
            "doubleclick.net",
            "focusameneducation.com",
            "googlesyndication.com",
            "googleadservices.com",
            "monetag.com",
            "popads.net",
            "popcash.net",
            "propellerads.com",
            "taboola.com",
            "outbrain.com",
        )
    }
}

@Composable
private fun ToolbarButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    ClairineClickable(onClick = onClick, modifier = modifier, shape = RoundedCornerShape(50)) { focused ->
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = Color.White,
            modifier = Modifier
                .holoGlass(RoundedCornerShape(50), emphasis = if (focused) 1f else 0f)
                .background(if (focused) ClairineColors.Cyan.copy(alpha = 0.3f) else Color.Transparent, RoundedCornerShape(50))
                .padding(horizontal = 14.dp, vertical = 7.dp),
        )
    }
}

/** Appui simulé au point (x, y), en proportion de la page. */
private fun tap(web: WebView, x: Float, y: Float) {
    val now = SystemClock.uptimeMillis()
    for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
        val touch = MotionEvent.obtain(now, SystemClock.uptimeMillis(), action, x * web.width, y * web.height, 0)
        web.dispatchTouchEvent(touch)
        touch.recycle()
    }
}

private fun openExternally(context: Context, url: String): Boolean = try {
    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    true
} catch (e: ActivityNotFoundException) {
    false
}

private val CURSOR_KEYS = setOf(
    KeyEvent.KEYCODE_DPAD_LEFT,
    KeyEvent.KEYCODE_DPAD_RIGHT,
    KeyEvent.KEYCODE_DPAD_UP,
    KeyEvent.KEYCODE_DPAD_DOWN,
    KeyEvent.KEYCODE_DPAD_CENTER,
    KeyEvent.KEYCODE_ENTER,
)
private const val CURSOR_STEP_PX = 24f
private const val SCROLL_PX = 72
private const val EDGE = 0.06f
private const val FOCUS_ATTEMPTS = 30
private const val NOTICE_MILLIS = 3_000L


