package com.lionne.clairine.phone

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lionne.clairine.phone.ui.HomeData
import com.lionne.clairine.phone.ui.PhoneHome
import com.lionne.clairine.phone.ui.PhonePlayer
import com.lionne.clairine.phone.ui.PhonePlaylists
import com.lionne.tv.core.designsystem.BrandConfig
import com.lionne.tv.core.designsystem.LionneTheme
import com.lionne.tv.feature.hub.HubViewModel

/**
 * Clairine sur téléphone et tablette. Ouverte depuis son icône, c'est une application ;
 * choisie comme écran d'accueil (alias `.ClairineHome`), c'est le lanceur du téléphone.
 */
class PhoneActivity : ComponentActivity() {

    /** Ouverte par la touche Accueil : Retour ne quitte jamais l'accueil. */
    private var launcherMode by mutableStateOf(false)

    /** Chaque appui sur Accueil ramène à l'accueil, même pendant une vidéo. */
    private var homePresses by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        launcherMode = intent.hasCategory(Intent.CATEGORY_HOME)
        val container = (application as ClairinePhoneApp).container
        setContent {
            LionneTheme(brand = BrandConfig.Clairine) {
                PhoneNavigation(container, launcherMode, homePresses)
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

/** Navigation : accueil et espaces, lecteur, listes M3U. */
@Composable
private fun PhoneNavigation(container: PhoneContainer, launcherMode: Boolean, homePresses: Int) {
    val context = LocalContext.current
    val viewModel = viewModel {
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
    val controller = remember(viewModel) { PhoneController(context, container, viewModel) }
    DisposableEffect(controller) { onDispose { controller.release() } }

    val dictation = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val text = if (result.resultCode == Activity.RESULT_OK) {
            result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        } else {
            null
        }
        controller.onDictation(text)
    }
    SideEffect {
        controller.startDictation = {
            try {
                dictation.launch(
                    Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fr-FR")
                        .putExtra(RecognizerIntent.EXTRA_PROMPT, "Parle à Claire"),
                )
                true
            } catch (e: ActivityNotFoundException) {
                false
            }
        }
    }

    // Applications installées et manettes : relues à chaque retour sur Clairine.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshDevice() }
    LaunchedEffect(homePresses) { if (homePresses > 0) controller.goHome() }

    val state by viewModel.state.collectAsStateWithLifecycle()
    val snapshot by container.catalog.snapshot.collectAsStateWithLifecycle()
    val pinned by container.phoneSettings.dock.collectAsStateWithLifecycle()
    val voiceEnabled by container.phoneSettings.claireVoice.collectAsStateWithLifecycle()

    if (controller.playlistsOpen) {
        PhonePlaylists(
            store = container.userPlaylists,
            onChanged = viewModel::refresh,
            onBack = { controller.playlistsOpen = false },
        )
        return
    }

    val playingId = controller.playingId
    val entry = playingId?.let { id -> snapshot?.find(id) }
    if (entry != null) {
        PhonePlayer(
            entry = entry,
            liveChannels = snapshot?.live.orEmpty(),
            positions = container.positions,
            nowNext = { container.guide.nowNext(it.epgId) },
            onBack = { controller.playingId = null },
        )
        return
    }
    if (playingId != null && snapshot != null) {
        // Contenu disparu du catalogue (liste retirée) : retour à l'accueil.
        LaunchedEffect(playingId) { controller.playingId = null }
    }

    val favoriteIds = remember(snapshot, state.noticeId) { container.favorites.ids() }
    val launcherEnabled = remember(state.noticeId, launcherMode) { container.launcherToggle.isEnabled }
    PhoneHome(
        state = state,
        tab = controller.tab,
        home = HomeData(
            snapshot = snapshot,
            favoriteIds = favoriteIds,
            pinned = pinned,
            launcherMode = launcherMode,
            launcherEnabled = launcherEnabled,
            voiceEnabled = voiceEnabled,
        ),
        actions = controller,
        nowPlaying = { container.guide.nowNext(it.epgId)?.now?.title },
        onClearNotice = viewModel::clearNotice,
    )
}
