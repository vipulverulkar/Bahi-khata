package com.bahikhata.app.core.security

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Password-based, portable backup encryption (format "BKH2").
 *
 * The key is derived from the user's backup password with
 * PBKDF2-HMAC-SHA256, so a backup can be restored on any phone. The
 * plaintext is sealed in independent AES-256-GCM chunks so files of any
 * size stream through without being held in memory.
 *
 * Layout: magic(4) | version(1) | iterations(4) | salt(16) | nonce(8) |
 * chunks... where each chunk is length(4) | ciphertext+tag. Chunk i uses
 * nonce || i as its IV, and its AAD binds the header, the index and an
 * is-last flag, so reordering, dropping or truncating chunks fails
 * authentication.
 */
object BackupCrypto {

    val MAGIC = byteArrayOf('B'.code.toByte(), 'K'.code.toByte(), 'H'.code.toByte(), '2'.code.toByte())
    private const val VERSION: Byte = 2
    const val DEFAULT_ITERATIONS = 210_000
    private const val SALT_BYTES = 16
    private const val NONCE_BYTES = 8
    private const val TAG_BITS = 128
    const val CHUNK_BYTES = 1 shl 20
    private const val MAX_ITERATIONS = 5_000_000
    const val MIN_PASSWORD_LENGTH = 8

    /** Wrong password, or the file was damaged or tampered with. */
    class BadPasswordException : IOException("Wrong password or damaged backup file")

    /** True when [header] starts with the BKH2 magic. */
    fun isPasswordFormat(header: ByteArray): Boolean =
        header.size >= MAGIC.size && MAGIC.indices.all { header[it] == MAGIC[it] }

    fun deriveKey(password: CharArray, salt: ByteArray, iterations: Int): SecretKey {
        val spec = PBEKeySpec(password, salt, iterations, 256)
        try {
            val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(spec).encoded
            return SecretKeySpec(bytes, "AES")
        } finally {
            spec.clearPassword()
        }
    }

    /** Wraps [out]; closing the result writes the final chunk and closes [out]. */
    fun encrypt(
        out: OutputStream,
        password: CharArray,
        iterations: Int = DEFAULT_ITERATIONS
    ): OutputStream {
        val random = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val nonce = ByteArray(NONCE_BYTES).also(random::nextBytes)
        val header = ByteArrayOutputStream().apply {
            write(MAGIC)
            write(VERSION.toInt())
            write(ByteBuffer.allocate(4).putInt(iterations).array())
            write(salt)
            write(nonce)
        }.toByteArray()
        out.write(header)
        return ChunkEncryptingStream(out, deriveKey(password, salt, iterations), header, nonce)
    }

    /** Reads and authenticates a BKH2 stream; throws [BadPasswordException]. */
    fun decrypt(input: InputStream, password: CharArray): InputStream {
        val data = DataInputStream(input)
        val header = ByteArray(MAGIC.size + 1 + 4 + SALT_BYTES + NONCE_BYTES)
        try {
            data.readFully(header)
        } catch (e: EOFException) {
            throw BadPasswordException()
        }
        if (!isPasswordFormat(header) || header[MAGIC.size] != VERSION) {
            throw BadPasswordException()
        }
        val buf = ByteBuffer.wrap(header, MAGIC.size + 1, header.size - MAGIC.size - 1)
        val iterations = buf.int
        if (iterations !in 1..MAX_ITERATIONS) throw BadPasswordException()
        val salt = ByteArray(SALT_BYTES).also { buf.get(it) }
        val nonce = ByteArray(NONCE_BYTES).also { buf.get(it) }
        return ChunkDecryptingStream(data, deriveKey(password, salt, iterations), header, nonce)
    }

    private fun iv(nonce: ByteArray, index: Int): ByteArray =
        ByteBuffer.allocate(12).put(nonce).putInt(index).array()

    private fun aad(header: ByteArray, index: Int, last: Boolean): ByteArray =
        ByteBuffer.allocate(header.size + 5).put(header).putInt(index)
            .put(if (last) 1 else 0).array()

    private class ChunkEncryptingStream(
        private val out: OutputStream,
        private val key: SecretKey,
        private val header: ByteArray,
        private val nonce: ByteArray
    ) : OutputStream() {
        private val buffer = ByteArray(CHUNK_BYTES)
        private var size = 0
        private var index = 0
        private var closed = false
        private val data = DataOutputStream(out)

        override fun write(b: Int) {
            if (size == buffer.size) flushChunk(last = false)
            buffer[size++] = b.toByte()
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            var offset = off
            var remaining = len
            while (remaining > 0) {
                if (size == buffer.size) flushChunk(last = false)
                val n = minOf(remaining, buffer.size - size)
                System.arraycopy(b, offset, buffer, size, n)
                size += n
                offset += n
                remaining -= n
            }
        }

        private fun flushChunk(last: Boolean) {
            check(index != Int.MAX_VALUE) { "Backup too large" }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv(nonce, index)))
            cipher.updateAAD(aad(header, index, last))
            val sealed = cipher.doFinal(buffer, 0, size)
            data.writeInt(sealed.size)
            data.write(sealed)
            index++
            size = 0
        }

        override fun flush() = out.flush()

        override fun close() {
            if (closed) return
            closed = true
            // Always ends with a final chunk (possibly empty) so truncation
            // is detectable.
            flushChunk(last = true)
            data.flush()
            out.close()
        }
    }

    private class ChunkDecryptingStream(
        private val input: DataInputStream,
        private val key: SecretKey,
        private val header: ByteArray,
        private val nonce: ByteArray
    ) : InputStream() {
        private var plain = ByteArray(0)
        private var pos = 0
        private var index = 0
        private var finished = false
        private var nextLength: Int? = readLength()

        private fun readLength(): Int? = try {
            input.readInt()
        } catch (e: EOFException) {
            null
        }

        private fun fill(): Boolean {
            while (pos >= plain.size) {
                if (finished) return false
                val length = nextLength ?: throw BadPasswordException() // missing final chunk
                if (length < 16 || length > CHUNK_BYTES + 16) throw BadPasswordException()
                val sealed = ByteArray(length)
                try {
                    input.readFully(sealed)
                } catch (e: EOFException) {
                    throw BadPasswordException()
                }
                nextLength = readLength()
                val last = nextLength == null
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv(nonce, index)))
                cipher.updateAAD(aad(header, index, last))
                plain = try {
                    cipher.doFinal(sealed)
                } catch (e: AEADBadTagException) {
                    throw BadPasswordException()
                } catch (e: javax.crypto.BadPaddingException) {
                    throw BadPasswordException()
                }
                pos = 0
                index++
                if (last) finished = true
            }
            return true
        }

        override fun read(): Int {
            if (!fill()) return -1
            return plain[pos++].toInt() and 0xFF
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            if (!fill()) return -1
            val n = minOf(len, plain.size - pos)
            System.arraycopy(plain, pos, b, off, n)
            pos += n
            return n
        }

        override fun close() = input.close()
    }
}
