package org.halolibre.app.ride

/** Ce que l'anneau montre quelques secondes à la place du guidage, reproduit à l'écran. */
sealed interface RingOverlay {
    class Clock(val hour: Int, val minute: Int) : RingOverlay
    /** [ofPhone] : sans SmartHalo connecté, c'est la batterie du téléphone qui est montrée. */
    class Battery(val percent: Int, val ofPhone: Boolean) : RingOverlay
    class Goal(val fraction: Float) : RingOverlay
    class GoalReached : RingOverlay
    class Alert(val call: Boolean) : RingOverlay
}
