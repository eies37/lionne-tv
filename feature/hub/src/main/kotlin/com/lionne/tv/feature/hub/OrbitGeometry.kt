package com.lionne.tv.feature.hub

import kotlin.math.PI
import kotlin.math.sin

/** Géométrie de l'orbite : où se trouve une carte selon son écart à la carte sélectionnée. */
object OrbitGeometry {
    /** Au-delà, l'orbite n'affiche qu'une fenêtre de cartes autour de la sélection. */
    const val MAX_SLOTS = 10
    const val WINDOW_HALF = 4

    /** Écart circulaire de [index] à la position [position], dans ]-size/2 ; size/2]. */
    fun delta(index: Int, position: Int, size: Int): Int {
        if (size == 0) return 0
        var d = Math.floorMod(index - circularIndex(position, size), size)
        if (d > size / 2) d -= size
        return d
    }

    /** Nombre d'emplacements sur l'anneau. */
    fun slots(size: Int): Int = size.coerceIn(1, MAX_SLOTS)

    /**
     * Angle (radians, repère écran) d'une carte à l'écart [offset] : la sélection est devant (en bas),
     * la carte suivante à sa droite, et ainsi de suite autour de la sphère.
     */
    fun angle(offset: Float, slots: Int): Float = (PI / 2).toFloat() - offset * (2f * PI.toFloat() / slots)

    /** Profondeur de 0 (fond) à 1 (devant). */
    fun depth(angle: Float): Float = (sin(angle) + 1f) / 2f
}
