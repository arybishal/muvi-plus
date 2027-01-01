package com.muvi.core.database
import org.junit.Assert.*
import org.junit.Test
class SecretCipherFormatTest {
    @Test fun prefixDetection() {
        assertTrue(SecretCipher.isEncrypted("enc:v1:a:b"))
        assertFalse(SecretCipher.isEncrypted("plain"))
        assertEquals("", SecretCipher.encrypt(""))
        assertEquals("plain", SecretCipher.decrypt("plain"))
    }
}
