package com.mukimov.salom

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Isolated E2EE prototype using only proven JCA primitives:
 *  - Key exchange: ECDH P-256
 *  - KDF: SHA-256 over the shared secret with a context salt (production would use HKDF)
 *  - Encryption: AES-256-GCM (authenticated)
 *  - Auth: HMAC-SHA256 over the public context for key confirmation
 * This file is a PROTOTYPE and is intentionally NOT wired into message storage or transport.
 */
class E2eePrototypeTest {

    private class Party(val name: String) {
        val keyPair = KeyPairGenerator.getInstance("EC").apply {
            initialize(java.security.spec.ECGenParameterSpec("secp256r1"))
        }.generateKeyPair()
    }

    private fun deriveKey(sharedSecret: ByteArray, ctxSalt: ByteArray, purpose: String): SecretKey {
        val md = MessageDigest.getInstance("SHA-256")
        md.update(ctxSalt)
        md.update(purpose.toByteArray())
        md.update(sharedSecret)
        return SecretKeySpec(md.digest(), "AES")
    }

    private fun hmac(key: ByteArray, data: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return mac.doFinal(data)
    }

    @Test
    fun `end to end encrypted message roundtrip`() {
        val alice = Party("alice")
        val bob = Party("bob")

        // 1. ECDH shared secrets (both sides compute the same point)
        val ka = KeyAgreement.getKeyAgreement(alice.keyPair.private, bob.keyPair.public)
        val kb = KeyAgreement.getKeyAgreement(bob.keyPair.private, alice.keyPair.public)
        assertTrue(ka.contentEquals(kb))

        val ctxSalt = "salom-e2ee-v1".toByteArray()

        // 2. Message keys
        val aliceKey = deriveKey(ka, ctxSalt, "message")
        val bobKey = deriveKey(kb, ctxSalt, "message")
        assertEquals(aliceKey.encoded.contentToString(), bobKey.encoded.contentToString())

        // 3. Key confirmation (HMAC over a canonical shared context)
        val ctx = (listOf(alice.keyPair.public.encoded, bob.keyPair.public.encoded).sortedWith { a, b -> a.contentToString().compareTo(b.contentToString()) })
            .fold(byteArrayOf()) { acc, e -> acc + e }
        val confirmA = hmac(ka, ctxSalt + ctx)
        val confirmB = hmac(kb, ctxSalt + ctx)
        assertTrue(confirmA.contentEquals(confirmB))

        // 4. AES-256-GCM encrypt on Alice's side
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val iv = ByteArray(12).also { java.security.SecureRandom().nextBytes(it) }
        cipher.init(Cipher.ENCRYPT_MODE, aliceKey, GCMParameterSpec(128, iv))
        val plaintext = "Привет, это защищённое сообщение".toByteArray()
        val ciphertext = cipher.doFinal(plaintext)

        // tamper check: flipping a byte must break authentication
        val tampered = ciphertext.copyOf().also { it[0] = (it[0].toInt() xor 1).toByte() }

        // 5. Bob decrypts with his derived key
        val decryptor = Cipher.getInstance("AES/GCM/NoPadding")
        decryptor.init(Cipher.DECRYPT_MODE, bobKey, GCMParameterSpec(128, iv))
        val recovered = decryptor.doFinal(ciphertext)
        assertEquals(String(recovered), String(plaintext))

        // 6. Tampered ciphertext must fail authentication
        val attacked = runCatching {
            Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(Cipher.DECRYPT_MODE, bobKey, GCMParameterSpec(128, iv))
            }.doFinal(tampered)
        }
        assertTrue(attacked.isFailure)

        // 7. Different purpose yields a different key (domain separation)
        val otherKey = deriveKey(kb, ctxSalt, "media")
        assertNotEquals(aliceKey.encoded.contentToString(), otherKey.encoded.contentToString())
    }
}

/**
 * Minimal wrapper around JCA KeyAgreement to keep the test readable.
 */
private object KeyAgreement {
    fun getKeyAgreement(privateKey: java.security.PrivateKey, publicKey: java.security.PublicKey): ByteArray {
        val agreement = javax.crypto.KeyAgreement.getInstance("ECDH")
        agreement.init(privateKey)
        agreement.doPhase(publicKey, true)
        return agreement.generateSecret()
    }
}
