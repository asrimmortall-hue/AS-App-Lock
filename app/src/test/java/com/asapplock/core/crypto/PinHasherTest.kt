package com.asapplock.core.crypto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PinHasherTest {

    @Test
    fun hashAndVerify_validFourDigitPin_returnsTrue() {
        val hashed = PinHasher.hashSecret("4829")
        assertNotEquals("4829", hashed.hashBase64)
        assertTrue(PinHasher.verifySecret("4829", hashed.hashBase64, hashed.saltBase64))
        assertFalse(PinHasher.verifySecret("4820", hashed.hashBase64, hashed.saltBase64))
    }

    @Test
    fun hashAndVerify_validSixDigitPin_usesUniqueSalt() {
        val first = PinHasher.hashSecret("918273")
        val second = PinHasher.hashSecret("918273")
        assertNotEquals(first.saltBase64, second.saltBase64)
        assertNotEquals(first.hashBase64, second.hashBase64)
        assertTrue(PinHasher.verifySecret("918273", first.hashBase64, first.saltBase64))
        assertTrue(PinHasher.verifySecret("918273", second.hashBase64, second.saltBase64))
    }

    @Test
    fun recoveryCode_generationAndNormalization_workCorrectly() {
        val code = PinHasher.generateRecoveryCode()
        assertEquals(9, code.length)
        assertEquals('-', code[4])

        val normalized = PinHasher.normalizeRecoveryCode(code.lowercase())
        assertEquals(8, normalized.length)

        val hashed = PinHasher.hashSecret(normalized)
        assertTrue(
            PinHasher.verifySecret(
                PinHasher.normalizeRecoveryCode("  $code "),
                hashed.hashBase64,
                hashed.saltBase64
            )
        )
    }

    @Test
    fun verifySecret_emptyOrMalformedInputs_returnFalse() {
        assertFalse(PinHasher.verifySecret("", "abc", "def"))
        assertFalse(PinHasher.verifySecret("1234", "!!!invalid!!!", "def"))
    }
}
