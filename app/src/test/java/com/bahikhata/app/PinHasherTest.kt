package com.bahikhata.app

import com.bahikhata.app.core.security.PinHasher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PinHasherTest {

    @Test
    fun `same pin and salt verify deterministically`() {
        val salt = PinHasher.generateSalt()
        val first = PinHasher.hash("1234", salt)
        val second = PinHasher.hash("1234", salt)
        assertEquals(first, second)
        assertTrue(PinHasher.hash("1234", salt) == first)
    }

    @Test
    fun `different salts give different hashes`() {
        assertTrue(
            PinHasher.hash("1234", PinHasher.generateSalt()) !=
                PinHasher.hash("1234", PinHasher.generateSalt())
        )
    }

    @Test
    fun `wrong pin does not verify`() {
        val salt = PinHasher.generateSalt()
        val stored = PinHasher.hash("1234", salt)
        assertFalse(PinHasher.hash("9999", salt) == stored)
        assertFalse(PinHasher.hash("", salt) == stored)
    }

    @Test
    fun `salt round-trips through encoding`() {
        val salt = PinHasher.generateSalt()
        val encoded = PinHasher.encodeSalt(salt)
        val decoded = PinHasher.decodeSalt(encoded)
        assertTrue(salt.contentEquals(decoded))
        assertEquals(
            PinHasher.hash("5678", salt),
            PinHasher.hash("5678", decoded)
        )
    }
}
