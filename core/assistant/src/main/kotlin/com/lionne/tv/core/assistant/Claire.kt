package com.lionne.tv.core.assistant

import com.lionne.tv.core.model.ContentType
import com.lionne.tv.core.model.MediaEntry
import java.text.Normalizer

/** Espaces de l'interface que Claire sait ouvrir. */
enum class ClaireSection { LIVE, VOD, GAMING, APPS, SETTINGS }

/** Une application installée, telle que Claire la connaît. */
data class ClaireApp(val packageName: String, val label: String, val isGame: Boolean = false)

/** Ce que Claire a compris d'une demande. L'interface se charge de l'exécuter. */
sealed interface ClaireIntent {
    data class Play(val entryId: String) : ClaireIntent
    data class OpenApp(val packageName: String) : ClaireIntent
    data class ShowSection(val section: ClaireSection) : ClaireIntent
    data object OpenPlaylists : ClaireIntent

    /** Plusieurs contenus possibles : l'interface les propose. */
    data class Results(val query: String, val entryIds: List<String>) : ClaireIntent

    /** Simple réponse, sans action. */
    data object None : ClaireIntent
}

/** Réponse de Claire : une phrase à afficher et l'action correspondante. */
data class ClaireReply(val message: String, val intent: ClaireIntent)

/**
 * Moteur de Claire : comprend des demandes en français, écrites ou dictées.
 *
 * Exemples : « mets Big Buck Bunny », « lance la chaîne Info », « ouvre YouTube »,
 * « cherche tests », « montre-moi les films », « paramètres ».
 * Fonctionne hors ligne, sans service externe : la correspondance se fait sur les titres
 * du catalogue et les noms des applications installées.
 */
class ClaireEngine {

    fun interpret(
        request: String,
        entries: List<MediaEntry>,
        apps: List<ClaireApp> = emptyList(),
    ): ClaireReply {
        val allWords = normalize(request).split(' ').filter { it.isNotEmpty() }
        if (allWords.isEmpty()) return help()
        // « Bonjour Claire, mets… » : les salutations et le prénom ne comptent pas.
        val words = allWords.dropWhile { it in GREETINGS || it in WAKE_WORDS }
        if (words.isEmpty()) {
            return ClaireReply("Bonjour ! Dis-moi ce que tu veux regarder, ou demande « aide ».", ClaireIntent.None)
        }
        if (words.joinToString(" ") in HELP || words.first() == "aide") return help()

        val verb = Verb.of(words)
        val query = words.drop(if (verb == Verb.NONE) 0 else verbLength(words))
            .filterNot { it in FILLERS }
            .joinToString(" ")

        if (query.isEmpty()) {
            return ClaireReply(
                when (verb) {
                    Verb.SEARCH -> "Que veux-tu que je cherche ?"
                    Verb.OPEN -> "Que veux-tu ouvrir ?"
                    else -> "Que veux-tu regarder ?"
                },
                ClaireIntent.None,
            )
        }

        if (query in PLAYLISTS) {
            return ClaireReply("J'ouvre tes listes de chaînes.", ClaireIntent.OpenPlaylists)
        }
        SECTIONS[query]?.let { section ->
            return ClaireReply(sectionMessage(section), ClaireIntent.ShowSection(section))
        }

        // Le titre compte plus que la catégorie : « cherche tests » trouve toute la catégorie Tests.
        val media = entries.map { it to maxOf(score(query, it.title), score(query, it.category) - 10) }
            .filter { it.second >= MIN_SCORE }
            .sortedByDescending { it.second }
        val appMatches = apps.map { it to score(query, it.label) }
            .filter { it.second >= MIN_SCORE }
            .sortedByDescending { it.second }

        if (verb == Verb.SEARCH) return results(query, media.map { it.first })

        val bestMedia = media.firstOrNull()
        val bestApp = appMatches.firstOrNull()
        val preferApp = verb == Verb.OPEN ||
            (bestApp != null && (bestMedia == null || bestApp.second > bestMedia.second))

        if (preferApp && bestApp != null) {
            return ClaireReply("J'ouvre ${bestApp.first.label}.", ClaireIntent.OpenApp(bestApp.first.packageName))
        }
        if (bestMedia != null) {
            val ties = media.takeWhile { it.second == bestMedia.second }
            if (ties.size > 1 && bestMedia.second < EXACT) return results(query, media.map { it.first })
            val entry = bestMedia.first
            val what = if (entry.type == ContentType.LIVE) "la chaîne ${entry.title}" else entry.title
            return ClaireReply("Je lance $what.", ClaireIntent.Play(entry.id))
        }
        if (bestApp != null) {
            return ClaireReply("J'ouvre ${bestApp.first.label}.", ClaireIntent.OpenApp(bestApp.first.packageName))
        }
        return ClaireReply(
            "Je n'ai rien trouvé pour « $query ». Essaie un titre, une chaîne ou une application.",
            ClaireIntent.None,
        )
    }

    private fun results(query: String, found: List<MediaEntry>): ClaireReply {
        val ids = found.take(MAX_RESULTS).map { it.id }
        val message = when (ids.size) {
            0 -> "Aucun résultat pour « $query »."
            1 -> "J'ai trouvé un résultat pour « $query »."
            else -> "J'ai trouvé ${ids.size} résultats pour « $query »."
        }
        return ClaireReply(message, ClaireIntent.Results(query, ids))
    }

