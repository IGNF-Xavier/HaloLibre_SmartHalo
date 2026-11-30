package org.halolibre.core

/** Ce que l'application peut faire quand le SmartHalo lui transmet un tapotement. */
enum class TapAction(val title: String) {
    NONE("Rien"),
    CLOCK("Montrer l'heure"),
    GOAL("Montrer l'objectif, ou la batterie sans objectif"),
    BATTERY("Montrer la batterie"),
    LIGHT("Allumer ou éteindre le feu"),
    LIGHT_MODE("Changer le mode du feu"),
    RING_DISPLAY("Changer l'affichage de l'anneau"),
    STOP_GUIDE("Arrêter le guidage"),
    END_RIDE("Terminer la sortie"),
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
        key.isEmpty() || key.length > MAX_TAPS || key.any { it != 'S' && it != 'L' } -> "Composez de 1 à $MAX_TAPS appuis."
        key == "LLLSSSS" -> "Le SmartHalo réserve ce rythme à sa démonstration."
        key == "LLLLSSS" -> "Le SmartHalo réserve ce rythme à une animation."
        key == "SSSLSSSL" -> "Le SmartHalo réserve ce rythme à une mélodie cachée."
        alarmCode != null && key == key(alarmCode) -> "C'est votre code d'alarme : le SmartHalo le garde pour lui."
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
