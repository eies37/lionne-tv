package com.lionne.clairine.phone.launcher

import com.lionne.tv.core.assistant.ClaireEngine
import com.lionne.tv.feature.hub.HubApp
import java.text.Collator
import java.util.Locale

/** Dock du lanceur : quelques applications épinglées, toujours visibles sur l'accueil. */
object Dock {
    const val MAX_APPS = 6

    /**
     * Applications proposées tant que l'utilisateur n'a rien épinglé : téléphone, messages,
     * navigateur, appareil photo, YouTube… celles qui sont installées, dans cet ordre.
     */
    private val CLASSICS = listOf(
        listOf("com.google.android.dialer", "com.android.dialer", "com.samsung.android.dialer", "com.android.contacts"),
        listOf("com.google.android.apps.messaging", "com.samsung.android.messaging", "com.android.mms"),
        listOf("com.android.chrome", "org.mozilla.firefox", "com.sec.android.app.sbrowser", "com.android.browser"),
        listOf("com.google.android.GoogleCamera", "com.sec.android.app.camera", "com.android.camera2", "com.android.camera"),
        listOf("com.google.android.youtube"),
        listOf("com.android.vending"),
    )

    /** Ajoute [packageName] à la fin du dock, ou le retire s'il y est. Le dock reste limité à [MAX_APPS]. */
    fun toggle(current: List<String>, packageName: String): List<String> =
        if (packageName in current) current - packageName else (current + packageName).takeLast(MAX_APPS)

    /** Dock affiché : celui choisi par l'utilisateur, sinon les classiques installés. */
    fun resolve(pinned: List<String>?, installed: Collection<String>): List<String> {
        val available = installed.toSet()
        if (pinned != null) return pinned.filter { it in available }
        return CLASSICS.mapNotNull { choices -> choices.firstOrNull { it in available } }.take(MAX_APPS)
    }
}

/** Tiroir d'applications : tri alphabétique à la française et recherche sans accents. */
object AppDrawer {
    private val collator: Collator = Collator.getInstance(Locale.FRENCH).apply { strength = Collator.PRIMARY }

    fun sorted(apps: List<HubApp>): List<HubApp> = apps.sortedWith { a, b -> collator.compare(a.label, b.label) }

    /** Applications dont le nom contient tous les mots de [query] (majuscules et accents ignorés). */
    fun search(apps: List<HubApp>, query: String): List<HubApp> {
        val words = ClaireEngine.normalize(query).split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty()) return sorted(apps)
        return sorted(apps).filter { app ->
            val label = ClaireEngine.normalize(app.label)
            words.all { it in label }
        }
    }

    /** Lettre de rangement : « É » sous E, les chiffres et symboles sous « # ». */
    fun letter(label: String): String {
        val first = ClaireEngine.normalize(label).firstOrNull() ?: return "#"
        return if (first in 'a'..'z') first.uppercaseChar().toString() else "#"
    }

    /** Applications regroupées par lettre, dans l'ordre alphabétique (« # » en dernier). */
    fun sections(apps: List<HubApp>): List<Pair<String, List<HubApp>>> =
        sorted(apps).groupBy { letter(it.label) }
            .toList()
            .sortedWith(compareBy({ it.first == "#" }, { it.first }))
}
