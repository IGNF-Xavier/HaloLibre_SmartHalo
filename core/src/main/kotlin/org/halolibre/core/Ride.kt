package org.halolibre.core

import java.time.Instant

/** Position GPS. [speed] en m/s, [time] en millisecondes depuis 1970. */
data class Fix(
    val time: Long, val lat: Double, val lon: Double, val ele: Double? = null,
    val accuracy: Double = 10.0, val speed: Double? = null,
) {
    val point get() = Point(lat, lon, ele)
}

data class Sample(val fix: Fix, val distance: Double, val speed: Double)

data class RideStats(
    val distance: Double = 0.0, val movingMs: Long = 0, val elapsedMs: Long = 0,
    val speed: Double = 0.0, val maxSpeed: Double = 0.0,
) {
    val averageSpeed get() = if (movingMs > 0) distance / (movingMs / 1000.0) else 0.0
}

/** Enregistre une sortie en écartant les positions imprécises et la dérive à l'arrêt. */
class RideRecorder {
    private val list = mutableListOf<Sample>()
    val samples: List<Sample> get() = list
    var stats = RideStats()
        private set
    private var anchor: Fix? = null
    private var start: Long? = null

    /** Renvoie true si la position est retenue. */
    fun add(fix: Fix): Boolean {
        if (fix.accuracy > MAX_ACCURACY) return false
        val last = anchor
        if (last == null) {
            anchor = fix; start = fix.time
            list += Sample(fix, 0.0, 0.0)
            return true
        }
        val dt = fix.time - last.time
        if (dt <= 0) return false
        val d = Geo.distance(last.point, fix.point)
        val implied = d / (dt / 1000.0)
        if (implied > MAX_SPEED) return false
        val speed = (fix.speed ?: implied).coerceIn(0.0, MAX_SPEED)
        val moving = speed >= MOVING_SPEED && d >= 2.0
        val elapsed = fix.time - start!!
        if (!moving) {
            stats = stats.copy(elapsedMs = elapsed, speed = 0.0)
            // L'ancre reste en place pour ne pas additionner la dérive ; après un long arrêt on la rafraîchit.
            if (dt > 15_000 && d < 15) { anchor = fix; list += Sample(fix, stats.distance, 0.0) }
            return false
        }
        anchor = fix
        val gap = dt > MAX_GAP_MS
        stats = RideStats(
            distance = stats.distance + d,
            movingMs = stats.movingMs + if (gap) 0 else dt,
            elapsedMs = elapsed,
            speed = speed,
            maxSpeed = maxOf(stats.maxSpeed, speed),
        )
        list += Sample(fix, stats.distance, speed)
        return true
    }

    companion object {
        const val MAX_ACCURACY = 30.0
        const val MAX_SPEED = 28.0 // environ 100 km/h
        const val MOVING_SPEED = 0.8
        const val MAX_GAP_MS = 30_000L
    }
}

/** Dénivelé positif, avec un seuil pour ignorer le bruit de l'altitude GPS. */
fun elevationGain(samples: List<Sample>, threshold: Double = 4.0): Double {
    var reference: Double? = null
    var gain = 0.0
    for (s in samples) {
        val e = s.fix.ele ?: continue
        val r = reference
        if (r == null) reference = e
        else if (e - r >= threshold) { gain += e - r; reference = e }
        else if (r - e >= threshold) reference = e
    }
    return gain
}

/**
 * Estimation grossière de la dépense d'après la vitesse moyenne (valeurs MET usuelles du vélo)
 * et le poids. Renvoie null si le poids n'est pas renseigné.
 */
fun estimateKcal(stats: RideStats, weightKg: Double): Double? {
    if (weightKg !in 25.0..250.0 || stats.movingMs <= 0) return null
    val kmh = stats.averageSpeed * 3.6
    val met = when {
        kmh < 16 -> 4.0
        kmh < 19 -> 6.8
        kmh < 22 -> 8.0
        kmh < 25 -> 10.0
        kmh < 30 -> 12.0
        else -> 15.8
    }
    return met * weightKg * (stats.movingMs / 3_600_000.0)
}

