package com.lionne.tv.feature.hub

import com.lionne.tv.core.data.CatalogSnapshot
import com.lionne.tv.core.data.SourceFailure
import com.lionne.tv.core.data.UiSettings
import com.lionne.tv.core.model.ContentType
import com.lionne.tv.core.model.MediaEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HubModelTest {

    private val snapshot = CatalogSnapshot(
        listOf(
            MediaEntry("hls", "Direct de test HLS", "https://x/1", ContentType.LIVE, "Tests", "demo", logoUrl = "file:///logo.png"),
            MediaEntry("info", "Lionne Info", "https://x/2", ContentType.LIVE, "Info", "demo"),
            MediaEntry("bbb", "Big Buck Bunny", "https://x/3", ContentType.VOD, "Films libres", "demo", posterUrl = "file:///p.png"),
        ),
    )

    @Test
    fun `direct par categorie avec le titre attendu`() {
        val groups = liveGroups(snapshot, emptySet()) { if (it.id == "hls") "Journal" else null }
        assertEquals(listOf("En direct · Tests", "En direct · Info"), groups.map { it.title })
        val first = groups.first().items.first()
        assertEquals("Direct de test HLS", first.title)
        assertEquals("Maintenant · Journal", first.detail)
        assertEquals("DIRECT", first.badge)
        assertTrue(first.fitImage)
        assertEquals(HubAction.Play("hls"), first.action)
    }

    @Test
    fun `les favoris passent en premier`() {
        val live = liveGroups(snapshot, setOf("info"))
        assertEquals("Chaînes favorites", live.first().title)
        assertEquals(listOf("info"), live.first().items.map { (it.action as HubAction.Play).entryId })
        assertTrue(live.first().items.first().isFavorite)
        val vod = vodGroups(snapshot, setOf("info"))
        assertEquals(listOf("À la demande · Films libres"), vod.map { it.title })
    }

    @Test
    fun `catalogue vide ou en chargement`() {
        assertEquals("Chargement…", liveGroups(null, emptySet()).single().emptyMessage)
        val empty = vodGroups(CatalogSnapshot(emptyList()), emptySet()).single()
        assertTrue(empty.items.isEmpty())
    }

    @Test
    fun `gaming hub et applications`() {
        val apps = listOf(
            HubApp("com.youtube", "YouTube", isGame = false, isTvApp = true),
            HubApp("com.race", "Turbo Racing", isGame = true, isTvApp = true),
            HubApp("com.files", "Fichiers", isGame = false, isTvApp = false),
        )
        val gaming = gamingGroups(apps, listOf("Manette Xbox"))
        assertEquals(listOf("Mes jeux", "Cloud gaming"), gaming.map { it.title })
        assertEquals("Manette : Manette Xbox", gaming.first().items.single().detail)
        assertEquals(listOf("Cloud gaming"), gamingGroups(emptyList(), emptyList()).map { it.title })

        val groups = appGroups(apps)
        assertEquals(listOf("Applications TV", "Autres applications"), groups.map { it.title })
        assertEquals(HubAction.Launch("com.files"), groups[1].items.single().action)
        assertEquals("Recherche des applications…", appGroups(null).single().emptyMessage)
    }

    @Test
    fun `parametres refletent les reglages`() {
        val groups = settingsGroups(
            UiSettings(reducedMotion = true),
            launcherEnabled = false,
            failures = listOf(SourceFailure("m3u", "Ma liste", "HTTP 404")),
            versionName = "4.0.0",
        )
        val items = groups.first().items.associateBy { it.key }
        assertEquals("Listes M3U", items.getValue("settings:playlists").title)
        assertEquals("Réduites", items.getValue("settings:motion").detail)
        assertEquals("Désactivé", items.getValue("settings:launcher").detail)
        assertEquals("Sources indisponibles", groups[1].title)
        assertEquals("HTTP 404", groups[1].items.single().description)
    }

    @Test
    fun `orbite circulaire`() {
        assertEquals(0, circularIndex(-3, 3))
        assertEquals(2, circularIndex(-1, 3))
        assertEquals(0, OrbitGeometry.delta(1, 1, 3))
        assertEquals(1, OrbitGeometry.delta(2, 1, 3))
        assertEquals(-1, OrbitGeometry.delta(0, 1, 3))
        assertEquals(-1, OrbitGeometry.delta(4, 0, 5))
        assertEquals(2, OrbitGeometry.delta(2, 0, 4))
        assertEquals(10, OrbitGeometry.slots(50))
        // La carte sélectionnée est devant (profondeur maximale), la suivante à droite.
        assertEquals(1f, OrbitGeometry.depth(OrbitGeometry.angle(0f, 6)), 0.0001f)
        assertTrue(kotlin.math.cos(OrbitGeometry.angle(1f, 6)) > 0f)
    }
}
