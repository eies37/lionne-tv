package com.lionne.tv

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.remember
import kotlinx.coroutines.delay
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lionne.tv.core.designsystem.BrandConfig
import com.lionne.tv.core.designsystem.LionneTheme
import com.lionne.tv.feature.gamingbrowser.GamingBrowserScreen
import com.lionne.tv.feature.home.HomeScreen
import com.lionne.tv.feature.home.HomeViewModel
import com.lionne.tv.feature.hub.HubScreen
import com.lionne.tv.feature.hub.HubViewModel
import com.lionne.tv.feature.player.PlayerScreen
import com.lionne.tv.feature.settings.SettingsScreen

class MainActivity : ComponentActivity() {

    /** Lancée comme écran d'accueil de la TV (mode lanceur) : Retour ne quitte pas l'application. */
    private var launcherMode by mutableStateOf(false)

    /** Incrémenté à chaque appui sur la touche Accueil quand Clairine est le lanceur. */
    private var homePresses by mutableIntStateOf(0)
    private var pairingPin by mutableStateOf("")
    private var companionServer: CompanionServer? = null
    private var claireHandler: ((String) -> String)? = null

    /** Forward commands to the UI thread; never mutate Compose state on the socket thread. */
    private fun remoteCommand(type: String, value: String): String {
        val result = AtomicReference("Commande indisponible")
        val latch = CountDownLatch(1)
        runOnUiThread {
            try {
                result.set(if (type == "claire") {
                    claireHandler?.invoke(value) ?: "Reviens à l'accueil Clairine pour parler à Claire."
                } else {
                    when (value) {
                        "home" -> homePresses++
                        "back" -> onBackPressedDispatcher.onBackPressed()
                        else -> {
                            val code = when (value) {
                                "up" -> KeyEvent.KEYCODE_DPAD_UP
                                "down" -> KeyEvent.KEYCODE_DPAD_DOWN
                                "left" -> KeyEvent.KEYCODE_DPAD_LEFT
                                "right" -> KeyEvent.KEYCODE_DPAD_RIGHT
                                "ok" -> KeyEvent.KEYCODE_DPAD_CENTER
                                else -> null
                            }
                            if (code != null) {
                                val now = SystemClock.uptimeMillis()
                                window.decorView.dispatchKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, code, 0))
                                window.decorView.dispatchKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, code, 0))
                            }
                        }
                    }
                    "Commande reçue"
                })
            } catch (e: Exception) {
                result.set("Commande impossible : " + (e.message ?: "erreur"))
            } finally {
                latch.countDown()
            }
        }
        if (!latch.await(4, TimeUnit.SECONDS)) return "La télévision ne répond pas"
        return result.get()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Mode TV immersif : masque les barres Android visibles sur les captures 1080p.
        // La télécommande et les gestes système restent utilisables grâce à IMMERSIVE_STICKY.
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            )
        launcherMode = intent.hasCategory(Intent.CATEGORY_HOME)
        companionServer = CompanionServer(::remoteCommand).also { server ->
            if (server.start()) pairingPin = server.pin
        }
        val container = (application as LionneApp).container
        setContent {
            LionneTheme(brand = BrandConfig.Clairine) {
                Box(Modifier.fillMaxSize()) {
                    LionneNavigation(
                        container, launcherMode, homePresses,
                        pairingPin = pairingPin,
                        registerClaireHandler = { claireHandler = it },
                    )
                    TvStartupAnimation()
                }
            }
        }
    }

    override fun onDestroy() {
        companionServer?.stop()
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME)) {
            launcherMode = true
            homePresses++
        }
    }
}

