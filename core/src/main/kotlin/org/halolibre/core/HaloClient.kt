package org.halolibre.core

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout

/** Écriture sur une caractéristique ; fournie par la couche Android ou par un appareil simulé. */
fun interface HaloLink {
    suspend fun write(characteristic: String, value: ByteArray)
}

class HaloException(message: String) : Exception(message)

data class Versions(val firmware: String, val bootloader: String, val hardware: Int)

data class DeviceState(
    val battery: Int, val charging: Boolean, val compass: Int, val frontEnabled: Boolean, val frontLit: Boolean,
    val temperature: Int, val plugged: Boolean, val travelMode: Boolean,
)

data class AlarmReport(val armed: Boolean, val triggers: Int, val aggressive: Boolean, val mode: Int)

class HaloClient(private val link: HaloLink, private val timeoutMs: Long = 6000) {
    private val mutex = Mutex()
    private val replies = Reassembler()
    private val events = Reassembler()
    @Volatile private var keys: SessionKeys? = null
    @Volatile private var pending: CompletableDeferred<ByteArray>? = null
    var onEvent: (HaloEvent) -> Unit = {}

    /** À appeler pour chaque notification reçue. */
    fun onNotification(characteristic: String, value: ByteArray) {
        val reply = Gatt.PAYLOAD.indexOf(characteristic)
        val event = Gatt.UP_PAYLOAD.indexOf(characteristic)
        when {
            reply >= 0 -> replies.chunk(reply, value)
            event >= 0 -> events.chunk(event, value)
            characteristic == Gatt.CTRL -> {
                val (data, encrypted) = replies.finish(value) ?: return
                val waiter = pending ?: return
                runCatching { if (encrypted) keys!!.decrypt(data) else data }
                    .onSuccess { waiter.complete(it) }
                    .onFailure { waiter.completeExceptionally(HaloException(tr("réponse illisible", "unreadable reply"))) }
            }
            characteristic == Gatt.UP_CTRL -> {
                val (data, encrypted) = events.finish(value) ?: return
                val clear = runCatching { if (encrypted) keys!!.decrypt(data) else data }.getOrNull() ?: return
                HaloEvent.parse(clear)?.let(onEvent)
            }
        }
    }

    private suspend fun exchange(message: ByteArray, plain: Boolean): ByteArray {
        val k = keys
        val encrypted = !plain && k != null
        val data = if (encrypted) k!!.encrypt(message) else message
        val waiter = CompletableDeferred<ByteArray>()
        replies.clear()
        pending = waiter
        try {
            Frames.chunks(data).forEachIndexed { i, chunk -> link.write(Gatt.PAYLOAD[i], chunk) }
            link.write(Gatt.CTRL, Frames.ctrl(data.size, encrypted))
            return withTimeout(timeoutMs) { waiter.await() }
        } catch (e: TimeoutCancellationException) {
            throw HaloException(tr("le SmartHalo ne répond pas", "the SmartHalo is not responding"))
        } finally {
            pending = null
        }
    }

    suspend fun request(message: ByteArray): ByteArray = mutex.withLock { exchange(message, plain = false) }

    /** Envoie une commande et renvoie les données si l'appareil répond OK. */
    suspend fun call(message: ByteArray): ByteArray {
        val r = request(message)
        if (r.isEmpty() || r[0].toInt() != 0) {
            val code = r.firstOrNull()?.toInt()
            val label = when (code) { 1 -> tr("échec", "failed"); 2 -> tr("refusé", "refused"); 3 -> tr("non pris en charge", "not supported"); else -> tr("code $code", "code $code") }
            throw HaloException(tr("commande ${message.copyOf(2).toHex()} : $label", "command ${message.copyOf(2).toHex()}: $label"))
        }
        return r.copyOfRange(1, r.size)
    }

    suspend fun handshake() = mutex.withLock {
        keys = null
        val hello = exchange(Commands.publicKey(), plain = true)
        if (hello.size < 69 || hello[0].toInt() != 0) throw HaloException(tr("poignée de main refusée", "handshake refused"))
        val mine = HaloCrypto.generateKeyPair()
        keys = HaloCrypto.sessionKeys(mine, hello.copyOfRange(1, 65), hello.copyOfRange(65, 69))
        // Envoyé en clair ; la réponse revient déjà chiffrée.
        val ack = exchange(Commands.centralKey(HaloCrypto.encodePublic(mine)), plain = true)
        if (ack.size != 1 || ack[0].toInt() != 0) {
            keys = null
            throw HaloException(tr("canal chiffré refusé", "encrypted channel refused"))
        }
    }

    fun reset() {
        keys = null
        replies.clear()
        events.clear()
        pending?.completeExceptionally(HaloException(tr("déconnecté", "disconnected")))
    }

    suspend fun versions(): Versions {
        val d = call(Commands.versions())
        if (d.size < 9) throw HaloException(tr("versions illisibles", "unreadable versions"))
        return Versions(d.copyOfRange(0, 4).joinToString("."), d.copyOfRange(4, 8).joinToString("."), d[8].toInt())
    }

    suspend fun serial(): String = call(Commands.serial()).toString(Charsets.US_ASCII).trimEnd('\u0000')

    suspend fun authenticate(password: ByteArray): Boolean =
        request(Commands.authenticate(password)).firstOrNull()?.toInt() == 0

    suspend fun setPassword(password: ByteArray) { call(Commands.setPassword(password)) }

    /**
     * Efface le mot de passe enregistré. L'appareil garde l'ancien en mémoire jusqu'à son
     * prochain redémarrage complet.
     */
    suspend fun resetPassword() {
        val seed = call(Commands.resetSeed())
        if (seed.size < 4) throw HaloException(tr("graine illisible", "unreadable seed"))
        call(Commands.resetPassword(HaloCrypto.resetProof(seed.copyOf(4))))
    }

    suspend fun state(): DeviceState {
        val d = call(Commands.deviceState())
        if (d.size < 9) throw HaloException(tr("état illisible", "unreadable state"))
        fun u(i: Int) = d[i].toInt() and 0xff
        val compass = ((u(2) shl 8) or u(3)).toShort().toInt()
        return DeviceState(u(0), u(1) != 0, compass, u(4) != 0, u(5) != 0, d[6].toInt(), u(7) != 0, u(8) != 0)
    }

    suspend fun alarmReport(): AlarmReport {
        val d = call(Commands.alarmReport())
        if (d.size < 4) throw HaloException(tr("rapport d'alarme illisible", "unreadable alarm report"))
        return AlarmReport(d[0].toInt() != 0, d[1].toInt() and 0xff, d[2].toInt() != 0, d[3].toInt())
    }

    suspend fun alarmArm(armed: Boolean) {
        val seed = call(Commands.alarmSeed()).copyOf(4)
        call(Commands.alarmArm(seed, armed))
    }

    suspend fun alarmConfigure(taps: List<Boolean>?, mode: AlarmMode, aggressive: Boolean) {
        val seed = call(Commands.alarmSeed()).copyOf(4)
        call(Commands.alarmConfig(seed, taps, mode, aggressive))
    }
}
