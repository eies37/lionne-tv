package com.lionne.tv

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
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
        val container = (application as LionneApp).container
        setContent {
            LionneTheme(brand = BrandConfig.Clairine) {
                LionneNavigation(container, launcherMode, homePresses)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME)) {
            launcherMode = true
            homePresses++
        }
    }
}

/**
 * Navigation entre l'accueil (V4 ou classique), le lecteur et les listes M3U.
 * [homePresses] : la touche Accueil ramène toujours à l'accueil.
 */
@Composable
private fun LionneNavigation(container: AppContainer, launcherMode: Boolean, homePresses: Int) {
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
