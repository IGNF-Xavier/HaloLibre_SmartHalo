package org.halolibre.app.data

import android.content.Context
import org.halolibre.core.Fix
import org.halolibre.core.FixLog
import org.halolibre.core.Point
import org.halolibre.core.RideRecorder
import org.halolibre.core.RideStats
import org.halolibre.core.elevationGain
import java.io.File

data class RideSummary(
    val id: Long, val stats: RideStats, val climb: Double, val trace: List<Point>, val sentToHealth: Boolean,
)

/** Une sortie = un journal de positions « id.log », écrit au fil de l'eau. */
class RideStore(context: Context) {
    private val dir = File(context.filesDir, "sorties").apply { mkdirs() }
    private fun log(id: Long) = File(dir, "$id.log")
    private fun mark(id: Long) = File(dir, "$id.sante")

    fun append(id: Long, fix: Fix) = log(id).appendText(FixLog.line(fix) + "\n")
    fun load(id: Long): RideRecorder = log(id).useLines { FixLog.replay(it) }
    fun delete(id: Long) { log(id).delete(); mark(id).delete() }
    fun markSent(id: Long) { mark(id).writeText("") }

    fun summary(id: Long): RideSummary? {
        if (!log(id).exists()) return null
        val r = load(id)
        val step = maxOf(1, r.samples.size / 200)
        val trace = r.samples.filterIndexed { i, _ -> i % step == 0 || i == r.samples.lastIndex }.map { it.fix.point }
        return RideSummary(id, r.stats, elevationGain(r.samples), trace, mark(id).exists())
    }

    fun ids(): List<Long> = dir.listFiles()?.mapNotNull {
        if (it.extension == "log") it.nameWithoutExtension.toLongOrNull() else null
    }?.sortedDescending() ?: emptyList()

    fun all(): List<RideSummary> = ids().mapNotNull { runCatching { summary(it) }.getOrNull() }
}
