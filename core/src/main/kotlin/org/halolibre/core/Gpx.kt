package org.halolibre.core

import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import javax.xml.parsers.DocumentBuilderFactory

object Gpx {
    private const val MAX_BYTES = 20_000_000

    /** Lit la trace (trkpt), à défaut l'itinéraire (rtept). */
    fun parse(bytes: ByteArray): Route {
        require(bytes.size <= MAX_BYTES) { tr("fichier GPX trop volumineux", "GPX file too large") }
        val text = bytes.toString(Charsets.UTF_8)
        require(!text.contains("<!DOCTYPE", ignoreCase = true)) { tr("GPX refusé : déclaration DOCTYPE", "GPX refused: DOCTYPE declaration") }
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(ByteArrayInputStream(bytes))
        fun read(tag: String): List<Point> {
            val nodes = doc.getElementsByTagName(tag)
            return (0 until nodes.length).mapNotNull { i ->
                val e = nodes.item(i) as Element
                val lat = e.getAttribute("lat").toDoubleOrNull()
                val lon = e.getAttribute("lon").toDoubleOrNull()
                if (lat == null || lon == null || lat !in -90.0..90.0 || lon !in -180.0..180.0) null
                else Point(lat, lon, e.getElementsByTagName("ele").item(0)?.textContent?.trim()?.toDoubleOrNull())
            }
        }
        val points = read("trkpt").ifEmpty { read("rtept") }
        require(points.size >= 2) { tr("aucune trace exploitable dans ce fichier GPX", "no usable track in this GPX file") }
        val name = doc.getElementsByTagName("name").item(0)?.textContent?.trim().orEmpty()
        return Route(points, name = name)
    }
}
