package com.console.framework.core.manifest

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.Signature

class Ed25519VerifierTest {

    @Test fun canonical_sorts_keys_and_strips_whitespace() {
        val out = String(
            Ed25519Verifier.canonicalBytes("""{ "b": 1, "a": [ 3, 2 ] }"""),
            Charsets.UTF_8,
        )
        assertEquals("""{"a":[3,2],"b":1}""", out)
    }

    @Test fun canonical_nested_sorting() {
        val out = String(
            Ed25519Verifier.canonicalBytes("""{"z":{"y":1,"x":2},"a":true}"""),
            Charsets.UTF_8,
        )
        assertEquals("""{"a":true,"z":{"x":2,"y":1}}""", out)
    }

    @Test fun verify_real_signature() {
        val kp = KeyPairGenerator.getInstance("Ed25519").generateKeyPair()
        val msg = "hello console".toByteArray(Charsets.UTF_8)
        val signer = Signature.getInstance("Ed25519")
        signer.initSign(kp.private)
        signer.update(msg)
        val sig = signer.sign()

        assertTrue(Ed25519Verifier.verify(kp.public.encoded, msg, sig))
        assertFalse(Ed25519Verifier.verify(kp.public.encoded, "tampered".toByteArray(), sig))
        assertTrue(Ed25519Verifier.verifyAgainstWhitelist(listOf(kp.public.encoded), msg, sig))
    }

    @Test fun verify_empty_whitelist_rejects() {
        val kp = KeyPairGenerator.getInstance("Ed25519").generateKeyPair()
        val msg = "x".toByteArray()
        val signer = Signature.getInstance("Ed25519")
        signer.initSign(kp.private)
        signer.update(msg)
        val sig = signer.sign()
        assertFalse(Ed25519Verifier.verifyAgainstWhitelist(emptyList(), msg, sig))
    }
}
