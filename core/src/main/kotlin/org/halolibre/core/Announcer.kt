package org.halolibre.core

/**
 * Rythmes de vibration, en millisecondes : attente, vibration, pause, vibration…
 * Le nombre d'impulsions distingue les messages sans regarder l'écran.
 */
enum class Buzz(vararg pattern: Long) {
    /** Un virage approche. */
    SOON(0, 150),
    /** Deux impulsions : à droite. */
    RIGHT(0, 350, 200, 350),
    /** Trois impulsions : à gauche. */
    LEFT(0, 350, 200, 350, 200, 350),
    OFF_ROUTE(0, 1200),
    ARRIVED(0, 150, 120, 150, 120, 150, 120, 600);

    val timings: LongArray = pattern
}

/** Ce qu'il faut dire et faire sentir. [speech] peut être vide (vibration seule). */
data class Cue(val speech: String, val buzz: Buzz?)

/**
 * Décide quand annoncer : une fois à l'approche d'un virage, une fois au moment de tourner, et à chaque
 * changement important (hors trajet, nouvel itinéraire, arrivée). Une instance suit un seul trajet.
 */
class Announcer {
    private var announced: Maneuver? = null
    private var atTurn: Maneuver? = null
    private var wasOffRoute = false
    private var finished = false

    /** [speed] en mètres par seconde : plus on va vite, plus l'ordre de tourner vient tôt. */
    fun on(nav: NavUpdate, speed: Double): Cue? {
        if (finished) return null
        if (nav.arrived) {
            finished = true
            return arrived()
        }
        if (nav.offRoute) {
            if (wasOffRoute) return null
            wasOffRoute = true
            return offRoute()
        }
        wasOffRoute = false
        val next = nav.next ?: return null
        val now = maxOf(NOW_METERS, speed * NOW_SECONDS)
        if (nav.toNext <= now) {
            if (atTurn == next) return null
            atTurn = next
            announced = next
            val follow = nav.then
            val speech = next.label +
                if (follow == null) "." else tr(", puis ${lower(follow)}.", ", then ${lower(follow)}.")
            // Juste après le virage, le point passé reste le « prochain » quelques mètres : rien à répéter.
            return Cue(speech, side(next))
        }
        if (nav.toNext <= Guidance.APPROACH_METERS && announced != next) {
            announced = next
            // Trop près pour une annonce d'approche : l'ordre de tourner suffira.
            if (nav.toNext < now + 25) return null
            val meters = maxOf(10, ((nav.toNext + 5) / 10).toInt() * 10)
            return Cue(tr("Dans $meters mètres, ${lower(next)}.", "In $meters metres, ${lower(next)}."), Buzz.SOON)
        }
        return null
    }

    fun offRoute() = Cue(tr("Vous quittez le trajet.", "You are off the route."), Buzz.OFF_ROUTE)

    private fun lower(m: Maneuver) = m.label.replaceFirstChar { it.lowercase() }
    private fun side(m: Maneuver) = if (m.angle >= 0) Buzz.RIGHT else Buzz.LEFT

    companion object {
        private const val NOW_METERS = 30.0
        private const val NOW_SECONDS = 5.0

        fun rerouted() = Cue(tr("Nouvel itinéraire.", "New route."), null)
        /** En mode boussole, il n'y a pas de virage à annoncer : seulement l'arrivée. */
        fun arrived() = Cue(tr("Vous êtes arrivé.", "You have arrived."), Buzz.ARRIVED)
    }
}