/** Brève animation Clairine au démarrage de l'application TV. */
@Composable
private fun TvStartupAnimation() {
    var mounted by remember { mutableStateOf(true) }
    var visible by remember { mutableStateOf(false) }
    val opacity by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = 450),
        label = "ClairineStartupOpacity",
    )
    LaunchedEffect(Unit) {
        visible = true
        delay(1300)
        visible = false
        delay(450)
        mounted = false
    }
    if (mounted) {
        Box(
            modifier = Modifier.fillMaxSize()
                .graphicsLayer(alpha = opacity)
                .background(Color(0xFF050C20)),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                BasicText("✦", style = TextStyle(
                    color = Color(0xFF7BE8FB),
                    fontSize = 68.sp,
                    textAlign = TextAlign.Center,
                ))
                BasicText("CLAIRINE", style = TextStyle(
                    color = Color(0xFF87E9FB),
                    fontSize = 46.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 5.sp,
                    textAlign = TextAlign.Center,
                ))
                BasicText("POWERED BY CLAIRE", style = TextStyle(
                    color = Color(0xFFBFA8FF),
                    fontSize = 16.sp,
                    letterSpacing = 3.sp,
                    textAlign = TextAlign.Center,
                ))
            }
        }
    }
}

/**
 * Navigation entre l'accueil (V4 ou classique), le lecteur et les listes M3U.
 * [homePresses] : la touche Accueil ramène toujours à l'accueil.
 */
@Composable
private fun LionneNavigation(
    container: AppContainer,
    launcherMode: Boolean,
    homePresses: Int,
    pairingPin: String,
    registerClaireHandler: (((String) -> String)?) -> Unit,
) {
    var playingId by rememberSaveable { mutableStateOf<String?>(null) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    var webUrl by rememberSaveable { mutableStateOf<String?>(null) }
    var webTitle by rememberSaveable { mutableStateOf("") }
    val ui by container.uiPreferences.settings.collectAsStateWithLifecycle()
    val snapshot by container.catalog.snapshot.collectAsStateWithLifecycle()

    // Un seul accueil actif à la fois : on ne crée que le ViewModel affiché.
    val homeViewModel = if (ui.classicHome) {
        viewModel { HomeViewModel(container.catalog, container.favorites, container.guide) }
    } else {
        null
    }
    val hubViewModel = if (ui.classicHome) {
        null
    } else {
        viewModel {
            HubViewModel(
                catalog = container.catalog,
                favorites = container.favorites,
                guide = container.guide,
                apps = container.apps,
                preferences = container.uiPreferences,
                launcher = container.launcherToggle,
                device = container.device,
                versionName = container.versionName,
            )
        }
    }

    LaunchedEffect(homePresses) {
        if (homePresses > 0) {
            playingId = null
            settingsOpen = false
            webUrl = null
        }
    }

    val openUrl = webUrl
    if (openUrl != null) {
        GamingBrowserScreen(url = openUrl, title = webTitle, onClose = { webUrl = null })
        return
    }

    BackHandler(enabled = settingsOpen) { settingsOpen = false }
    if (settingsOpen) {
        SettingsScreen(
            store = container.userPlaylists,
            onChanged = {
                homeViewModel?.refresh()
                hubViewModel?.refresh()
            },
            onBack = { settingsOpen = false },
        )
        return
    }

    val id = playingId
    val entry = id?.let { snapshot?.find(it) }
    if (id == null || entry == null) {
        if (hubViewModel != null) {
            HubScreen(
                viewModel = hubViewModel,
                onPlay = { playingId = it.id },
                onOpenPlaylists = { settingsOpen = true },
                launcherMode = launcherMode,
                pairingPin = pairingPin,
                registerClaireHandler = registerClaireHandler,
                onOpenWeb = { url, title ->
                    webTitle = title
                    webUrl = url
                },
            )
        } else if (homeViewModel != null) {
            HomeScreen(
                viewModel = homeViewModel,
                onPlay = { playingId = it.id },
                onSettings = { settingsOpen = true },
                onModernUi = { container.uiPreferences.update { it.copy(classicHome = false) } },
            )
        }
        if (id != null && snapshot != null) {
            // Contenu disparu du catalogue (source retirée) : retour à l'accueil.
            LaunchedEffect(id) { playingId = null }
        }
    } else {
        PlayerScreen(
            entry = entry,
            liveChannels = snapshot?.live.orEmpty(),
            positions = container.positions,
            onBack = { playingId = null },
            nowNext = { container.guide.nowNext(it.epgId) },
        )
    }
}
