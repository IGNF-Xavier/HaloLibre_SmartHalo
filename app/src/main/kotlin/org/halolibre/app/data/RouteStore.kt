package org.halolibre.app.data

import android.content.Context
import org.halolibre.core.SavedRoute
import java.io.File

/** Les trajets préparés, un fichier « id.json » chacun, gardés sur ce téléphone. */
class RouteStore(context: Context) {
    private val dir = File(context.filesDir, "trajets").apply { mkdirs() }
    private fun file(id: Long) = File(dir, "$id.json")

    fun save(route: SavedRoute) {
        // Écriture dans un fichier à part puis renommage : une coupure ne laisse pas un trajet tronqué.
        val draft = File(dir, "${route.id}.tmp")
        draft.writeText(route.toJson())
        check(draft.renameTo(file(route.id)))
    }

    fun delete(id: Long) { file(id).delete() }

    /** Du plus récent au plus ancien ; un fichier illisible est ignoré. */
    fun all(): List<SavedRoute> = (dir.listFiles() ?: emptyArray())
        .filter { it.extension == "json" }
        .mapNotNull { f -> f.nameWithoutExtension.toLongOrNull()?.let { runCatching { SavedRoute.fromJson(it, f.readText()) }.getOrNull() } }
        .sortedByDescending { it.id }
}
