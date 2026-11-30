package org.halolibre.core

/** Ce que l'application peut faire quand le SmartHalo lui transmet un tapotement. */
enum class TapAction(private val fr: String, private val en: String) {
    NONE("Rien", "Nothing"),
    CLOCK("Montrer l'heure", "Show the time"),
    GOAL("Montrer l'objectif, ou la batterie sans objectif", "Show the goal, or the battery if no goal"),
    BATTERY("Montrer la batterie", "Show the battery"),
    LIGHT("Allumer ou éteindre le feu", "Turn the light on or off"),
    LIGHT_MODE("Changer le mode du feu", "Change the light mode"),
    RING_DISPLAY("Changer l'affichage de l'anneau", "Change what the ring shows"),
    STOP_GUIDE("Arrêter le guidage", "Stop guidance"),
    END_RIDE("Terminer la sortie", "End the ride");

    val title get() = tr(fr, en)

    /** Vrai quand l'action a un sens en tapant l'écran du téléphone : le feu appartient au SmartHalo. */
    val onScreen get() = this != LIGHT && this != LIGHT_MODE
}

/**
 * Association entre un rythme d'appuis et une action. Un rythme s'écrit avec S (court) et L (long),
 * 8 appuis au maximum.
 */
object Gestures {
    const val MAX_TAPS = 8
    /** Deux appuis courts : le SmartHalo commande lui-même le feu, sauf si l'application le lui retire. */
    const val DOUBLE = "SS"

    val DEFAULT: Map<String, TapAction> = mapOf("S" to TapAction.CLOCK, "L" to TapAction.GOAL, DOUBLE to TapAction.LIGHT)

    fun key(taps: List<Boolean>) = taps.joinToString("") { if (it) "L" else "S" }
    fun taps(key: String) = key.map { it == 'L' }

    /** Raison pour laquelle ce rythme ne peut pas être attribué, ou null s'il est libre. */
    fun reserved(key: String, alarmCode: List<Boolean>?): String? = when {
        key.isEmpty() || key.length > MAX_TAPS || key.any { it != 'S' && it != 'L' } -> tr("Composez de 1 à $MAX_TAPS appuis.", "Enter 1 to $MAX_TAPS taps.")
        key == "LLLSSSS" -> tr("Le SmartHalo réserve ce rythme à sa démonstration.", "The SmartHalo keeps this pattern for its demo.")
        key == "LLLLSSS" -> tr("Le SmartHalo réserve ce rythme à une animation.", "The SmartHalo keeps this pattern for an animation.")
        key == "SSSLSSSL" -> tr("Le SmartHalo réserve ce rythme à une mélodie cachée.", "The SmartHalo keeps this pattern for a hidden tune.")
        alarmCode != null && key == key(alarmCode) -> tr("C'est votre code d'alarme : le SmartHalo le garde pour lui.", "This is your alarm code: the SmartHalo keeps it for itself.")
        else -> null
    }

    /** Vrai quand l'application doit retirer au SmartHalo la commande du feu par deux appuis courts. */
    fun takesOverLight(map: Map<String, TapAction>) = (map[DOUBLE] ?: TapAction.LIGHT) != TapAction.LIGHT

    /**
     * Action à exécuter par l'application. Pour le double appui réglé sur le feu, il n'y a rien à faire :
     * le SmartHalo l'a déjà fait.
     */
    fun resolve(map: Map<String, TapAction>, key: String): TapAction {
        val action = map[key] ?: TapAction.NONE
        return if (key == DOUBLE && action == TapAction.LIGHT) TapAction.NONE else action
    }

    /** Attribue [action] ; « Rien » retire le rythme, sauf le double appui qui doit rester désactivable. */
    fun assign(map: Map<String, TapAction>, key: String, action: TapAction): Map<String, TapAction> =
        if (action == TapAction.NONE && key != DOUBLE && key !in DEFAULT) map - key else map + (key to action)

    fun encode(map: Map<String, TapAction>) = map.entries.joinToString(",") { "${it.key}=${it.value.name}" }

    fun decode(text: String?): Map<String, TapAction> {
        if (text == null) return DEFAULT
        return text.split(',').mapNotNull { entry ->
            val (key, name) = entry.split('=').takeIf { it.size == 2 } ?: return@mapNotNull null
            val action = TapAction.entries.firstOrNull { it.name == name } ?: return@mapNotNull null
            if (reserved(key, null) != null) null else key to action
        }.toMap()
    }
}

/**
 * Reconnaît un rythme d'appuis sur l'écran, comme le fait le SmartHalo sur son capteur : un appui
 * maintenu au moins [LONG_MS] est long, et [GAP_MS] de silence terminent la séquence.
 */
class TapCollector {
    private val taps = mutableListOf<Boolean>()

    val current: List<Boolean> get() = taps.toList()

    fun add(heldMs: Long) {
        if (taps.size < Gestures.MAX_TAPS) taps.add(heldMs >= LONG_MS)
    }

    /** La séquence terminée, qui repart de zéro. */
    fun take(): List<Boolean> = current.also { taps.clear() }

    companion object {
        const val LONG_MS = 400L
        const val GAP_MS = 900L
    }
}
