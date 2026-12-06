package com.lionne.tv.core.assistant

import com.lionne.tv.core.model.ContentType
import com.lionne.tv.core.model.MediaEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ClaireEngineTest {

    private val engine = ClaireEngine()

    private val entries = listOf(
        MediaEntry("hls", "Direct de test HLS", "https://x/1", ContentType.LIVE, "Tests", "demo"),
        MediaEntry("unified", "Direct de test Unified", "https://x/2", ContentType.LIVE, "Tests", "demo"),
        MediaEntry("info", "Lionne Info", "https://x/3", ContentType.LIVE, "Info", "demo"),
        MediaEntry("bbb", "Big Buck Bunny", "https://x/4", ContentType.VOD, "Films libres", "demo"),
        MediaEntry("tos", "Tears of Steel", "https://x/5", ContentType.VOD, "Films libres", "demo"),
    )

    private val apps = listOf(
        ClaireApp("com.google.android.youtube.tv", "YouTube"),
        ClaireApp("com.netflix.ninja", "Netflix"),
        ClaireApp("com.example.racing", "Turbo Racing", isGame = true),
    )

    private fun ask(text: String) = engine.interpret(text, entries, apps)

    @Test
    fun `mets un film le lance`() {
        val reply = ask("Mets Big Buck Bunny")
        assertEquals(ClaireIntent.Play("bbb"), reply.intent)
        assertEquals("Je lance Big Buck Bunny.", reply.message)
    }

    @Test
    fun `accents majuscules et politesse ne genent pas`() {
        assertEquals(ClaireIntent.Play("tos"), ask("Claire, lance-moi TEARS of steel s'il te plaît").intent)
        assertEquals(ClaireIntent.Play("info"), ask("Bonjour Claire, mets la chaîne Info").intent)
    }

    @Test
    fun `un debut de titre suffit`() {
        assertEquals(ClaireIntent.Play("bbb"), ask("regarder big buck").intent)
        assertEquals(ClaireIntent.Play("tos"), ask("tears").intent)
    }

    @Test
    fun `ouvre une application installee`() {
        assertEquals(ClaireIntent.OpenApp("com.google.android.youtube.tv"), ask("ouvre YouTube").intent)
        assertEquals(ClaireIntent.OpenApp("com.netflix.ninja"), ask("lance netflix").intent)
        assertEquals("J'ouvre Netflix.", ask("lance netflix").message)
    }

    @Test
    fun `les espaces de l'interface`() {
        assertEquals(ClaireIntent.ShowSection(ClaireSection.VOD), ask("montre-moi les films").intent)
        assertEquals(ClaireIntent.ShowSection(ClaireSection.LIVE), ask("la télé").intent)
        assertEquals(ClaireIntent.ShowSection(ClaireSection.GAMING), ask("ouvre les jeux").intent)
        assertEquals(ClaireIntent.ShowSection(ClaireSection.APPS), ask("mes applications").intent)
        assertEquals(ClaireIntent.ShowSection(ClaireSection.SETTINGS), ask("va dans les paramètres").intent)
        assertEquals(ClaireIntent.OpenPlaylists, ask("ouvre les listes M3U").intent)
    }

    @Test
    fun `cherche renvoie tous les resultats, categorie comprise`() {
        val reply = ask("cherche tests")
        val intent = reply.intent as ClaireIntent.Results
        assertEquals(listOf("hls", "unified"), intent.entryIds)
        assertEquals("J'ai trouvé 2 résultats pour « tests ».", reply.message)
    }

    @Test
    fun `une demande ambigue propose les choix`() {
        val intent = ask("mets direct de test").intent
        assertTrue(intent is ClaireIntent.Results)
        assertEquals(listOf("hls", "unified"), (intent as ClaireIntent.Results).entryIds)
    }

    @Test
    fun `rien trouve`() {
        val reply = ask("mets la chaîne météo martienne")
        assertEquals(ClaireIntent.None, reply.intent)
        assertTrue(reply.message.startsWith("Je n'ai rien trouvé"))
    }

    @Test
    fun `aide et salutations`() {
        assertEquals(ClaireIntent.None, ask("aide").intent)
        assertTrue(ask("que sais-tu faire ?").message.startsWith("Je peux"))
        assertTrue(ask("Bonjour Claire").message.startsWith("Bonjour"))
        assertTrue(ask("   ").message.startsWith("Je peux"))
        assertEquals("Que veux-tu regarder ?", ask("mets").message)
    }

    @Test
    fun `score de proximite`() {
        assertEquals(100, ClaireEngine.score("big buck bunny", "Big Buck Bunny"))
        assertEquals(90, ClaireEngine.score("big", "Big Buck Bunny"))
        assertEquals(80, ClaireEngine.score("buck", "Big Buck Bunny"))
        assertEquals(70, ClaireEngine.score("bunny big", "Big Buck Bunny"))
        assertEquals(0, ClaireEngine.score("zzz", "Big Buck Bunny"))
        assertEquals("ete a l ecole", ClaireEngine.normalize("  Été à l'École ! "))
    }
}
