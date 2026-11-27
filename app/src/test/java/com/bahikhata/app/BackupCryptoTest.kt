package com.bahikhata.app

import com.bahikhata.app.core.security.BackupCrypto
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.random.Random
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class BackupCryptoTest {

    private val password = "correct horse".toCharArray()

    private fun seal(plain: ByteArray, pw: CharArray = password): ByteArray {
        val out = ByteArrayOutputStream()
        BackupCrypto.encrypt(out, pw, iterations = 1_000).use { it.write(plain) }
        return out.toByteArray()
    }

    private fun open(sealed: ByteArray, pw: CharArray = password): ByteArray =
        BackupCrypto.decrypt(ByteArrayInputStream(sealed), pw).use { it.readBytes() }

    @Test
    fun roundTripsEmptySmallAndMultiChunkData() {
        for (size in listOf(0, 1, 1000, BackupCrypto.CHUNK_BYTES, BackupCrypto.CHUNK_BYTES * 2 + 17)) {
            val plain = Random(size).nextBytes(size)
            assertArrayEquals("size $size", plain, open(seal(plain)))
        }
    }

    @Test
    fun headerIsRecognised() {
        assertTrue(BackupCrypto.isPasswordFormat(seal(byteArrayOf(1, 2, 3))))
    }

    @Test
    fun wrongPasswordIsRejected() {
        val sealed = seal("ledger".toByteArray())
        expectBad { open(sealed, "wrong password".toCharArray()) }
    }

    @Test
    fun tamperingIsRejected() {
        val sealed = seal(Random(1).nextBytes(5000))
        sealed[sealed.size - 20] = (sealed[sealed.size - 20].toInt() xor 1).toByte()
        expectBad { open(sealed) }
    }

    @Test
    fun truncationAtAChunkBoundaryIsRejected() {
        // Two full chunks + final chunk; dropping the final chunk must fail
        // even though every remaining chunk is individually valid.
        val plain = Random(2).nextBytes(BackupCrypto.CHUNK_BYTES * 2)
        val sealed = seal(plain)
        val finalChunk = 4 + 16 // empty final chunk: length + tag
        expectBad { open(sealed.copyOf(sealed.size - finalChunk)) }
    }

    private fun expectBad(block: () -> Unit) {
        try {
            block()
            fail("expected BadPasswordException")
        } catch (e: BackupCrypto.BadPasswordException) {
            // expected
        }
    }
}