object Export {
    private fun iso(t: Long) = Instant.ofEpochMilli(t).toString()
    private fun n(v: Double, decimals: Int = 7) = String.format(java.util.Locale.ROOT, "%.${decimals}f", v)

    /** Un itinéraire calculé, au format GPX, pour le réutiliser ailleurs. */
    fun routeGpx(route: Route): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8"?>""").append('\n')
        append("""<gpx version="1.1" creator="HaloLibre" xmlns="http://www.topografix.com/GPX/1/1">""").append('\n')
        val name = route.name.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        append("<metadata><name>$name</name><copyright author=\"OpenStreetMap contributors\"/></metadata>\n")
        append("<trk><name>$name</name><type>cycling</type><trkseg>\n")
        for (p in route.points) {
            append("""<trkpt lat="${n(p.lat)}" lon="${n(p.lon)}">""")
            p.ele?.let { append("<ele>${n(it, 1)}</ele>") }
            append("</trkpt>\n")
        }
        append("</trkseg></trk></gpx>\n")
    }

    fun gpx(samples: List<Sample>): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8"?>""").append('\n')
        append("""<gpx version="1.1" creator="HaloLibre" xmlns="http://www.topografix.com/GPX/1/1">""").append('\n')
        append("<trk><name>${tr("Sortie vélo", "Bike ride")}</name><type>cycling</type><trkseg>\n")
        for (s in samples) {
            append("""<trkpt lat="${n(s.fix.lat)}" lon="${n(s.fix.lon)}">""")
            s.fix.ele?.let { append("<ele>${n(it, 1)}</ele>") }
            append("<time>${iso(s.fix.time)}</time></trkpt>\n")
        }
        append("</trkseg></trk></gpx>\n")
    }

    fun tcx(samples: List<Sample>, stats: RideStats, calories: Int = 0): String = buildString {
        require(samples.isNotEmpty())
        val start = iso(samples.first().fix.time)
        append("""<?xml version="1.0" encoding="UTF-8"?>""").append('\n')
        append("""<TrainingCenterDatabase xmlns="http://www.garmin.com/xmlschemas/TrainingCenterDatabase/v2">""")
        append("\n<Activities><Activity Sport=\"Biking\"><Id>$start</Id>\n<Lap StartTime=\"$start\">")
        append("<TotalTimeSeconds>${n(stats.elapsedMs / 1000.0, 1)}</TotalTimeSeconds>")
        append("<DistanceMeters>${n(stats.distance, 1)}</DistanceMeters>")
        append("<MaximumSpeed>${n(stats.maxSpeed, 2)}</MaximumSpeed><Calories>${calories}</Calories>")
        append("<Intensity>Active</Intensity><TriggerMethod>Manual</TriggerMethod>\n<Track>\n")
        for (s in samples) {
            append("<Trackpoint><Time>${iso(s.fix.time)}</Time><Position>")
            append("<LatitudeDegrees>${n(s.fix.lat)}</LatitudeDegrees><LongitudeDegrees>${n(s.fix.lon)}</LongitudeDegrees></Position>")
            s.fix.ele?.let { append("<AltitudeMeters>${n(it, 1)}</AltitudeMeters>") }
            append("<DistanceMeters>${n(s.distance, 1)}</DistanceMeters></Trackpoint>\n")
        }
        append("</Track></Lap></Activity></Activities></TrainingCenterDatabase>\n")
    }
}

/** Journal d'une sortie sur disque : une ligne par position, pour survivre à un arrêt brutal. */
object FixLog {
    fun line(f: Fix) = listOf(f.time, f.lat, f.lon, f.ele ?: "", f.accuracy, f.speed ?: "").joinToString(";")

    fun parse(line: String): Fix? {
        val p = line.split(';')
        if (p.size != 6) return null
        return Fix(
            p[0].toLongOrNull() ?: return null, p[1].toDoubleOrNull() ?: return null, p[2].toDoubleOrNull() ?: return null,
            p[3].toDoubleOrNull(), p[4].toDoubleOrNull() ?: return null, p[5].toDoubleOrNull(),
        )
    }

    fun replay(lines: Sequence<String>) = RideRecorder().also { r -> lines.mapNotNull(::parse).forEach { r.add(it) } }
}
