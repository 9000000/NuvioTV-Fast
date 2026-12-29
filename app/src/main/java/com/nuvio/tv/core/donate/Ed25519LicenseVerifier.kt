package com.nuvio.tv.core.donate

import net.i2p.crypto.eddsa.EdDSAEngine
import net.i2p.crypto.eddsa.EdDSAPublicKey
import net.i2p.crypto.eddsa.spec.EdDSANamedCurveTable
import net.i2p.crypto.eddsa.spec.EdDSAPublicKeySpec
import okio.ByteString.Companion.decodeBase64
import java.security.MessageDigest

data class VerifiedLicense(
    val deviceCode: String,
    val status: String,
    val entitlement: String,
    val issuedAtSec: Long,
    val expiresAtSec: Long,
    val rev: Long,
    val canonical: String,
    val signatureB64: String
) {
    val isActive: Boolean
        get() = status == STATUS_ACTIVE && entitlement == ENTITLEMENT_ALL_PREMIUM_FX

    val isRevoked: Boolean
        get() = status == STATUS_REVOKED

    companion object {
        const val STATUS_ACTIVE = "ACTIVE"
        const val STATUS_REVOKED = "REVOKED"
        const val ENTITLEMENT_ALL_PREMIUM_FX = "ALL_PREMIUM_FX"
    }
}

/**
 * Pure-Java RFC 8032 Ed25519 signature verifier matching Rust `ed25519-dalek` raw 32-byte keys.
 * Works identically across JVM unit tests and Android API 24-36.
 */
object Ed25519LicenseVerifier {

    private const val EXPECTED_VERSION = "v1"
    private const val PUBLIC_KEY_LEN = 32
    private const val SIGNATURE_LEN = 64

    fun verify(
        publicKeyB64: String,
        canonical: String,
        signatureB64: String,
        expectedDeviceCode: String,
        nowEpochSec: Long = System.currentTimeMillis() / 1000L
    ): VerifiedLicense? {
        if (publicKeyB64.isBlank() || canonical.isBlank() || signatureB64.isBlank()) return null

        val pubBytes = publicKeyB64.trim().decodeBase64()?.toByteArray() ?: return null
        val sigBytes = signatureB64.trim().decodeBase64()?.toByteArray() ?: return null
        if (pubBytes.size != PUBLIC_KEY_LEN || sigBytes.size != SIGNATURE_LEN) return null

        val signatureValid = runCatching {
            val spec = EdDSANamedCurveTable.getByName(EdDSANamedCurveTable.ED_25519)
            val pubKey = EdDSAPublicKey(EdDSAPublicKeySpec(pubBytes, spec))
            val engine = EdDSAEngine(MessageDigest.getInstance(spec.hashAlgorithm))
            engine.initVerify(pubKey)
            engine.update(canonical.toByteArray(Charsets.UTF_8))
            engine.verify(sigBytes)
        }.getOrDefault(false)

        if (!signatureValid) return null

        val parts = canonical.split('|')
        if (parts.size != 7) return null
        val version = parts[0]
        val deviceCode = parts[1]
        val status = parts[2]
        val entitlement = parts[3]
        val issuedAt = parts[4].toLongOrNull() ?: return null
        val expiresAt = parts[5].toLongOrNull() ?: return null
        val rev = parts[6].toLongOrNull() ?: return null

        if (version != EXPECTED_VERSION) return null
        if (!deviceCode.equals(expectedDeviceCode, ignoreCase = false)) return null
        if (status != VerifiedLicense.STATUS_ACTIVE && status != VerifiedLicense.STATUS_REVOKED) {
            return null
        }
        if (status == VerifiedLicense.STATUS_ACTIVE) {
            if (entitlement != VerifiedLicense.ENTITLEMENT_ALL_PREMIUM_FX) return null
            if (expiresAt > 0L && nowEpochSec >= expiresAt) return null
        }

        return VerifiedLicense(
            deviceCode = deviceCode,
            status = status,
            entitlement = entitlement,
            issuedAtSec = issuedAt,
            expiresAtSec = expiresAt,
            rev = rev,
            canonical = canonical,
            signatureB64 = signatureB64.trim()
        )
    }
}
