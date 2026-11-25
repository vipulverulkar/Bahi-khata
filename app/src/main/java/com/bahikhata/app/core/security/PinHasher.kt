package com.bahikhata.app.core.security

import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Salted SHA-256 PIN hashing shared by the owner PIN ([PinManager]) and
 * staff PINs. Raw PINs are never persisted.
 */
object PinHasher {

    fun generateSalt(): ByteArray = ByteArray(16).also { SecureRandom().nextBytes(it) }

    fun hash(pin: String, salt: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(salt)
        return digest.digest(pin.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    }

    fun encodeSalt(salt: ByteArray): String = salt.joinToString(",") { it.toString() }

    fun decodeSalt(encoded: String): ByteArray =
        encoded.split(",").map { it.toByte() }.toByteArray()
}
