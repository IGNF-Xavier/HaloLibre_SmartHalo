package org.halolibre.core

import kotlinx.coroutines.yield
import java.math.BigInteger
import java.security.KeyFactory
import java.security.interfaces.ECPublicKey
import java.security.spec.ECPoint
import java.security.spec.ECPublicKeySpec
import javax.crypto.KeyAgreement

/** Appareil simulé, écrit d'après le micrologiciel publié (bslink.c et auth.c). */
class FakeHalo : HaloLink {
    lateinit var client: HaloClient
    private val rx = Reassembler()
    private val pair = HaloCrypto.generateKeyPair()
    private val seed = byteArrayOf(9, 8, 7, 6)
    private var keys: SessionKeys? = null
    private var resetSeed: ByteArray? = null
    var storedPassword = ByteArray(0)
    var activePassword = ByteArray(0)
    var authed = false
    val received = mutableListOf<ByteArray>()
    var silent = false

    override suspend fun write(characteristic: String, value: ByteArray) {
        yield()
        val i = Gatt.PAYLOAD.indexOf(characteristic)
        if (i >= 0) { check(value.size == 20); rx.chunk(i, value); return }
        check(characteristic == Gatt.CTRL && value.size == 4)
        val (raw, encrypted) = checkNotNull(rx.finish(value))
        if (silent) return
        val msg = if (encrypted) keys!!.decrypt(raw) else raw
        received += msg
        handle(msg, encrypted)
    }

    private fun notify(data: ByteArray, up: Boolean = false) {
        val k = keys
        val out = if (k != null) k.encrypt(data) else data
        val chars = if (up) Gatt.UP_PAYLOAD else Gatt.PAYLOAD
        Frames.chunks(out).forEachIndexed { i, c -> client.onNotification(chars[i], c) }
        client.onNotification(if (up) Gatt.UP_CTRL else Gatt.CTRL, Frames.ctrl(out.size, k != null))
    }

    fun emit(event: ByteArray) = notify(event, up = true)

    private fun handle(m: ByteArray, encrypted: Boolean) {
        val service = m[0].toInt()
        val command = m[1].toInt()
        val arg = m.copyOfRange(2, m.size)
        if (service == 0 && command == 1) { keys = null; notify(byteArrayOf(0) + HaloCrypto.encodePublic(pair) + seed); return }
        if (service == 0 && command == 2) {
            // Côté appareil : même secret ECDH, calculé avec sa clé privée.
            val params = (pair.public as ECPublicKey).params
            val point = ECPoint(BigInteger(1, arg.copyOfRange(0, 32)), BigInteger(1, arg.copyOfRange(32, 64)))
            val peer = KeyFactory.getInstance("EC").generatePublic(ECPublicKeySpec(point, params))
            val secret = KeyAgreement.getInstance("ECDH").run { init(pair.private); doPhase(peer, true); generateSecret() }
            seed.copyInto(secret, 16)
            keys = SessionKeys(secret.copyOfRange(0, 16), secret.copyOfRange(16, 32))
            notify(byteArrayOf(0)); return
        }
        if (!encrypted) { notify(byteArrayOf(2)); return }
        when {
            service == 0 && command == 0 -> notify(byteArrayOf(0, 1, 7, 6, 0, 1, 0, 1, 0, 1))
            service == 0 && command == 3 -> {
                authed = arg.contentEquals(activePassword)
                notify(byteArrayOf(if (authed) 0 else 1))
            }
            service == 0 && command == 6 -> { resetSeed = byteArrayOf(1, 2, 3, 4); notify(byteArrayOf(0) + resetSeed!!) }
            service == 0 && command == 7 -> {
                val ok = resetSeed != null && arg.contentEquals(HaloCrypto.resetProof(resetSeed!!))
                if (ok) storedPassword = ByteArray(0)
                notify(byteArrayOf(if (ok) 0 else 1))
            }
            !authed -> notify(byteArrayOf(2))
            service == 0 && command == 4 -> { storedPassword = arg; activePassword = arg; notify(byteArrayOf(0)) }
            service == 4 && command == 1 -> notify(byteArrayOf(0, 77, 0, 1, 14, 1, 0, 21, 0, 0))
            else -> notify(byteArrayOf(0))
        }
    }

    /** Redémarrage complet : le mot de passe enregistré devient actif. */
    fun reboot() { activePassword = storedPassword; authed = false; keys = null }
}
