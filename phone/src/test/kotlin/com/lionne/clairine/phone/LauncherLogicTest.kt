package com.lionne.clairine.phone

import com.lionne.clairine.phone.launcher.AppDrawer
import com.lionne.clairine.phone.launcher.Dock
import com.lionne.tv.core.data.SourceDescriptor
import com.lionne.tv.feature.hub.HubApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LauncherLogicTest {

    private fun app(label: String, pkg: String = "pkg.${label.lowercase().replace(' ', '.')}") =
        HubApp(packageName = pkg, label = label, isGame = false, isTvApp = false)

    @Test
    fun `le dock propose les classiques installés tant que rien n'est épinglé`() {
        val installed = listOf("com.android.chrome", "com.google.android.youtube", "com.android.dialer", "autre.appli")
        assertEquals(
            listOf("com.android.dialer", "com.android.chrome", "com.google.android.youtube"),
            Dock.resolve(pinned = null, installed = installed),
        )
    }

    @Test
    fun `le dock garde l'ordre choisi et oublie les applications désinstallées`() {
        val pinned = listOf("b", "a", "supprimee")
        assertEquals(listOf("b", "a"), Dock.resolve(pinned, installed = listOf("a", "b", "c")))
        assertEquals(emptyList<String>(), Dock.resolve(emptyList(), installed = listOf("com.android.chrome")))
    }

    @Test
    fun `épingler ajoute à la fin, désépingler retire, le dock reste limité`() {
        assertEquals(listOf("a", "b"), Dock.toggle(listOf("a"), "b"))
        assertEquals(listOf("b"), Dock.toggle(listOf("a", "b"), "a"))
        val full = (1..Dock.MAX_APPS).map { "app$it" }
        val updated = Dock.toggle(full, "nouvelle")
        assertEquals(Dock.MAX_APPS, updated.size)
        assertEquals("nouvelle", updated.last())
        assertTrue("app1" !in updated)
    }

    @Test
    fun `le tiroir trie à la française et range les accents sous leur lettre`() {
        val apps = listOf(app("Zoom"), app("Écoles"), app("appareil photo"), app("7 Minutes"), app("Banque"))
        assertEquals(
            listOf("appareil photo", "Banque", "Écoles", "Zoom", "7 Minutes"),
            AppDrawer.sections(apps).flatMap { it.second }.map { it.label },
        )
        assertEquals(listOf("A", "B", "E", "Z", "#"), AppDrawer.sections(apps).map { it.first })
        assertEquals("E", AppDrawer.letter("Écoles"))
        assertEquals("#", AppDrawer.letter("7 Minutes"))
    }

    @Test
    fun `la recherche ignore majuscules et accents et demande tous les mots`() {
        val apps = listOf(app("Météo France"), app("Mes Fichiers"), app("Netflix"))
        assertEquals(listOf("Météo France"), AppDrawer.search(apps, "meteo").map { it.label })
        assertEquals(listOf("Mes Fichiers"), AppDrawer.search(apps, "FICH mes").map { it.label })
        assertEquals(3, AppDrawer.search(apps, "  ").size)
        assertTrue(AppDrawer.search(apps, "youtube").isEmpty())
    }

    @Test
    fun `une liste M3U doit être en http ou https, sans identifiants ni doublon`() {
        val existing = listOf(SourceDescriptor("m3u", "user-1", "exemple.fr", "https://exemple.fr/a.m3u"))
        assertTrue(PlaylistInput.validate("ftp://exemple.fr/a.m3u", "", existing, "x") is PlaylistInput.Result.Invalid)
        assertTrue(PlaylistInput.validate("pas une adresse", "", existing, "x") is PlaylistInput.Result.Invalid)
        assertTrue(PlaylistInput.validate("https://moi:secret@exemple.fr/b.m3u", "", existing, "x") is PlaylistInput.Result.Invalid)
        assertTrue(PlaylistInput.validate(" https://exemple.fr/a.m3u ", "", existing, "x") is PlaylistInput.Result.Invalid)

        val valid = PlaylistInput.validate("https://exemple.fr/b.m3u", "", existing, "user-2")
        assertTrue(valid is PlaylistInput.Result.Valid)
        val source = (valid as PlaylistInput.Result.Valid).source
        assertEquals("exemple.fr (2)", source.name)
        assertEquals("m3u", source.type)
        assertEquals("user-2", source.id)

        val named = PlaylistInput.validate("http://autre.fr/c.m3u8", "  Sport  ", existing, "user-3") as PlaylistInput.Result.Valid
        assertEquals("Sport", named.source.name)
    }

    @Test
    fun `seul le site d'une liste est affiché`() {
        assertEquals("exemple.fr", PlaylistInput.host("https://exemple.fr/get.php?username=moi&password=secret"))
    }
}
