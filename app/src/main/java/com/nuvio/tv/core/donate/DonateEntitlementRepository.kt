package com.nuvio.tv.core.donate

import android.util.Log
import com.nuvio.tv.BuildConfig
import com.nuvio.tv.domain.model.AppIconOption
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "DonateEntitlement"
private const val REFRESH_STALE_MS = 24L * 60L * 60L * 1000L
private const val DEFAULT_MIN_DONATE_VND = 5_000L

data class DonateEntitlementState(
    val featureEnabled: Boolean,
    val deviceCode: String,
    val formattedDeviceCode: String,
    val isUnlocked: Boolean = false,
    val isChecking: Boolean = false,
    val isConfigured: Boolean = false,
    val minAmountVnd: Long = DEFAULT_MIN_DONATE_VND,
    val transferMemo: String = "NUVIO $deviceCode",
    val vietQrUrl: String? = null,
    val vietQrPayload: String = VietQrPayloadBuilder.build(
        amountVnd = minAmountVnd,
        memo = transferMemo
    ),
    val telegramBotUrl: String? = null,
    val lastError: String? = null,
    val unlockedRev: Long = 0L,
    val revokedByServer: Boolean = false,
    val debugSimulatedUnlock: Boolean? = null
)

@Singleton
class DonateEntitlementRepository internal constructor(
    private val deviceCode: String,
    private val formattedDeviceCode: String,
    private val storage: DonateLicenseStorage,
    private val remoteSource: DonateLicenseRemoteSource,
    private val publicKeyB64: String,
    private val apiBaseUrl: String,
    private val botUsername: String,
    private val featureEnabled: Boolean,
    private val isDebugBuild: Boolean,
    private val clockMs: () -> Long,
    scope: CoroutineScope
) {
    @Inject
    constructor(
        deviceIdProvider: DeviceLicenseIdProvider,
        storage: DonateLicenseDataStore,
        api: DonateLicenseApi
    ) : this(
        deviceCode = deviceIdProvider.normalizedCode,
        formattedDeviceCode = deviceIdProvider.formattedCode,
        storage = storage,
        remoteSource = api,
        publicKeyB64 = BuildConfig.DONATE_LICENSE_PUBLIC_KEY_B64,
        apiBaseUrl = BuildConfig.DONATE_API_BASE_URL,
        botUsername = BuildConfig.DONATE_TELEGRAM_BOT_USERNAME,
        featureEnabled = BuildConfig.FEATURE_DONATE_UNLOCK_ENABLED,
        isDebugBuild = BuildConfig.IS_DEBUG_BUILD,
        clockMs = System::currentTimeMillis,
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    )

    private val defaultBotUrl: String? = botUsername.trim().trimStart('@')
        .takeIf { it.isNotEmpty() }
        ?.let { "https://t.me/$it?start=$deviceCode" }

    private val _state = MutableStateFlow(buildInitialState())
    val state: StateFlow<DonateEntitlementState> = _state.asStateFlow()

    init {
        if (featureEnabled) {
            scope.launch {
                hydrateAndRefreshIfStale()
            }
        }
    }

    private fun buildInitialState(): DonateEntitlementState {
        val configured = apiBaseUrl.isNotBlank() && publicKeyB64.isNotBlank()
        val fast = storage.readFastSnapshot()
        val verified = fast?.let { verifyStored(it) }
        val active = verified != null && verified.isActive
        return DonateEntitlementState(
            featureEnabled = featureEnabled,
            deviceCode = deviceCode,
            formattedDeviceCode = formattedDeviceCode,
            isUnlocked = !featureEnabled || active,
            isConfigured = configured,
            telegramBotUrl = defaultBotUrl,
            unlockedRev = if (active) verified!!.rev else 0L
        )
    }

    fun isUnlocked(): Boolean = _state.value.isUnlocked

    fun isOptionUnlocked(option: AppIconOption): Boolean {
        if (!featureEnabled || !option.requiresDonateUnlock) return true
        return _state.value.isUnlocked
    }

    fun setDebugSimulatedUnlock(unlocked: Boolean?) {
        if (!isDebugBuild) return
        _state.update { current ->
            val realUnlocked = !featureEnabled ||
                (storage.readFastSnapshot()?.let { verifyStored(it) }?.isActive == true)
            current.copy(
                debugSimulatedUnlock = unlocked,
                isUnlocked = unlocked ?: realUnlocked
            )
        }
    }

    suspend fun refreshNow(): Boolean {
        if (!featureEnabled) return true
        _state.update { it.copy(isChecking = true, lastError = null) }

        val result = remoteSource.fetchStatus(deviceCode)
        val nowMs = clockMs()

        return when (result) {
            is RemoteLicenseResult.SignedEnvelope -> {
                val verified = Ed25519LicenseVerifier.verify(
                    publicKeyB64 = publicKeyB64,
                    canonical = result.canonical,
                    signatureB64 = result.signatureB64,
                    expectedDeviceCode = deviceCode,
                    nowEpochSec = nowMs / 1000L
                )
                if (verified == null) {
                    Log.w(TAG, "Rejected server license with invalid Ed25519 signature")
                    _state.update {
                        it.copy(
                            isChecking = false,
                            lastError = if (it.isUnlocked) null else "Invalid license signature"
                        )
                    }
                    _state.value.isUnlocked
                } else if (verified.isActive) {
                    storage.save(
                        StoredSignedLicense(
                            canonical = verified.canonical,
                            signatureB64 = verified.signatureB64,
                            lastVerifiedMs = nowMs
                        )
                    )
                    _state.update { current ->
                        current.copy(
                            isChecking = false,
                            isUnlocked = current.debugSimulatedUnlock ?: true,
                            unlockedRev = verified.rev,
                            revokedByServer = false,
                            lastError = null
                        )
                    }
                    true
                } else if (verified.isRevoked) {
                    val currentRev = _state.value.unlockedRev
                    if (verified.rev >= currentRev) {
                        storage.clear()
                        _state.update { current ->
                            current.copy(
                                isChecking = false,
                                isUnlocked = current.debugSimulatedUnlock ?: false,
                                unlockedRev = verified.rev,
                                revokedByServer = true,
                                lastError = null
                            )
                        }
                    } else {
                        _state.update { it.copy(isChecking = false) }
                    }
                    _state.value.isUnlocked
                } else {
                    _state.update { it.copy(isChecking = false) }
                    _state.value.isUnlocked
                }
            }
            is RemoteLicenseResult.Locked -> {
                val resolvedPayload = result.vietQrPayload
                    ?: VietQrPayloadBuilder.build(
                        amountVnd = result.minAmountVnd,
                        memo = result.transferMemo
                    )
                _state.update { current ->
                    current.copy(
                        isChecking = false,
                        minAmountVnd = result.minAmountVnd,
                        transferMemo = result.transferMemo,
                        vietQrUrl = result.vietQrUrl,
                        vietQrPayload = resolvedPayload,
                        telegramBotUrl = result.telegramBotUrl ?: current.telegramBotUrl,
                        lastError = null
                    )
                }
                _state.value.isUnlocked
            }
            RemoteLicenseResult.NotConfigured -> {
                _state.update { current ->
                    current.copy(
                        isChecking = false,
                        isConfigured = false,
                        lastError = null
                    )
                }
                _state.value.isUnlocked
            }
            is RemoteLicenseResult.Error -> {
                // Keep offline verified license intact on transient network failure.
                _state.update { current ->
                    current.copy(
                        isChecking = false,
                        lastError = if (current.isUnlocked) null else result.message
                    )
                }
                _state.value.isUnlocked
            }
        }
    }

    private suspend fun hydrateAndRefreshIfStale() {
        val stored = storage.readStored()
        val verified = stored?.let { verifyStored(it) }
        if (verified != null && verified.isActive) {
            _state.update { current ->
                current.copy(
                    isUnlocked = current.debugSimulatedUnlock ?: true,
                    unlockedRev = verified.rev
                )
            }
            val ageMs = clockMs() - stored.lastVerifiedMs
            if (ageMs < 0L || ageMs >= REFRESH_STALE_MS) {
                refreshNow()
            }
        } else {
            if (stored != null) {
                // Stored blob failed Ed25519 signature or deviceCode match (e.g. tampered or expired)
                storage.clear()
            }
            if (apiBaseUrl.isNotBlank() && publicKeyB64.isNotBlank()) {
                refreshNow()
            }
        }
    }

    private fun verifyStored(stored: StoredSignedLicense): VerifiedLicense? {
        return Ed25519LicenseVerifier.verify(
            publicKeyB64 = publicKeyB64,
            canonical = stored.canonical,
            signatureB64 = stored.signatureB64,
            expectedDeviceCode = deviceCode,
            nowEpochSec = clockMs() / 1000L
        )
    }
}
