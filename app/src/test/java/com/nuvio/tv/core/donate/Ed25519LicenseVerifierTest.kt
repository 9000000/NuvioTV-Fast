package com.nuvio.tv.core.donate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Ed25519LicenseVerifierTest {

    // Generated directly by `bot-active keygen` (Rust `ed25519-dalek` v2.2.0)
    private val rustPublicKeyB64 = "8e9PjSsU94C+HQAapNQtxEl6JYqoU/DB1xK3aUQnrSE="
    private val rustCanonical = "v1|NV8K4P9M2X|ACTIVE|ALL_PREMIUM_FX|1798529533|0|1"
    private val rustSignatureB64 =
        "HhoJaZEYr9i6OLRQDPCkBIOqVOGFz7407lB+eQRIuRLuZ//rOAGgbLlwZ+tjoN8sI10ej03raKhFhZlTB6GjAA=="

    @Test
    fun `verifies genuine Rust ed25519-dalek signed canonical license`() {
        val verified = Ed25519LicenseVerifier.verify(
            publicKeyB64 = rustPublicKeyB64,
            canonical = rustCanonical,
            signatureB64 = rustSignatureB64,
            expectedDeviceCode = "NV8K4P9M2X",
            nowEpochSec = 1_798_529_900L
        )
        assertNotNull(verified)
        assertTrue(verified!!.isActive)
        assertEquals("NV8K4P9M2X", verified.deviceCode)
        assertEquals(VerifiedLicense.ENTITLEMENT_ALL_PREMIUM_FX, verified.entitlement)
        assertEquals(1L, verified.rev)
        assertEquals(0L, verified.expiresAtSec)
    }

    @Test
    fun `rejects tampered device code, mismatched local device, or corrupted signature`() {
        // Copying another device's valid license onto a different TV fails deviceCode match
        assertNull(
            Ed25519LicenseVerifier.verify(
                publicKeyB64 = rustPublicKeyB64,
                canonical = rustCanonical,
                signatureB64 = rustSignatureB64,
                expectedDeviceCode = "NV2A3B4C5D"
            )
        )

        // Modifying canonical payload breaks Ed25519 signature verification
        assertNull(
            Ed25519LicenseVerifier.verify(
                publicKeyB64 = rustPublicKeyB64,
                canonical = rustCanonical.replace("NV8K4P9M2X", "NV2A3B4C5D"),
                signatureB64 = rustSignatureB64,
                expectedDeviceCode = "NV2A3B4C5D"
            )
        )

        // Flipping 1 char in signature fails
        val badSig = "A" + rustSignatureB64.substring(1)
        assertNull(
            Ed25519LicenseVerifier.verify(
                publicKeyB64 = rustPublicKeyB64,
                canonical = rustCanonical,
                signatureB64 = badSig,
                expectedDeviceCode = "NV8K4P9M2X"
            )
        )
    }
}
