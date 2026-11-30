package org.halolibre.app.data

import org.halolibre.core.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.halolibre.app.BuildConfig
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Requêtes vers les services publics de recherche et d'itinéraire. */
object Http {
    private val lock = Mutex()
    private val lastByHost = HashMap<String, Long>()

    /** Les serveurs publics d'OpenStreetMap demandent au plus une requête par seconde. */
    private fun spacing(host: String) = when {
        host.endsWith("openstreetmap.org") || host.endsWith("openstreetmap.de") -> 1100L
        // Le calcul altimétrique admet 5 requêtes par seconde.
        host == "data.geopf.fr" -> 220L
        else -> 150L
    }

    suspend fun get(address: String): String = request(address, null, emptyMap())

    /** Envoie [json] ; les coordonnées ne figurent ainsi pas dans l'adresse. */
    suspend fun post(address: String, json: String, headers: Map<String, String> = emptyMap()): String =
        request(address, json, headers)

    private suspend fun request(address: String, json: String?, headers: Map<String, String>): String = withContext(Dispatchers.IO) {
        val url = URL(address)
        require(url.protocol == "https") { tr("adresse non sécurisée refusée", "insecure address refused") }
        lock.withLock {
            val wait = (lastByHost[url.host] ?: 0) + spacing(url.host) - System.currentTimeMillis()
            if (wait > 0) delay(wait)
            lastByHost[url.host] = System.currentTimeMillis()
        }
        val c = url.openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 10_000
            c.readTimeout = 20_000
            c.setRequestProperty("User-Agent", "HaloLibre/${BuildConfig.VERSION_NAME} (Android, application libre pour SmartHalo 1)")
            c.setRequestProperty("Accept", "application/json")
            headers.forEach { (name, value) -> c.setRequestProperty(name, value) }
            if (json != null) {
                c.requestMethod = "POST"
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                c.outputStream.use { it.write(json.toByteArray(Charsets.UTF_8)) }
            }
            if (c.responseCode !in 200..299) throw IOException(tr("le service répond ${c.responseCode}", "the service answered ${c.responseCode}"))
            c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }
}
