package org.halolibre.core

import java.math.BigInteger
import java.security.AlgorithmParameters
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECParameterSpec
import java.security.spec.ECPoint
import java.security.spec.ECPublicKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Transport Bluetooth du SmartHalo 1. Voir docs/PROTOCOLE.md. */
object Gatt {
    fun uuid(id: Int) = "9254%04x-d6ed-4617-a4b4-d749f57710ce".format(id)
    val SERVICE = uuid(0x0000)
    val CTRL = uuid(0x0001)
    val PAYLOAD = List(4) { uuid(0x0010 + it) }
    val UP_CTRL = uuid(0x0101)
    val UP_PAYLOAD = List(4) { uuid(0x0110 + it) }
    /** UUID 16 bits annoncé par l'appareil. */
    const val ADVERTISED = "00005348-0000-1000-8000-00805f9b34fb"
    const val CHUNK = 20
    const val MAX_MESSAGE = 80
}

object Frames {
    /** Découpe un message en blocs de 20 octets (le dernier est complété par des zéros). */
    fun chunks(data: ByteArray): List<ByteArray> {
        require(data.size in 1..Gatt.MAX_MESSAGE) { tr("message de ${data.size} octets", "${data.size}-byte message") }
        return (data.indices step Gatt.CHUNK).map { start ->
            data.copyOfRange(start, minOf(start + Gatt.CHUNK, data.size)).copyOf(Gatt.CHUNK)
        }
    }

    fun ctrl(length: Int, encrypted: Boolean) = byteArrayOf(length.toByte(), if (encrypted) 1 else 0, 0, 0)
}

/** Réassemble les notifications : blocs de données puis caractéristique de contrôle. */
class Reassembler {
    private val parts = arrayOfNulls<ByteArray>(4)

    fun chunk(index: Int, value: ByteArray) { parts[index] = value.copyOf() }

    /** Renvoie (données, chiffré) ou null si le message est incomplet. */
    fun finish(ctrl: ByteArray): Pair<ByteArray, Boolean>? {
        if (ctrl.size < 2) return null
        val length = ctrl[0].toInt() and 0xff
        if (length > Gatt.MAX_MESSAGE) return null
        val out = ByteArray(length)
        var offset = 0
        var i = 0
        while (offset < length) {
            val p = parts[i] ?: return null
            val n = minOf(Gatt.CHUNK, length - offset)
            if (p.size < n) return null
            p.copyInto(out, offset, 0, n)
            offset += n
            i++
        }
        parts.fill(null)
        return out to (ctrl[1].toInt() != 0)
    }

    fun clear() = parts.fill(null)
}

class SessionKeys(private val key: ByteArray, private val iv: ByteArray) {
    private fun run(mode: Int, data: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/CBC/PKCS5Padding")
        c.init(mode, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
        return c.doFinal(data)
    }

    fun encrypt(data: ByteArray) = run(Cipher.ENCRYPT_MODE, data)
    fun decrypt(data: ByteArray) = run(Cipher.DECRYPT_MODE, data)
}

object HaloCrypto {
    /** Constante présente dans le micrologiciel publié, utilisée pour la réinitialisation. */
    private val RESET_SALT = hex("705f71c590619e0cb99d34707d2360d8")

    fun generateKeyPair(): KeyPair =
        KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()

    private fun curve(): ECParameterSpec =
        AlgorithmParameters.getInstance("EC").apply { init(ECGenParameterSpec("secp256r1")) }
            .getParameterSpec(ECParameterSpec::class.java)

    private fun fixed32(n: BigInteger): ByteArray {
        val raw = n.toByteArray()
        val out = ByteArray(32)
        val take = minOf(raw.size, 32)
        raw.copyInto(out, 32 - take, raw.size - take, raw.size)
        return out
    }

    /** Clé publique au format X||Y (64 octets). */
    fun encodePublic(pair: KeyPair): ByteArray {
        val w = (pair.public as ECPublicKey).w
        return fixed32(w.affineX) + fixed32(w.affineY)
    }

    fun sessionKeys(mine: KeyPair, peerXY: ByteArray, seed: ByteArray): SessionKeys {
        require(peerXY.size == 64 && seed.size == 4)
        val point = ECPoint(BigInteger(1, peerXY.copyOfRange(0, 32)), BigInteger(1, peerXY.copyOfRange(32, 64)))
        val peer = KeyFactory.getInstance("EC").generatePublic(ECPublicKeySpec(point, curve()))
        val agreement = KeyAgreement.getInstance("ECDH")
        agreement.init(mine.private)
        agreement.doPhase(peer, true)
        val secret = agreement.generateSecret().copyOf(32)
        seed.copyInto(secret, 16)
        return SessionKeys(secret.copyOfRange(0, 16), secret.copyOfRange(16, 32))
    }

    fun sha256(data: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(data)

    fun resetProof(seed: ByteArray) = sha256(seed + RESET_SALT)

    /**
     * L'appareil n'accepte que 32 octets. Une clé de 64 caractères hexadécimaux (comme celle créée
     * par la page web) est utilisée telle quelle ; une phrase libre est transformée par SHA-256.
     */
    fun passwordBytes(text: String): ByteArray =
        if (Regex("[0-9a-fA-F]{64}").matches(text)) hex(text) else sha256(text.toByteArray(Charsets.UTF_8))
}

fun hex(s: String) = ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
fun ByteArray.toHex() = joinToString("") { "%02x".format(it.toInt() and 0xff) }
