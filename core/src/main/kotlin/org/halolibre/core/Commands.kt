package org.halolibre.core

/** Couleur au format teinte, saturation, luminosité (0-255). */
data class Hsl(val h: Int, val s: Int = 255, val l: Int = 128) {
    companion object {
        val GREEN = Hsl(85)
        val BLUE = Hsl(160)
        val ORANGE = Hsl(24)
        val RED = Hsl(0)
        val PURPLE = Hsl(200)
        val WHITE = Hsl(0, 0, 200)
    }
}

/** Directions de l'écran de navigation fixe. */
enum class Heading(val code: Int) {
    DESTINATION(0), FRONT(1), FRONT_RIGHT(2), RIGHT(3), BACK_RIGHT(4), FRONT_LEFT(5), LEFT(6), BACK_LEFT(7), BACK(8)
}

enum class FrontMode(val code: Int) { STEADY(0), BLINK(1), STROBE(2) }
enum class AlarmMode(val code: Int) { MANUAL(0), ON_DISCONNECT(1), PROXIMITY(2) }
data class Note(val hz: Int, val ms: Int)

/**
 * Messages applicatifs : [service, commande, arguments].
 * La commande « entrer en mode mise à jour » est volontairement absente.
 */
object Commands {
    private fun msg(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }
    private fun u8(v: Int) = v.coerceIn(0, 255)
    private fun hi(v: Int) = (v shr 8) and 0xff
    private fun lo(v: Int) = v and 0xff

    // Service 0 : identification
    fun versions() = msg(0, 0)
    fun publicKey() = msg(0, 1)
    fun centralKey(xy: ByteArray) = msg(0, 2) + xy
    fun authenticate(password: ByteArray) = msg(0, 3) + password
    fun setPassword(password: ByteArray) = msg(0, 4) + password.also { require(it.size == 32 || it.isEmpty()) }
    fun serial() = msg(0, 5, 0)
    fun resetSeed() = msg(0, 6)
    fun resetPassword(proof: ByteArray) = msg(0, 7) + proof

    // Service 1 : affichage
    fun logo() = msg(1, 0)
    fun navShow(c: Hsl, heading: Heading, progress: Int = 0) =
        msg(1, 1, c.h, c.s, c.l, heading.code, progress.coerceIn(0, 100))
    fun navReroute() = msg(1, 2)
    fun navOff() = msg(1, 3)
    fun frontLight(on: Boolean) = msg(1, 4, if (on) 1 else 0)
    fun progress(from: Hsl, to: Hsl, cycleMs: Int, percent: Int) = msg(
        1, 5, from.h, from.s, from.l, to.h, to.s, to.l, hi(cycleMs), lo(cycleMs), percent.coerceIn(0, 100), 1,
    )
    fun progressOff() = msg(1, 6)
    fun notification(a: Hsl, b: Hsl, fadeIn: Int, on: Int, fadeOut: Int, off: Int, repeat: Int) = msg(
        1, 7, a.h, a.s, a.l, b.h, b.s, b.l, hi(fadeIn), lo(fadeIn), hi(on), lo(on),
        hi(fadeOut), lo(fadeOut), hi(off), lo(off), u8(repeat),
    )
    fun compass(c: Hsl, degrees: Int) = msg(1, 11, c.h, c.s, c.l, hi(degrees), lo(degrees))
    fun compassOff() = msg(1, 12)
    fun ledsOff() = msg(1, 14)
    fun brightness(percent: Int) = msg(1, 15, percent.coerceIn(0, 100))
    fun frontSettings(mode: FrontMode, percent: Int) = msg(1, 16, mode.code, percent.coerceIn(0, 100))
    /** Flèche orientée : angle en degrés, positif vers la droite ; [progress] se remplit à l'approche. */
    fun navAngle(c: Hsl, angle: Int, progress: Int, nextAngle: Int? = null): ByteArray {
        val base = msg(1, 17, c.h, c.s, c.l, hi(angle), lo(angle), progress.coerceIn(0, 100))
        return if (nextAngle == null) base else base + msg(hi(nextAngle), lo(nextAngle), progress.coerceIn(1, 100))
    }
    fun speedometer(percent: Int) = msg(1, 18, percent.coerceIn(0, 100))
    fun speedometerOff() = msg(1, 19)
    fun lowBatterySignal(volume: Int) = msg(1, 21, u8(volume))
    fun pointer(c: Hsl, degrees: Int) = msg(1, 22, c.h, c.s, c.l, hi(degrees), lo(degrees))
    fun pointerOff() = msg(1, 23)
    fun clock(hour: Int, minute: Int, hourColor: Hsl = Hsl.BLUE, minuteColor: Hsl = Hsl.WHITE, durationMs: Int = 4000) = msg(
        1, 28, hour % 12, hourColor.h, hourColor.s, hourColor.l, minute % 60, minuteColor.h, minuteColor.s, minuteColor.l,
        minuteColor.h, minuteColor.s, minuteColor.l, hi(durationMs), lo(durationMs), 1, 1, 0,
    )
    fun clockOff() = msg(1, 29)
    /** Vrai : deux appuis courts ne commandent plus le feu, jusqu'à la prochaine déconnexion. */
    fun tapLightTakeover(on: Boolean) = msg(1, 30, if (on) 1 else 0)
    fun showBattery() = msg(1, 31)

