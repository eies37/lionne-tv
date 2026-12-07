package com.lionne.clairine.phone

import android.content.Context
import com.lionne.tv.core.apps.AppsRepository
import com.lionne.tv.core.apps.DeviceProfile
import com.lionne.tv.core.apps.HomeLauncherToggle
import com.lionne.tv.core.data.CatalogRepository
import com.lionne.tv.core.data.CompositeTextLoader
import com.lionne.tv.core.data.FavoritesStore
import com.lionne.tv.core.data.GuideRegistry
import com.lionne.tv.core.data.GuideRepository
import com.lionne.tv.core.data.HttpTextLoader
import com.lionne.tv.core.data.PlaybackPositionStore
import com.lionne.tv.core.data.SourceDescriptor
import com.lionne.tv.core.data.SourceRegistry
import com.lionne.tv.core.data.SourcesConfig
import com.lionne.tv.core.data.TextLoader
import com.lionne.tv.core.data.UiPreferences
import com.lionne.tv.core.storage.PreferencesFavoritesStore
import com.lionne.tv.core.storage.PreferencesPlaybackPositionStore
import com.lionne.tv.core.storage.PreferencesUiPreferences
import com.lionne.tv.core.storage.PreferencesUserPlaylistStore
import com.lionne.tv.source.jsoncatalog.JsonCatalogSourceFactory
import com.lionne.tv.source.m3u.M3uSourceFactory
import com.lionne.tv.source.xmltv.XmltvGuideFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * Assemblage de Clairine sur téléphone : mêmes modules que la TV (voir `app/AppContainer`).
 * Ajouter un format de source = une ligne ici ET dans `AppContainer`, pour que les deux applications
 * lisent les mêmes listes.
 */
class PhoneContainer(context: Context) {
    private val appContext = context.applicationContext

    private val sourceRegistry = SourceRegistry(
        mapOf(
            JsonCatalogSourceFactory.TYPE to JsonCatalogSourceFactory,
            M3uSourceFactory.TYPE to M3uSourceFactory,
        ),
    )

    private val textLoader: TextLoader = CompositeTextLoader(
        mapOf(
            "asset" to AssetTextLoader(appContext),
            "http" to HttpTextLoader(),
            "https" to HttpTextLoader(),
        ),
    )

    val favorites: FavoritesStore = PreferencesFavoritesStore(appContext)
    val positions: PlaybackPositionStore = PreferencesPlaybackPositionStore(appContext)
    val userPlaylists = PreferencesUserPlaylistStore(appContext)
    val uiPreferences: UiPreferences = PreferencesUiPreferences(appContext)
    val device = DeviceProfile(appContext)
    val apps = AppsRepository(appContext)

    /** Raccourcis du dock (lanceur) et voix de Claire : réglages propres au téléphone. */
    val phoneSettings = PhoneSettings(appContext)

    /** Mode lanceur : alias `.ClairineHome` du manifeste, désactivé par défaut. */
    val launcherToggle = HomeLauncherToggle(appContext, "$NAMESPACE.ClairineHome")

    val versionName: String by lazy {
        @Suppress("DEPRECATION") // getPackageInfo(String, PackageInfoFlags) n'existe qu'à partir d'Android 13.
        runCatching { appContext.packageManager.getPackageInfo(appContext.packageName, 0).versionName }
            .getOrNull() ?: "?"
    }

    private val guideRegistry = GuideRegistry(
        mapOf(XmltvGuideFactory.TYPE to XmltvGuideFactory),
    )

    private val config: SourcesConfig by lazy {
        appContext.assets.open(SOURCES_FILE).bufferedReader().use { SourcesConfig.parse(it.readText()) }
    }

    /** Sources de `assets/sources.json` + listes personnelles ajoutées dans les Réglages. */
    val catalog: CatalogRepository by lazy {
        CatalogRepository {
            sourceRegistry.create(SourcesConfig(config.sources + userPlaylists.read()), textLoader)
        }
    }

    /** Guides déclarés dans `sources.json` et guides annoncés par les listes M3U (`url-tvg`). */
    val guide: GuideRepository by lazy {
        GuideRepository(sources = {
            val declared = config.guides.filter { it.enabled }.map { it.location }.toSet()
            val announced = catalog.snapshot.value?.guideLocations.orEmpty()
                .filterNot { it in declared }
                .mapIndexed { index, url -> SourceDescriptor(XmltvGuideFactory.TYPE, "m3u-guide-$index", "Guide de la liste", url) }
            guideRegistry.create(config.guides + announced, textLoader)
        })
    }

    private companion object {
        const val SOURCES_FILE = "sources.json"
        const val NAMESPACE = "com.lionne.clairine.phone"
    }
}

/** Lit les fichiers embarqués dans l'APK : `asset://catalog-demo.json`. */
private class AssetTextLoader(private val context: Context) : TextLoader {
    override suspend fun load(location: String): String = withContext(Dispatchers.IO) {
        val path = location.substringAfter("asset://")
        try {
            context.assets.open(path).bufferedReader().use { it.readText() }
        } catch (e: IOException) {
            throw IOException("Fichier embarqué introuvable : $path", e)
        }
    }
}
