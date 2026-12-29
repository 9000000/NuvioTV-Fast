package com.nuvio.tv.core.donate

import com.nuvio.tv.domain.model.AppIconOption
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import net.i2p.crypto.eddsa.EdDSAEngine
import net.i2p.crypto.eddsa.EdDSAPrivateKey
import net.i2p.crypto.eddsa.spec.EdDSANamedCurveTable
import net.i2p.crypto.eddsa.spec.EdDSAPrivateKeySpec
import okio.ByteString.Companion.toByteString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.MessageDigest

@OptIn(ExperimentalCoroutinesApi::class)
class DonateEntitlementRepositoryTest {

    private class InMemoryStorage(var current: StoredSignedLicense? = null) : DonateLicenseStorage {
        override fun readFastSnapshot(): StoredSignedLicense? = current
        override suspend fun readStored(): StoredSignedLicense? = current
        override suspend fun save(license: StoredSignedLicense) {
            current = license
        }
        override suspend fun clear() {
            current = null
        }
    }

    private class FakeRemote(var nextResult: RemoteLicenseResult) : DonateLicenseRemoteSource {
        override suspend fun fetchStatus(deviceCode: String): RemoteLicenseResult = nextResult
    }

    private val seed = ByteArray(32) { (it + 7).toByte() }
    private val curveSpec = EdDSANamedCurveTable.getByName(EdDSANamedCurveTable.ED_25519)
    private val privateSpec = EdDSAPrivateKeySpec(seed, curveSpec)
    private val privateKey = EdDSAPrivateKey(privateSpec)
    private val publicKeyB64 = privateSpec.a.toByteArray().toByteString().base64()

    private fun sign(canonical: String): String {
        val engine = EdDSAEngine(MessageDigest.getInstance(curveSpec.hashAlgorithm))
        engine.initSign(privateKey)
        engine.update(canonical.toByteArray(Charsets.UTF_8))
        return engine.sign().toByteString().base64()
    }

    @Test
    fun `valid signed license stays unlocked offline and resists network outage`() = runTest {
        val canonical = "v1|NV8K4P9M2X|ACTIVE|ALL_PREMIUM_FX|1798529533|0|1"
        val sig = sign(canonical)
        val storage = InMemoryStorage(
            StoredSignedLicense(canonical = canonical, signatureB64 = sig, lastVerifiedMs = 1_000L)
        )
        val remote = FakeRemote(RemoteLicenseResult.Error("No internet"))

        val repo = DonateEntitlementRepository(
            deviceCode = "NV8K4P9M2X",
            formattedDeviceCode = "NV-8K4P-9M2X",
            storage = storage,
            remoteSource = remote,
            publicKeyB64 = publicKeyB64,
            apiBaseUrl = "https://active.example.com",
            botUsername = "nuvio_test_bot",
            featureEnabled = true,
            isDebugBuild = false,
            clockMs = { 100_000_000_000L }, // stale (>24h) -> triggers refresh
            scope = TestScope(testScheduler)
        )
        advanceUntilIdle()

        assertTrue(repo.isUnlocked())
        assertTrue(repo.isOptionUnlocked(AppIconOption.GOLD_ECLIPSE))
        assertNull(repo.state.value.lastError)
    }

    @Test
    fun `tampered local cache is rejected and cleared immediately`() = runTest {
        val canonical = "v1|NV8K4P9M2X|ACTIVE|ALL_PREMIUM_FX|1798529533|0|1"
        val badSig = ByteArray(64) { 1 }.toByteString().base64()
        val storage = InMemoryStorage(
            StoredSignedLicense(canonical = canonical, signatureB64 = badSig, lastVerifiedMs = 1_000L)
        )
        val remote = FakeRemote(
            RemoteLicenseResult.Locked(
                deviceCode = "NV8K4P9M2X",
                minAmountVnd = 50_000L,
                transferMemo = "NUVIO NV8K4P9M2X",
                vietQrUrl = "https://img.vietqr.io/image/970422-0376939688-compact2.png",
                vietQrPayload = VietQrPayloadBuilder.build(amountVnd = 50_000L, memo = "NUVIO NV8K4P9M2X"),
                telegramBotUrl = "https://t.me/nuvio_test_bot?start=NV8K4P9M2X"
            )
        )

        val repo = DonateEntitlementRepository(
            deviceCode = "NV8K4P9M2X",
            formattedDeviceCode = "NV-8K4P-9M2X",
            storage = storage,
            remoteSource = remote,
            publicKeyB64 = publicKeyB64,
            apiBaseUrl = "https://active.example.com",
            botUsername = "nuvio_test_bot",
            featureEnabled = true,
            isDebugBuild = false,
            clockMs = { 5_000L },
            scope = TestScope(testScheduler)
        )
        advanceUntilIdle()

        assertFalse(repo.isUnlocked())
        assertFalse(repo.isOptionUnlocked(AppIconOption.CRYSTAL))
        assertTrue(repo.isOptionUnlocked(AppIconOption.ORIGINAL))
        assertNull(storage.current)
        assertEquals(50_000L, repo.state.value.minAmountVnd)
    }

    @Test
    fun `signed REVOKED envelope revokes previously unlocked device`() = runTest {
        val activeCanon = "v1|NV8K4P9M2X|ACTIVE|ALL_PREMIUM_FX|1798529533|0|1"
        val storage = InMemoryStorage(
            StoredSignedLicense(canonical = activeCanon, signatureB64 = sign(activeCanon), lastVerifiedMs = 5_000L)
        )
        val revCanon = "v1|NV8K4P9M2X|REVOKED|NONE|1798529533|0|2"
        val remote = FakeRemote(
            RemoteLicenseResult.SignedEnvelope(
                status = VerifiedLicense.STATUS_REVOKED,
                canonical = revCanon,
                signatureB64 = sign(revCanon),
                rev = 2L
            )
        )

        val repo = DonateEntitlementRepository(
            deviceCode = "NV8K4P9M2X",
            formattedDeviceCode = "NV-8K4P-9M2X",
            storage = storage,
            remoteSource = remote,
            publicKeyB64 = publicKeyB64,
            apiBaseUrl = "https://active.example.com",
            botUsername = "nuvio_test_bot",
            featureEnabled = true,
            isDebugBuild = false,
            clockMs = { 10_000L },
            scope = TestScope(testScheduler)
        )
        advanceUntilIdle()
        assertTrue(repo.isUnlocked())

        repo.refreshNow()
        assertFalse(repo.isUnlocked())
        assertTrue(repo.state.value.revokedByServer)
        assertNull(storage.current)
    }

    @Test
    fun `playstore flavor with featureEnabled false unlocks all options without remote calls`() = runTest {
        val storage = InMemoryStorage(null)
        val remote = FakeRemote(RemoteLicenseResult.Error("Should not fail"))
        val repo = DonateEntitlementRepository(
            deviceCode = "NV8K4P9M2X",
            formattedDeviceCode = "NV-8K4P-9M2X",
            storage = storage,
            remoteSource = remote,
            publicKeyB64 = "",
            apiBaseUrl = "",
            botUsername = "",
            featureEnabled = false,
            isDebugBuild = false,
            clockMs = { 10_000L },
            scope = TestScope(testScheduler)
        )
        assertTrue(repo.isUnlocked())
        assertTrue(repo.isOptionUnlocked(AppIconOption.GOLD_ECLIPSE))
    }
}