    private fun help() = ClaireReply(
        "Je peux lancer une chaîne ou un film, ouvrir une application, chercher dans le catalogue " +
            "ou t'emmener dans un espace. Essaie « mets Big Buck Bunny » ou « ouvre les jeux ».",
        ClaireIntent.None,
    )

    private fun sectionMessage(section: ClaireSection) = when (section) {
        ClaireSection.LIVE -> "Voici la TV en direct."
        ClaireSection.VOD -> "Voici la vidéo à la demande."
        ClaireSection.GAMING -> "Direction le Gaming Hub."
        ClaireSection.APPS -> "Voici tes applications."
        ClaireSection.SETTINGS -> "Voici les paramètres."
    }

    private enum class Verb {
        PLAY, OPEN, SEARCH, NONE;

        companion object {
            fun of(words: List<String>): Verb = when {
                words.first() in PLAY_VERBS -> PLAY
                words.first() in OPEN_VERBS -> OPEN
                words.first() in SEARCH_VERBS -> SEARCH
                else -> NONE
            }
        }
    }

    /** « montre moi », « va dans » : le verbe peut tenir sur deux mots. */
    private fun verbLength(words: List<String>): Int =
        if (words.size > 1 && words[1] in VERB_COMPLEMENTS) 2 else 1

    companion object {
        private const val MIN_SCORE = 60
        private const val EXACT = 100
        private const val MAX_RESULTS = 6

        /** Minuscules, sans accents ni ponctuation, espaces simples. */
        fun normalize(text: String): String =
            Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
                .replace(Regex("\\p{Mn}+"), "")
                .replace(Regex("[^a-z0-9]+"), " ")
                .trim()

        /**
         * Proximité entre une demande et un titre, de 0 à 100 :
         * 100 identique, 90 début du titre, 80 contenu dans le titre,
         * sinon proportion des mots de la demande retrouvés dans le titre (au plus 70).
         */
        fun score(query: String, title: String): Int {
            val q = normalize(query)
            val t = normalize(title)
            if (q.isEmpty() || t.isEmpty()) return 0
            if (q == t) return EXACT
            if (t.startsWith("$q ") || (t.startsWith(q) && q.length >= 3)) return 90
            if (t.contains(q) && q.length >= 3) return 80
            val queryWords = q.split(' ').filter { it.length >= 2 }.map(::stem)
            if (queryWords.isEmpty()) return 0
            val titleWords = t.split(' ').map(::stem)
            val found = queryWords.count { word ->
                titleWords.any { it == word || (word.length >= 3 && it.startsWith(word)) }
            }
            return found * 70 / queryWords.size
        }

        /** Singulier approximatif : « tests » et « test » se rejoignent. */
        private fun stem(word: String): String = if (word.length > 3) word.removeSuffix("s") else word

        private val GREETINGS = setOf("bonjour", "salut", "hello", "coucou", "bonsoir", "hey")
        private val WAKE_WORDS = setOf("claire", "ok", "dis")
        private val HELP = setOf(
            "help", "que sais tu faire", "tu sais faire quoi", "qu est ce que tu sais faire", "comment ca marche",
        )
        private val PLAY_VERBS = setOf(
            "mets", "met", "mettre", "lance", "lancer", "joue", "jouer", "regarde", "regarder", "voir", "play", "passe",
        )
        private val OPEN_VERBS = setOf(
            "ouvre", "ouvrir", "demarre", "demarrer", "va", "aller", "affiche", "afficher", "montre", "montrer", "open",
        )
        private val SEARCH_VERBS = setOf("cherche", "chercher", "recherche", "rechercher", "trouve", "trouver", "search")
        private val VERB_COMPLEMENTS = setOf("moi", "dans", "sur", "vers")
        private val FILLERS = setOf(
            "le", "la", "les", "l", "un", "une", "des", "du", "de", "d", "moi", "me", "m", "stp", "svp",
            "s", "il", "te", "plait", "je", "veux", "voudrais", "aimerais", "peux", "tu", "pour", "au", "a",
            "chaine", "film", "appli", "application", "claire", "please", "the", "mon", "ma", "mes",
        )
        private val PLAYLISTS = setOf("listes", "liste", "m3u", "listes m3u", "playlists", "playlist")
        private val SECTIONS: Map<String, ClaireSection> = buildMap {
            listOf("direct", "en direct", "tv", "tele", "television", "chaines", "live", "tv en direct")
                .forEach { put(it, ClaireSection.LIVE) }
            listOf("films", "vod", "videos", "video", "demande", "series", "serie", "cinema", "video demande")
                .forEach { put(it, ClaireSection.VOD) }
            listOf("jeux", "jeu", "gaming", "games", "gaming hub", "jeux video", "hub")
                .forEach { put(it, ClaireSection.GAMING) }
            listOf("applications", "apps", "app", "applis").forEach { put(it, ClaireSection.APPS) }
            listOf("parametres", "reglages", "options", "configuration", "parametre")
                .forEach { put(it, ClaireSection.SETTINGS) }
        }
    }
}