    // Service 2 : son
    fun playSound(volume: Int, notes: List<Note>, repeat: Int = 0): ByteArray {
        require(notes.size in 1..16)
        var out = msg(2, 0, volume.coerceIn(0, 100), u8(repeat))
        for (n in notes) out += msg(hi(n.hz), lo(n.hz), hi(n.ms), lo(n.ms))
        return out
    }
    fun stopSound() = msg(2, 1)
    fun touchSound(volume: Int, enabled: Boolean) = msg(2, 2, volume.coerceIn(0, 100), if (enabled) 1 else 0)

    // Service 3 : alarme
    fun alarmReport() = msg(3, 0)
    fun alarmSeed() = msg(3, 1)
    fun alarmArm(seed: ByteArray, armed: Boolean) = msg(3, 2) + seed + msg(if (armed) 1 else 0)
    /** [taps] : exactement 5 appuis, true = long. Null supprime le code. */
    fun alarmConfig(seed: ByteArray, taps: List<Boolean>?, mode: AlarmMode, aggressive: Boolean): ByteArray {
        require(taps == null || taps.size == 5) { tr("le code compte 5 appuis", "the code has 5 taps") }
        val code = taps?.foldIndexed(0) { i, acc, long -> if (long) acc or (1 shl i) else acc } ?: 0
        return msg(3, 3) + seed + msg(code, taps?.size ?: 0, mode.code, if (aggressive) 1 else 0)
    }

    // Service 4 : appareil (la commande 0, mise à jour, n'est pas exposée)
    fun deviceState() = msg(4, 1)
    fun setName(name: String): ByteArray {
        val bytes = name.toByteArray(Charsets.UTF_8)
        require(bytes.size <= 19) { tr("nom trop long (19 octets au maximum)", "name too long (19 bytes at most)") }
        return msg(4, 2) + bytes
    }
    fun calibrateCompass() = msg(4, 3)
    fun shutdown() = msg(4, 4)
    fun travelMode(on: Boolean) = msg(4, 6, if (on) 1 else 0)
}

sealed interface HaloEvent {
    /** Séquence d'appuis, true = long. */
    data class Touch(val taps: List<Boolean>) : HaloEvent
    data class Alarm(val armed: Boolean) : HaloEvent
    data class Movement(val moving: Boolean) : HaloEvent
    data class FrontLight(val enabled: Boolean, val lit: Boolean, val byTouch: Boolean) : HaloEvent
    data class Battery(val percent: Int, val temperature: Int, val plugged: Boolean) : HaloEvent

    companion object {
        fun parse(d: ByteArray): HaloEvent? {
            fun u(i: Int) = d[i].toInt() and 0xff
            if (d.isEmpty()) return null
            return when {
                u(0) == 0 && d.size >= 3 -> Touch((0 until minOf(u(2), 8)).map { (u(1) shr it) and 1 == 1 })
                u(0) == 1 && d.size >= 2 -> Alarm(u(1) != 0)
                u(0) == 2 && d.size >= 2 -> Movement(u(1) != 0)
                u(0) == 3 && d.size >= 4 -> FrontLight(u(1) != 0, u(2) != 0, u(3) != 0)
                u(0) == 4 && d.size >= 4 -> Battery(u(1), d[2].toInt(), u(3) != 0)
                else -> null
            }
        }
    }
}
